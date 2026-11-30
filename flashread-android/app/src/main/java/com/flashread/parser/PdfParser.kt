package com.flashread.parser

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/** Estrae il testo di un PDF pagina per pagina (ogni pagina è una voce dell'indice). */
object PdfParser {
    private const val PARAGRAPH = ' '
    private val hyphenatedBreak = Regex("(\\p{L})[-\\u00AD]\\n(\\p{Ll})")

    fun parse(file: File, onProgress: (page: Int, total: Int) -> Unit): ParsedBook {
        val document = try {
            PDDocument.load(file, MemoryUsageSetting.setupMixed(48L * 1024 * 1024))
        } catch (e: InvalidPasswordException) {
            throw BookParseException("Il PDF è protetto da password.", e)
        } catch (e: Exception) {
            throw BookParseException("Il file PDF è danneggiato o non valido.", e)
        }
        document.use { doc ->
            if (doc.isEncrypted) doc.isAllSecurityToBeRemoved = true
            val info = doc.documentInformation
            val stripper = PDFTextStripper().apply {
                lineSeparator = "\n"
                paragraphStart = ""
                paragraphEnd = PARAGRAPH.toString()
                pageStart = ""
                pageEnd = ""
            }
            val total = doc.numberOfPages
            val chapters = ArrayList<ParsedChapter>(total)
            var words = 0
            for (page in 1..total) {
                onProgress(page, total)
                stripper.startPage = page
                stripper.endPage = page
                val raw = try {
                    stripper.getText(doc)
                } catch (e: Exception) {
                    ""
                }
                val paragraphs = raw
                    .replace(hyphenatedBreak, "$1$2")
                    .split(PARAGRAPH)
                    .map { TextClean.normalize(it) }
                    .filter { it.isNotEmpty() }
                if (paragraphs.isNotEmpty()) {
                    words += paragraphs.sumOf { it.count { c -> c == ' ' } + 1 }
                    chapters += ParsedChapter("Pagina $page", paragraphs)
                }
            }
            if (words < 5) {
                throw BookParseException(
                    "Questo PDF non contiene testo selezionabile (probabilmente è una scansione)."
                )
            }
            return ParsedBook(
                title = info?.title?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
                author = info?.author?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
                chapters = chapters,
            )
        }
    }
}
