package app.lampo.parser

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/**
 * Estrae il testo di un PDF. Se il PDF ha un sommario (outline) i capitoli seguono le sue
 * voci, altrimenti ogni pagina è una voce dell'indice. Intestazioni e piè di pagina ripetuti
 * sono rimossi prima di ricomporre i paragrafi (vedi [PdfCleanup]).
 */
object PdfParser {

    fun parse(file: File, onProgress: (page: Int, total: Int) -> Unit): ParsedBook {
        val document = try {
            PDDocument.load(file, MemoryUsageSetting.setupMixed(48L * 1024 * 1024))
        } catch (e: InvalidPasswordException) {
            throw BookParseException(ParseError.PASSWORD_PROTECTED, cause = e)
        } catch (e: Exception) {
            throw BookParseException(ParseError.CORRUPT, cause = e)
        }
        document.use { doc ->
            if (doc.isEncrypted) doc.isAllSecurityToBeRemoved = true
            val info = doc.documentInformation
            val stripper = PDFTextStripper().apply {
                lineSeparator = "\n"
                paragraphStart = ""
                paragraphEnd = PdfPageLines.PARAGRAPH.toString()
                pageStart = ""
                pageEnd = ""
            }
            val total = doc.numberOfPages
            val pages = ArrayList<PdfPageLines>(total)
            for (page in 1..total) {
                onProgress(page, total)
                stripper.startPage = page
                stripper.endPage = page
                val raw = try {
                    stripper.getText(doc)
                } catch (e: Exception) {
                    ""
                }
                pages += PdfPageLines.from(raw)
            }
            val mask = PdfCleanup.keepMask(pages.map { it.lines })
            val paragraphs = pages.mapIndexed { i, p -> p.paragraphs(mask[i]) }
            val words = paragraphs.sumOf { ps -> ps.sumOf { it.count { c -> c == ' ' } + 1 } }
            // (Quasi) nessun testo: PDF scansionato, l'app lo passerà all'OCR.
            if (words < 5 || words < total * 2) {
                throw BookParseException(ParseError.SCANNED_PDF)
            }
            val starts = try {
                outlineStarts(doc)
            } catch (e: Exception) {
                emptyList()
            }
            return ParsedBook(
                title = info?.title?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
                author = info?.author?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
                chapters = PdfCleanup.buildChapters(paragraphs, starts),
            )
        }
    }

    /** Voci di primo e secondo livello del sommario → (pagina 0-based, titolo). */
    private fun outlineStarts(doc: PDDocument): List<Pair<Int, String>> {
        val outline = doc.documentCatalog?.documentOutline ?: return emptyList()
        val out = ArrayList<Pair<Int, String>>()
        fun add(item: PDOutlineItem) {
            val page = try {
                item.findDestinationPage(doc)
            } catch (e: Exception) {
                null
            } ?: return
            val index = doc.pages.indexOf(page)
            if (index >= 0) out += index to TextClean.normalize(item.title.orEmpty())
        }
        for (item in outline.children()) {
            add(item)
            for (child in item.children()) add(child)
        }
        return out
    }
}
