package app.lampo

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.lampo.data.BookImporter
import app.lampo.data.ImportSource
import app.lampo.data.LibraryFullException
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import app.lampo.reader.Tokenizer
import app.lampo.data.BookFormat
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class AppSmokeTest {
    /** Salta l'introduzione: scrive la preferenza prima che l'activity parta. */
    private val skipOnboarding = object : org.junit.rules.ExternalResource() {
        override fun before() {
            ApplicationProvider.getApplicationContext<android.content.Context>()
                .getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("onboardingDone", true).commit()
        }
    }
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(skipOnboarding).around(compose)

    private val outDir = File("build/screenshots").apply { mkdirs() }

    private fun saveView(view: android.view.View, name: String) {
        compose.waitForIdle()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun saveScreen(name: String) = saveView(compose.activity.window.decorView, name)

    /** L'ultima finestra aggiunta (il dialog aperto). */
    private fun saveDialog(name: String) {
        compose.waitForIdle()
        val wmg = Class.forName("android.view.WindowManagerGlobal")
        val instance = wmg.getMethod("getInstance").invoke(null)
        val views = wmg.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<*>
        saveView(views.last() as android.view.View, name)
    }

    private fun makePdf(): File {
        val file = File.createTempFile("libro", ".pdf")
        PDDocument().use { doc ->
            doc.documentInformation.title = "Il sentiero dei nidi"
            doc.documentInformation.author = "Autore di Prova"
            val lines = listOf(
                "Nel mezzo del cammino di nostra vita mi ritrovai per una selva oscura,",
                "che la diritta via era smarrita. Ahi quanto a dir qual era e cosa dura",
                "esta selva selvaggia e aspra e forte, che nel pensier rinova la paura!",
            )
            repeat(2) { pageNo ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.setLeading(16f)
                    cs.newLineAtOffset(60f, 700f)
                    cs.showText("Pagina ${pageNo + 1}. Lettura rapida con straordinaria-")
                    cs.newLine()
                    cs.showText("mente poche parole alla volta.")
                    cs.newLine()
                    for (l in lines) {
                        cs.showText(l)
                        cs.newLine()
                    }
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    private fun import(app: LampoApplication, file: File) =
        BookImporter.import(app, ImportSource.File(Uri.fromFile(file)), isPro = false, onProgress = {}, checkCancelled = {})

    @Test
    fun importPdfAndRead() {
        val app = ApplicationProvider.getApplicationContext<LampoApplication>()
        val pdf = makePdf()
        val id = import(app, pdf)
        val book = app.books.get(id)!!
        assertEquals("Il sentiero dei nidi", book.title)
        assertEquals(BookFormat.PDF, book.format)
        val text = app.books.textFile(id).readText()
        assertTrue(text, text.contains("straordinariamente"))
        assertTrue(Tokenizer.readCache(app.books.textFile(id)).words.contains("straordinariamente"))

        // Reimportare lo stesso file non crea un duplicato.
        assertEquals(id, import(app, pdf))
        assertEquals(1, app.books.books.value.size)
        app.books.updatePosition(id, 25)

        compose.waitForIdle()
        compose.onAllNodesWithText("Il sentiero dei nidi").onFirst().assertExists()
        saveScreen("1-library")

        compose.onAllNodesWithText("Il sentiero dei nidi").onFirst().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("300 wpm").fetchSemanticsNodes().isNotEmpty() }
        saveScreen("2-reader-paused")

        compose.onNodeWithContentDescription("Faster").performClick()
        compose.onNodeWithText("325 wpm").assertExists()
        assertEquals(325, app.settings.settings.value.wpm)

        compose.onNodeWithContentDescription("Contents").performClick()
        compose.waitForIdle()
        saveDialog("3-contents")
        compose.onAllNodesWithText("Page 2").onFirst().performClick()
        compose.waitForIdle()

        val start = app.books.get(id)!!.position
        compose.onNodeWithContentDescription("Play").performClick()
        // 3 secondi a 325 parole/min: qualche parola deve scorrere (partenza dolce inclusa).
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        saveScreen("4-reader-playing")
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.waitForIdle()
        val end = app.books.get(id)!!.position
        assertTrue("start=$start end=$end", end - start in 4..17)
    }
}
