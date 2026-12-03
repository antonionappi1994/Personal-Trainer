package app.lampo

import androidx.test.core.app.ApplicationProvider
import app.lampo.parser.BookParseException
import app.lampo.parser.ParseError
import app.lampo.parser.PdfParser
import app.lampo.parser.pageTitle
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PdfParserTest {

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    /** Ogni pagina: intestazione ripetuta, righe di testo, numero di pagina in fondo. */
    private fun makePdf(pages: List<List<String>>, outline: List<Pair<String, Int>>?): File {
        val file = File.createTempFile("test", ".pdf")
        file.deleteOnExit()
        PDDocument().use { doc ->
            doc.documentInformation.title = "Titolo PDF"
            pages.forEachIndexed { i, lines ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 10f)
                    cs.newLineAtOffset(60f, 760f)
                    cs.showText("Rivista di prova - numero ${i + 7}")
                    cs.endText()
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.setLeading(16f)
                    cs.newLineAtOffset(60f, 700f)
                    for (l in lines) {
                        if (l.isEmpty()) cs.newLine() else cs.showText(l)
                        cs.newLine()
                    }
                    cs.endText()
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 10f)
                    cs.newLineAtOffset(300f, 40f)
                    cs.showText("${i + 1}")
                    cs.endText()
                }
            }
            if (outline != null) {
                val root = PDDocumentOutline()
                for ((title, page) in outline) {
                    root.addLast(PDOutlineItem().apply {
                        this.title = title
                        destination = PDPageFitDestination().apply { setPage(doc.getPage(page)) }
                    })
                }
                doc.documentCatalog.documentOutline = root
            }
            doc.save(file)
        }
        return file
    }

    private val pages = listOf(
        listOf("Prefazione breve del curatore della raccolta."),
        listOf("Capitolo primo", "", "Una frase molto lunga che comincia qui", "e prosegue nella pagina succes-"),
        listOf("siva fino a chiudersi.", "", "Altro paragrafo del primo capitolo."),
        listOf("Capitolo secondo", "", "Testo del secondo capitolo."),
        listOf("Ultima pagina del secondo capitolo."),
    )

    @Test
    fun usesOutlineAndRemovesHeadersAndPageNumbers() {
        val book = PdfParser.parse(makePdf(pages, listOf("Capitolo primo" to 1, "Capitolo secondo" to 3))) { _, _ -> }
        assertEquals("Titolo PDF", book.title)
        assertEquals(listOf("", "Capitolo primo", "Capitolo secondo"), book.chapters.map { it.title })
        assertEquals(listOf("Prefazione breve del curatore della raccolta."), book.chapters[0].paragraphs)
        assertEquals(
            listOf(
                "Capitolo primo",
                "Una frase molto lunga che comincia qui e prosegue nella pagina successiva fino a chiudersi.",
                "Altro paragrafo del primo capitolo.",
            ),
            book.chapters[1].paragraphs,
        )
        assertEquals(
            listOf("Capitolo secondo", "Testo del secondo capitolo.", "Ultima pagina del secondo capitolo."),
            book.chapters[2].paragraphs,
        )
    }

    @Test
    fun withoutOutlineOneChapterPerPage() {
        val progress = ArrayList<Int>()
        val book = PdfParser.parse(makePdf(pages, null)) { page, _ -> progress += page }
        assertEquals((1..5).toList(), progress)
        assertEquals((1..5).map { pageTitle(it) }, book.chapters.map { it.title })
        assertEquals(listOf("siva fino a chiudersi.", "Altro paragrafo del primo capitolo."), book.chapters[2].paragraphs)
    }

    @Test
    fun noTextIsScanned() {
        try {
            PdfParser.parse(makePdf(List(4) { emptyList() }, null)) { _, _ -> }
            fail()
        } catch (e: BookParseException) {
            assertEquals(ParseError.SCANNED_PDF, e.reason)
        }
    }
}
