package app.lampo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.lampo.parser.BookParseException
import app.lampo.parser.ParseError
import app.lampo.parser.PdfParser
import app.lampo.parser.imageIndex
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File

/** Immagini nei PDF: estratte per pagina, senza loghi ripetuti né immagini minuscole. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class PdfImagesTest {

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun bitmap(w: Int, h: Int, alpha: Boolean = false): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) for (x in 0 until w) {
            val a = if (alpha && x < w / 2) 0 else 255
            bmp.setPixel(x, y, Color.argb(a, (x * 7) % 256, (y * 5) % 256, 120))
        }
        // Opaca: JPEGFactory/LosslessFactory non aggiungono una SMask.
        bmp.setHasAlpha(alpha)
        return bmp
    }

    private class PageSpec(val lines: List<String>, val images: List<PDImageXObject> = emptyList(), val form: PDImageXObject? = null)

    private fun makePdf(build: (PDDocument) -> List<PageSpec>, outline: List<Pair<String, Int>>? = null): File {
        val file = File.createTempFile("images", ".pdf")
        file.deleteOnExit()
        PDDocument().use { doc ->
            for (spec in build(doc)) {
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.setLeading(16f)
                    cs.newLineAtOffset(60f, 700f)
                    for (l in spec.lines) {
                        if (l.isNotEmpty()) cs.showText(l)
                        cs.newLine()
                    }
                    cs.endText()
                    spec.images.forEachIndexed { i, img -> cs.drawImage(img, 60f + i * 10, 100f + i * 10, 120f, 90f) }
                    spec.form?.let { img ->
                        // L'immagine dentro un form XObject (riconosciuta ricorsivamente).
                        val resources = PDResources()
                        val name = resources.add(img)
                        val content = "q 100 0 0 100 0 0 cm /${name.name} Do Q".toByteArray()
                        val form = PDFormXObject(PDStream(doc, ByteArrayInputStream(content)))
                        form.resources = resources
                        form.bBox = PDRectangle(0f, 0f, 100f, 100f)
                        cs.drawForm(form)
                    }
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

    private fun isJpeg(b: ByteArray) = b.size > 2 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()
    private fun isPng(b: ByteArray) = b.size > 4 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte()

    @Test
    fun keepsPageImagesSkipsLogosAndTinyImages() {
        val book = PdfParser.parse(
            makePdf({ doc ->
                val photo = JPEGFactory.createFromImage(doc, bitmap(160, 120))
                val logo = LosslessFactory.createFromImage(doc, bitmap(80, 80))
                val tiny = LosslessFactory.createFromImage(doc, bitmap(20, 20))
                val transparent = LosslessFactory.createFromImage(doc, bitmap(64, 64, alpha = true))
                val wide = LosslessFactory.createFromImage(doc, bitmap(2400, 300))
                listOf(
                    PageSpec(listOf("Pagina uno con una foto."), listOf(photo, logo)),
                    PageSpec(listOf("Pagina due con un disegno trasparente."), listOf(logo, tiny), form = transparent),
                    PageSpec(listOf("Pagina tre con il solo logo."), listOf(logo)),
                    PageSpec(listOf("Pagina quattro, di nuovo la foto."), listOf(photo)),
                    PageSpec(listOf("Pagina cinque, panorama."), listOf(wide)),
                )
            }),
        ) { _, _ -> }
        val pages = book.chapters.map { c -> c.paragraphs.map { p -> imageIndex(p)?.let { "[IMG $it]" } ?: p } }
        assertEquals(
            listOf(
                listOf("Pagina uno con una foto.", "[IMG 0]"),
                listOf("Pagina due con un disegno trasparente.", "[IMG 1]"),
                listOf("Pagina tre con il solo logo."),
                listOf("Pagina quattro, di nuovo la foto.", "[IMG 2]"),
                listOf("Pagina cinque, panorama.", "[IMG 3]"),
            ),
            pages,
        )
        assertEquals(4, book.images.size)
        assertTrue(isJpeg(book.images[0]))
        assertTrue(isPng(book.images[1]))
        assertArrayEquals(book.images[0], book.images[2])
        val photo = BitmapFactory.decodeByteArray(book.images[0], 0, book.images[0].size)
        assertEquals(160 to 120, photo.width to photo.height)
        val transparent = BitmapFactory.decodeByteArray(book.images[1], 0, book.images[1].size)
        assertEquals(64 to 64, transparent.width to transparent.height)
        assertEquals(0, Color.alpha(transparent.getPixel(5, 5)))
        val wide = BitmapFactory.decodeByteArray(book.images[3], 0, book.images[3].size)
        assertEquals(1600 to 200, wide.width to wide.height)
    }

    @Test
    fun imagesFollowPageTextWithOutline() {
        val book = PdfParser.parse(
            makePdf(
                { doc ->
                    val figure = JPEGFactory.createFromImage(doc, bitmap(100, 100))
                    listOf(
                        PageSpec(listOf("Capitolo primo", "", "Una frase che comincia qui", "e continua alla pagina succes-"), listOf(figure)),
                        PageSpec(listOf("siva fino a chiudersi.", "", "Altro paragrafo del capitolo.")),
                        PageSpec(listOf("Capitolo secondo", "", "Testo del secondo capitolo qui.")),
                    )
                },
                outline = listOf("Capitolo primo" to 0, "Capitolo secondo" to 2),
            ),
        ) { _, _ -> }
        assertEquals(listOf("Capitolo primo", "Capitolo secondo"), book.chapters.map { it.title })
        val first = book.chapters[0].paragraphs.map { p -> imageIndex(p)?.let { "[IMG $it]" } ?: p }
        assertEquals(
            listOf(
                "Capitolo primo",
                "Una frase che comincia qui e continua alla pagina successiva fino a chiudersi.",
                "[IMG 0]",
                "Altro paragrafo del capitolo.",
            ),
            first,
        )
        assertEquals(1, book.images.size)
    }

    @Test
    fun scannedPdfIsStillDetectedDespiteImages() {
        try {
            PdfParser.parse(
                makePdf({ doc ->
                    List(3) { PageSpec(emptyList(), listOf(JPEGFactory.createFromImage(doc, bitmap(200, 300)))) }
                }),
            ) { _, _ -> }
            fail("expected SCANNED_PDF")
        } catch (e: BookParseException) {
            assertEquals(ParseError.SCANNED_PDF, e.reason)
        }
    }
}
