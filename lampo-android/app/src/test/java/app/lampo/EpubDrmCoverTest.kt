package app.lampo

import app.lampo.parser.BookParseException
import app.lampo.parser.EpubParser
import app.lampo.parser.ParseError
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubDrmCoverTest {
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 1, 2)
    private val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 9)

    private fun epub(opfManifest: String, opfMeta: String = "", extra: Map<String, ByteArray> = emptyMap()): File {
        val files = linkedMapOf(
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                <rootfiles><rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""".toByteArray(),
            "OPS/book.opf" to """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Libro</dc:title>$opfMeta</metadata>
                <manifest><item id="c1" href="c1.xhtml" media-type="application/xhtml+xml"/>$opfManifest</manifest>
                <spine><itemref idref="c1"/></spine></package>""".toByteArray(),
            "OPS/c1.xhtml" to "<html><body><p>Testo del libro.</p></body></html>".toByteArray(),
        )
        files.putAll(extra)
        val file = File.createTempFile("test", ".epub")
        file.deleteOnExit()
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return file
    }

    private fun encryption(vararg algorithms: String) = """<?xml version="1.0"?>
        <encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
        ${algorithms.mapIndexed { i, a -> """<enc:EncryptedData><enc:EncryptionMethod Algorithm="$a"/>
            <enc:CipherData><enc:CipherReference URI="OPS/res$i"/></enc:CipherData></enc:EncryptedData>""" }.joinToString("")}
        </encryption>""".toByteArray()

    private fun assertDrm(file: File) {
        try {
            EpubParser.parse(file)
            fail("expected DRM_PROTECTED")
        } catch (e: BookParseException) {
            assertEquals(ParseError.DRM_PROTECTED, e.reason)
        }
    }

    @Test
    fun aesEncryptionIsDrm() {
        assertDrm(epub("", extra = mapOf("META-INF/encryption.xml" to encryption("http://www.w3.org/2001/04/xmlenc#aes128-cbc"))))
        assertDrm(
            epub(
                "",
                extra = mapOf(
                    "META-INF/encryption.xml" to encryption("http://www.idpf.org/2008/embedding", "http://www.w3.org/2001/04/xmlenc#aes256-cbc"),
                ),
            ),
        )
    }

    @Test
    fun rightsXmlIsDrm() {
        assertDrm(epub("", extra = mapOf("META-INF/rights.xml" to "<rights/>".toByteArray())))
    }

    @Test
    fun fontObfuscationIsNotDrm() {
        val file = epub(
            "",
            extra = mapOf("META-INF/encryption.xml" to encryption("http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC")),
        )
        val book = EpubParser.parse(file)
        assertEquals(listOf("Testo del libro."), book.chapters.single().paragraphs)
        assertNull(book.coverImage)
    }

    @Test
    fun epub3CoverImageProperty() {
        val file = epub(
            """<item id="img1" href="images/cover-small.jpg" media-type="image/jpeg"/>
               <item id="img2" href="images/front.png" media-type="image/png" properties="cover-image"/>""",
            extra = mapOf("OPS/images/front.png" to png, "OPS/images/cover-small.jpg" to jpg),
        )
        assertArrayEquals(png, EpubParser.parse(file).coverImage)
    }

    @Test
    fun epub2MetaCover() {
        val file = epub(
            """<item id="copertina" href="img/a.jpg" media-type="image/jpeg"/><item id="x" href="img/b.png" media-type="image/png"/>""",
            opfMeta = """<meta name="cover" content="copertina"/>""",
            extra = mapOf("OPS/img/a.jpg" to jpg, "OPS/img/b.png" to png),
        )
        assertArrayEquals(jpg, EpubParser.parse(file).coverImage)
    }

    @Test
    fun coverByNameFallback() {
        val file = epub(
            """<item id="x" href="img/b.png" media-type="image/png"/><item id="y" href="img/Cover.jpg" media-type="image/jpeg"/>""",
            extra = mapOf("OPS/img/Cover.jpg" to jpg, "OPS/img/b.png" to png),
        )
        assertArrayEquals(jpg, EpubParser.parse(file).coverImage)
    }
}
