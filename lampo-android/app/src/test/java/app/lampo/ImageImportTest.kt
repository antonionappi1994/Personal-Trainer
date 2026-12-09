package app.lampo

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.lampo.data.BookImporter
import app.lampo.data.ImportSource
import app.lampo.parser.imageIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Dall'EPUB al lettore: l'immagine viene salvata e il segnaposto resta nel testo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ImageImportTest {
    private fun png(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) for (x in 0 until w) bmp.setPixel(x, y, Color.rgb(x % 256, y % 256, 90))
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun epub(): File {
        val files = linkedMapOf(
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                <rootfiles><rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""".toByteArray(),
            "OPS/book.opf" to """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Illustrato</dc:title></metadata>
                <manifest><item id="c0" href="c0.xhtml" media-type="application/xhtml+xml"/>
                <item id="i0" href="img/map.png" media-type="image/png"/>
                <item id="i1" href="img/broken.png" media-type="image/png"/></manifest>
                <spine><itemref idref="c0"/></spine></package>""".toByteArray(),
            "OPS/c0.xhtml" to """<html xmlns="http://www.w3.org/1999/xhtml"><body><h1>Mappa</h1>
                <p>Ecco la mappa del regno.</p><p><img src="img/map.png"/></p>
                <p><img src="img/broken.png"/></p><p>Fine del capitolo.</p></body></html>""".toByteArray(),
            "OPS/img/map.png" to png(2400, 600),
            // Intestazione PNG valida ma contenuto illeggibile: va scartata in fase di salvataggio.
            "OPS/img/broken.png" to (byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(400) { 7 }),
        )
        val f = File.createTempFile("book", ".epub")
        ZipOutputStream(f.outputStream()).use { z ->
            files.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
        }
        return f
    }

    @Test
    fun imageSurvivesImportAndLoads() {
        val ctx = ApplicationProvider.getApplicationContext<LampoApplication>()
        val id = BookImporter.import(ctx, ImportSource.File(Uri.fromFile(epub())), true, {}, {})
        val text = runBlocking { ctx.books.loadText(id) }
        val images = text.words.indices.mapNotNull { text.imageAt(it) }
        assertEquals(listOf(0), images)
        val at = text.words.indexOfFirst { imageIndex(it) != null }
        assertEquals("regno.", text.words[at - 1])
        assertEquals("Fine", text.words[at + 1])
        val bmp = ctx.books.images.load(id, 0, 800)
        assertNotNull(bmp); bmp!!
        assertTrue(maxOf(bmp.width, bmp.height) <= 1600)
        assertEquals(4f, bmp.width.toFloat() / bmp.height, 0.05f)
        // Eliminando il libro spariscono anche le immagini.
        ctx.books.delete(id)
        assertTrue(!ctx.books.images.dir(id).exists())
    }
}
