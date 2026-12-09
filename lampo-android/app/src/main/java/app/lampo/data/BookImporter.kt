package app.lampo.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.lampo.LampoApplication
import app.lampo.parser.ArticleExtractor
import app.lampo.parser.BookParseException
import app.lampo.parser.DetectedFormat
import app.lampo.parser.FormatSniffer
import app.lampo.parser.ParseError
import app.lampo.parser.ParsedBook
import app.lampo.parser.ParsedChapter
import app.lampo.parser.imageIndex
import app.lampo.parser.imageMarker
import app.lampo.parser.Parsers
import app.lampo.parser.PdfParser
import app.lampo.reader.Tokenizer
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

/** Cosa importare: un file, un link a un articolo o un testo condiviso. */
sealed interface ImportSource {
    data class File(val uri: Uri) : ImportSource
    data class Url(val url: String) : ImportSource
    data class Text(val text: String, val title: String?) : ImportSource
}

/** Avanzamento mostrato durante l'importazione. */
data class ImportProgress(val stage: Stage, val current: Int = 0, val total: Int = 0) {
    enum class Stage { READING, DOWNLOADING, EXTRACTING, OCR, PREPARING }
}

/** La versione gratuita ha già il numero massimo di libri. */
class LibraryFullException : Exception()

/** Importa un contenuto nella libreria estraendone il testo una sola volta. */
object BookImporter {

    /** Restituisce l'id del libro importato (o già presente). Da chiamare fuori dal main thread. */
    fun import(
        app: LampoApplication,
        source: ImportSource,
        isPro: Boolean,
        onProgress: (ImportProgress) -> Unit,
        checkCancelled: () -> Unit,
    ): String = when (source) {
        is ImportSource.File -> importFile(app, source.uri, isPro, onProgress, checkCancelled)
        is ImportSource.Url -> importUrl(app, source.url, isPro, onProgress, checkCancelled)
        is ImportSource.Text -> importText(app, source.text, source.title, isPro, onProgress)
    }

    private fun checkRoom(app: LampoApplication, id: String, isPro: Boolean) {
        if (!isPro && app.books.get(id) == null && app.books.books.value.size >= FreeTier.MAX_BOOKS) throw LibraryFullException()
    }

    private fun existing(app: LampoApplication, id: String): Boolean =
        app.books.get(id) != null && app.books.textFile(id).exists()

    private fun importFile(
        app: LampoApplication,
        uri: Uri,
        isPro: Boolean,
        onProgress: (ImportProgress) -> Unit,
        checkCancelled: () -> Unit,
    ): String {
        onProgress(ImportProgress(ImportProgress.Stage.READING))
        val resolver = app.contentResolver
        val displayName = queryDisplayName(app, uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Book"
        val baseName = displayName.substringBeforeLast('.').ifBlank { displayName }
        val tmp = File.createTempFile("import", ".bin", app.cacheDir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = try {
                resolver.openInputStream(uri)
            } catch (e: SecurityException) {
                throw BookParseException(ParseError.READ_FAILED, cause = e)
            } catch (e: Exception) {
                throw BookParseException(ParseError.READ_FAILED, cause = e)
            } ?: throw BookParseException(ParseError.READ_FAILED)
            input.use { DigestInputStream(it, digest).use { d -> tmp.outputStream().use { out -> d.copyTo(out) } } }
            val id = hex(digest.digest())
            if (existing(app, id)) return id
            checkRoom(app, id, isPro)
            checkCancelled()

            val detected = FormatSniffer.detect(tmp, displayName, resolver.getType(uri))
                ?: throw BookParseException(ParseError.UNSUPPORTED_FORMAT)
            onProgress(ImportProgress(ImportProgress.Stage.EXTRACTING))
            val parsed: ParsedBook = if (detected == DetectedFormat.PDF) {
                try {
                    PdfParser.parse(tmp) { page, total ->
                        checkCancelled()
                        if (page == 1 || page % 5 == 0 || page == total) onProgress(ImportProgress(ImportProgress.Stage.EXTRACTING, page, total))
                    }
                } catch (e: BookParseException) {
                    if (e.reason != ParseError.SCANNED_PDF || !isPro) throw e
                    PdfOcr.recognize(tmp, { page, total ->
                        onProgress(ImportProgress(ImportProgress.Stage.OCR, page, total))
                    }, checkCancelled)
                }
            } else {
                Parsers.parse(tmp, detected, baseName)
            }
            checkCancelled()

            // Copertina: quella del libro, altrimenti la prima pagina del PDF; senza, ne viene generata una.
            runCatching {
                when {
                    parsed.coverImage != null -> app.books.covers.saveImage(id, parsed.coverImage)
                    detected == DetectedFormat.PDF -> app.books.covers.savePdfFirstPage(id, tmp)
                    else -> false
                }
            }
            return save(app, id, parsed, baseName, formatOf(detected), null, onProgress)
        } finally {
            tmp.delete()
        }
    }

    private fun importUrl(
        app: LampoApplication,
        url: String,
        isPro: Boolean,
        onProgress: (ImportProgress) -> Unit,
        checkCancelled: () -> Unit,
    ): String {
        val id = hex(sha256(url.trim().toByteArray()))
        if (existing(app, id)) return id
        checkRoom(app, id, isPro)
        onProgress(ImportProgress(ImportProgress.Stage.DOWNLOADING))
        val page = ArticleFetcher.fetch(url.trim())
        checkCancelled()
        onProgress(ImportProgress(ImportProgress.Stage.EXTRACTING))
        val parsed = ArticleExtractor.extract(page.html, page.url)
        val fallback = runCatching { Uri.parse(page.url).host?.removePrefix("www.") }.getOrNull() ?: url
        return save(app, id, parsed, fallback, BookFormat.WEB, page.url, onProgress)
    }

    private fun importText(
        app: LampoApplication,
        text: String,
        title: String?,
        isPro: Boolean,
        onProgress: (ImportProgress) -> Unit,
    ): String {
        val id = hex(sha256(text.toByteArray()))
        if (existing(app, id)) return id
        checkRoom(app, id, isPro)
        onProgress(ImportProgress(ImportProgress.Stage.EXTRACTING))
        val parsed = ArticleExtractor.fromPlainText(text, title)
        val fallback = text.trim().split(Regex("\\s+")).take(6).joinToString(" ").take(60)
        return save(app, id, parsed, fallback, BookFormat.TXT, null, onProgress)
    }

    private fun save(
        app: LampoApplication,
        id: String,
        parsed: ParsedBook,
        fallbackTitle: String,
        format: BookFormat,
        sourceUrl: String?,
        onProgress: (ImportProgress) -> Unit,
    ): String {
        onProgress(ImportProgress(ImportProgress.Stage.PREPARING))
        val book = saveImages(app, id, parsed)
        val textFile = app.books.textFile(id)
        textFile.parentFile?.mkdirs()
        Tokenizer.writeCache(book, textFile)
        val wordCount = Tokenizer.readCache(textFile).size
        if (wordCount == 0) {
            textFile.delete()
            app.books.covers.delete(id)
            app.books.images.delete(id)
            throw BookParseException(ParseError.NO_TEXT)
        }
        val now = System.currentTimeMillis()
        app.books.upsert(
            Book(
                id = id,
                title = parsed.title?.takeIf { it.isNotBlank() }?.trim() ?: fallbackTitle,
                author = parsed.author?.takeIf { it.isNotBlank() }?.trim(),
                format = format,
                wordCount = wordCount,
                position = 0,
                addedAt = now,
                lastOpenedAt = now,
                sourceUrl = sourceUrl,
            )
        )
        return id
    }

    /**
     * Salva le immagini del libro e rinumera i segnaposto: quelle che Android non sa
     * decodificare vengono tolte dal testo.
     */
    private fun saveImages(app: LampoApplication, id: String, parsed: ParsedBook): ParsedBook {
        app.books.images.delete(id)
        if (parsed.images.isEmpty()) return parsed
        val newIndex = HashMap<Int, Int>()
        var next = 0
        parsed.images.forEachIndexed { i, bytes ->
            if (app.books.images.save(id, next, bytes)) newIndex[i] = next++
        }
        val chapters = parsed.chapters.map { ch ->
            ParsedChapter(ch.title, ch.paragraphs.mapNotNull { p ->
                val i = imageIndex(p) ?: return@mapNotNull p
                newIndex[i]?.let { imageMarker(it) }
            })
        }
        return ParsedBook(parsed.title, parsed.author, chapters, parsed.coverImage)
    }

    private fun formatOf(f: DetectedFormat): BookFormat = when (f) {
        DetectedFormat.EPUB -> BookFormat.EPUB
        DetectedFormat.PDF -> BookFormat.PDF
        DetectedFormat.MOBI -> BookFormat.MOBI
        DetectedFormat.FB2 -> BookFormat.FB2
        DetectedFormat.DOCX -> BookFormat.DOCX
        DetectedFormat.HTML -> BookFormat.WEB
        DetectedFormat.TXT -> BookFormat.TXT
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun hex(digest: ByteArray) = digest.take(12).joinToString("") { "%02x".format(it) }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
