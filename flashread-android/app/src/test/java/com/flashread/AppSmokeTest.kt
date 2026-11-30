package com.flashread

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
import com.flashread.data.BookImporter
import com.flashread.data.BookFormat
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
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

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

    @Test
    fun importPdfAndRead() {
        val app = ApplicationProvider.getApplicationContext<FlashReadApplication>()
        val pdf = makePdf()
        val id = BookImporter.import(app, app.repository, Uri.fromFile(pdf)) {}
        val book = app.repository.get(id)!!
        assertEquals("Il sentiero dei nidi", book.title)
        assertEquals(BookFormat.PDF, book.format)
        val text = app.repository.textFile(id).readText()
        assertTrue(text, text.contains("straordinariamente"))
        assertTrue(app.repository.textFile(id).let { com.flashread.reader.Tokenizer.readCache(it) }.words.contains("straordinariamente"))
        assertTrue(text, text.contains("\u0001Pagina 2"))

        // Reimportare lo stesso file non crea un duplicato.
        assertEquals(id, BookImporter.import(app, app.repository, Uri.fromFile(pdf)) {})
        assertEquals(1, app.repository.books.value.size)
        app.repository.updatePosition(id, 25)

        compose.waitForIdle()
        compose.onNodeWithText("Il sentiero dei nidi").assertExists()
        saveScreen("1-libreria")

        compose.onNodeWithText("Il sentiero dei nidi").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("parole al minuto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("300 parole al minuto").assertExists()
        saveScreen("2-lettore-pausa")

        compose.onNodeWithContentDescription("Più veloce").performClick()
        compose.onNodeWithText("325 parole al minuto").assertExists()
        assertEquals(325, app.repository.settings.value.wpm)

        compose.onNodeWithContentDescription("Indice").performClick()
        compose.onNodeWithText("Pagina 2").assertExists()
        saveDialog("3-indice")
        compose.onNodeWithText("Pagina 2").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("Impostazioni").performClick()
        saveDialog("4-impostazioni")
        compose.onNodeWithText("Scuro").performClick()
        compose.onNodeWithText("Fatto").performClick()
        compose.waitForIdle()

        val start = app.repository.get(id)!!.position
        compose.onNodeWithContentDescription("Leggi").performClick()
        // 3 secondi a 325 parole/min: almeno qualche parola deve scorrere.
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        saveScreen("5-lettore-scuro-in-lettura")
        compose.onNodeWithContentDescription("Pausa").performClick()
        compose.waitForIdle()
        val end = app.repository.get(id)!!.position
        assertTrue("start=$start end=$end", end - start in 5..17)
    }
}
