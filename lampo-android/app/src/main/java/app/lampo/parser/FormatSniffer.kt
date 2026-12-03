package app.lampo.parser

import org.jsoup.Jsoup
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipFile

enum class DetectedFormat { EPUB, PDF, MOBI, FB2, DOCX, HTML, TXT }

/** Riconosce il formato di un file dai primi byte (nome e tipo MIME servono solo da aiuto). */
object FormatSniffer {

    private const val HEAD_SIZE = 8192

    fun detect(file: File, fileName: String?, mime: String?): DetectedFormat? {
        val head = try {
            readHead(file)
        } catch (e: Exception) {
            return null
        }
        if (head.isEmpty()) return null
        val name = fileName.orEmpty().lowercase()
        val type = mime.orEmpty().lowercase()

        // %PDF (alcuni PDF hanno qualche byte di spazzatura prima dell'intestazione).
        if (indexOf(head, "%PDF-".toByteArray(), limit = 1024) >= 0) return DetectedFormat.PDF
        if (head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() &&
            head[2] == 3.toByte() && head[3] == 4.toByte()
        ) {
            return detectZip(file)
        }
        if (head.size >= 68 && String(head, 60, 8, Charsets.ISO_8859_1) == "BOOKMOBI") return DetectedFormat.MOBI

        if (head.contains(0.toByte())) return null
        val text = String(head, Charsets.ISO_8859_1).removePrefix("ï»¿").trimStart()
        val lower = text.lowercase()
        if (lower.startsWith("<?xml") || lower.startsWith("<fictionbook")) {
            if ("<fictionbook" in lower) return DetectedFormat.FB2
            if ("<html" in lower) return DetectedFormat.HTML
        }
        if (lower.startsWith("<!doctype html") || lower.startsWith("<html")) return DetectedFormat.HTML
        // Frammenti HTML senza <html> iniziale: ci si fida dell'estensione o del MIME.
        if (lower.startsWith("<") && (type.contains("html") || name.endsWith(".html") || name.endsWith(".htm") || name.endsWith(".xhtml"))) {
            return DetectedFormat.HTML
        }
        if (name.endsWith(".fb2") && "<fictionbook" in lower) return DetectedFormat.FB2
        return DetectedFormat.TXT
    }

    private fun detectZip(file: File): DetectedFormat? {
        return try {
            ZipFile(file).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                val mimetype = zip.getEntry("mimetype")?.let { e ->
                    zip.getInputStream(e).use { input ->
                        val buf = ByteArray(64)
                        val n = input.read(buf).coerceAtLeast(0)
                        String(buf, 0, n, Charsets.US_ASCII).trim()
                    }
                }
                when {
                    mimetype == "application/epub+zip" || names.any { it.equals("META-INF/container.xml", ignoreCase = true) } ->
                        DetectedFormat.EPUB
                    names.any { it.equals("word/document.xml", ignoreCase = true) } -> DetectedFormat.DOCX
                    names.any { it.endsWith(".fb2", ignoreCase = true) } -> DetectedFormat.FB2
                    else -> null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun readHead(file: File): ByteArray = RandomAccessFile(file, "r").use { raf ->
        val buf = ByteArray(minOf(HEAD_SIZE.toLong(), raf.length()).toInt())
        raf.readFully(buf)
        buf
    }

    private fun indexOf(data: ByteArray, pattern: ByteArray, limit: Int): Int {
        val last = minOf(data.size - pattern.size, limit)
        outer@ for (i in 0..last) {
            for (j in pattern.indices) if (data[i + j] != pattern[j]) continue@outer
            return i
        }
        return -1
    }
}

/** Sceglie il parser giusto per un formato riconosciuto da [FormatSniffer] (PDF escluso). */
object Parsers {
    fun parse(file: File, format: DetectedFormat, fallbackTitle: String): ParsedBook {
        val book = when (format) {
            DetectedFormat.EPUB -> EpubParser.parse(file)
            DetectedFormat.MOBI -> MobiParser.parse(file)
            DetectedFormat.FB2 -> Fb2Parser.parse(file)
            DetectedFormat.DOCX -> DocxParser.parse(file)
            DetectedFormat.TXT -> TxtParser.parse(file, fallbackTitle)
            DetectedFormat.HTML -> {
                val doc = try {
                    Jsoup.parse(file, null, "")
                } catch (e: Exception) {
                    throw BookParseException(ParseError.READ_FAILED, cause = e)
                }
                ArticleExtractor.extract(doc)
            }
            DetectedFormat.PDF -> throw BookParseException(ParseError.UNSUPPORTED_FORMAT, "PDF files are parsed by PdfParser")
        }
        if (!book.title.isNullOrBlank()) return book
        return ParsedBook(fallbackTitle, book.author, book.chapters, book.coverImage)
    }
}
