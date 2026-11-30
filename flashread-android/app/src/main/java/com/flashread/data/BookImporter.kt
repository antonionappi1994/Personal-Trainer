package com.flashread.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.flashread.parser.BookParseException
import com.flashread.parser.EpubParser
import com.flashread.parser.PdfParser
import com.flashread.parser.TxtParser
import com.flashread.reader.Tokenizer
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

/** Importa un file (EPUB, PDF, TXT) nella libreria estraendone il testo una sola volta. */
object BookImporter {

    /** Restituisce l'id del libro importato (o già presente). Da chiamare fuori dal main thread. */
    fun import(
        context: Context,
        repository: BookRepository,
        uri: Uri,
        onProgress: (String) -> Unit,
    ): String {
        val resolver = context.contentResolver
        val displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Libro"
        val baseName = displayName.substringBeforeLast('.').ifBlank { displayName }

        onProgress("Lettura di \"$displayName\"…")
        val tmp = File.createTempFile("import", ".bin", context.cacheDir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = try {
                resolver.openInputStream(uri)
            } catch (e: Exception) {
                throw BookParseException("Impossibile leggere il file selezionato.", e)
            } ?: throw BookParseException("Impossibile leggere il file selezionato.")
            input.use { DigestInputStream(it, digest).use { d -> tmp.outputStream().use { out -> d.copyTo(out) } } }
            val id = digest.digest().take(12).joinToString("") { "%02x".format(it) }

            if (repository.get(id) != null && repository.textFile(id).exists()) return id

            val format = detectFormat(tmp, displayName, resolver.getType(uri))
            onProgress("Estrazione del testo…")
            val parsed = when (format) {
                BookFormat.EPUB -> EpubParser.parse(tmp)
                BookFormat.PDF -> PdfParser.parse(tmp) { page, total ->
                    if (page == 1 || page % 5 == 0 || page == total) onProgress("Estrazione del testo: pagina $page di $total")
                }
                BookFormat.TXT -> TxtParser.parse(tmp, baseName)
            }

            onProgress("Preparazione…")
            val textFile = repository.textFile(id)
            textFile.parentFile?.mkdirs()
            Tokenizer.writeCache(parsed, textFile)
            val wordCount = Tokenizer.readCache(textFile).size
            if (wordCount == 0) {
                textFile.delete()
                throw BookParseException("Nel file non è stato trovato testo da leggere.")
            }
            val now = System.currentTimeMillis()
            repository.upsert(
                Book(
                    id = id,
                    title = parsed.title?.takeIf { it.isNotBlank() } ?: baseName,
                    author = parsed.author?.takeIf { it.isNotBlank() },
                    format = format,
                    wordCount = wordCount,
                    position = 0,
                    addedAt = now,
                    lastOpenedAt = now,
                )
            )
            return id
        } finally {
            tmp.delete()
        }
    }

    private fun detectFormat(file: File, name: String, mime: String?): BookFormat {
        val head = ByteArray(4096)
        val n = file.inputStream().use { it.read(head) }.coerceAtLeast(0)
        fun startsWith(vararg bytes: Int) = n >= bytes.size && bytes.indices.all { head[it] == bytes[it].toByte() }

        if (startsWith(0x25, 0x50, 0x44, 0x46)) return BookFormat.PDF // %PDF
        if (startsWith(0x50, 0x4B, 0x03, 0x04)) return BookFormat.EPUB // PK.. (zip)

        val ext = name.substringAfterLast('.', "").lowercase()
        val looksBinary = (0 until n).any { head[it] == 0.toByte() }
        if (!looksBinary && (ext in setOf("txt", "text", "md") || mime?.startsWith("text/") == true || n > 0)) {
            return BookFormat.TXT
        }
        throw BookParseException("Formato non supportato. Apri un file EPUB, PDF o TXT.")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
