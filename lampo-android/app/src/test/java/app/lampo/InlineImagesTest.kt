package app.lampo

import app.lampo.parser.BookParseException
import app.lampo.parser.DocxParser
import app.lampo.parser.EpubParser
import app.lampo.parser.Fb2Parser
import app.lampo.parser.MobiParser
import app.lampo.parser.ParseError
import app.lampo.parser.ParsedBook
import app.lampo.parser.imageIndex
import app.lampo.parser.imageMarker
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

/** Immagini nel testo (segnaposto [imageMarker]) per EPUB, MOBI/KF8, FB2 e DOCX. */
class InlineImagesTest {

    companion object {
        /** Finta immagine riconoscibile: intestazione del formato + [size] byte pseudo-casuali. */
        fun fake(header: ByteArray, size: Int, seed: Int): ByteArray =
            header + Random(seed).nextBytes(size - header.size)

        private val JPEG_HEAD = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        private val PNG_HEAD = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10)
        private val GIF_HEAD = "GIF89a".toByteArray()

        val cover = fake(JPEG_HEAD, 900, 1)
        val figure = fake(PNG_HEAD, 1200, 2)
        val symbol = fake(GIF_HEAD, 400, 3)
        val spacer = fake(GIF_HEAD, 60, 4)
        val webp = "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + fake("WEBPVP8 ".toByteArray(), 500, 5)
        val svgFile = ("<svg xmlns=\"http://www.w3.org/2000/svg\">" + " ".repeat(400) + "</svg>").toByteArray()

        fun zip(files: Map<String, ByteArray>, suffix: String): File {
            val file = File.createTempFile("test", suffix)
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

        /** Tutti i paragrafi del libro, con i segnaposto sostituiti da "[IMG n]". */
        fun flat(book: ParsedBook): List<String> =
            book.chapters.flatMap { c -> c.paragraphs.map { p -> imageIndex(p)?.let { "[IMG $it]" } ?: p } }
    }

    private fun assertContract(book: ParsedBook) {
        val indices = book.chapters.flatMap { c -> c.paragraphs.mapNotNull { imageIndex(it) } }
        assertEquals(book.images.indices.toList(), indices)
        for (c in book.chapters) for (p in c.paragraphs) {
            if (p.startsWith("\u0003")) assertEquals(imageMarker(imageIndex(p)!!), p)
        }
    }

    // ---- EPUB ----

    private fun epub(chapters: Map<String, String>, extra: Map<String, ByteArray>, coverItem: Boolean = true): File {
        val manifest = chapters.keys.mapIndexed { i, href -> "<item id=\"c$i\" href=\"$href\" media-type=\"application/xhtml+xml\"/>" }
            .joinToString("") +
            (if (coverItem) "<item id=\"cov\" href=\"images/cover.jpg\" media-type=\"image/jpeg\" properties=\"cover-image\"/>" else "")
        val spine = chapters.keys.indices.joinToString("") { "<itemref idref=\"c$it\"/>" }
        val files = linkedMapOf(
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                <rootfiles><rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""".toByteArray(),
            "OPS/book.opf" to """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Libro</dc:title></metadata>
                <manifest>$manifest</manifest><spine>$spine</spine></package>""".toByteArray(),
        )
        chapters.forEach { (href, html) -> files["OPS/$href"] = html.toByteArray() }
        files.putAll(extra)
        return zip(files, ".epub")
    }

    @Test
    fun epubImagesInReadingOrder() {
        val dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(figure)
        val book = EpubParser.parse(
            epub(
                linkedMapOf(
                    // Pagina di copertina: l'immagine è la copertina, non va ripetuta.
                    "text/cover.xhtml" to """<html><body><div><svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink">
                        <image width="600" height="800" xlink:href="../images/cover.jpg"/></svg></div></body></html>""",
                    "text/ch 1.xhtml" to """<html><body><h1>Uno</h1>
                        <p>Prima della figura.</p>
                        <figure><img src="../images/fig%201.png#x" alt="figura"/><figcaption>Didascalia.</figcaption></figure>
                        <p>Testo con <img src="../images/sym.gif"/> simbolo <img src="../images/spacer.gif"/>dentro.</p>
                        <p><img src="http://example.com/remote.jpg"/><img src="../images/vector.svg"/><img src="../images/missing.png"/>Fine.</p>
                        </body></html>""",
                    "text/ch2.xhtml" to """<html><body><p>Ancora <img src="../images/sym.gif"/></p>
                        <p><img src="$dataUri"/></p><p><img src="/OPS/images/w.webp"/></p></body></html>""",
                    // Capitolo con sola immagine: resta.
                    "text/plate.xhtml" to """<html><body><div><img src="../images/fig%201.png"/></div></body></html>""",
                ),
                mapOf(
                    "OPS/images/cover.jpg" to cover,
                    "OPS/images/fig 1.png" to figure,
                    "OPS/images/sym.gif" to symbol,
                    "OPS/images/spacer.gif" to spacer,
                    "OPS/images/vector.svg" to svgFile,
                    "OPS/images/w.webp" to webp,
                ),
            ),
        )
        assertContract(book)
        assertArrayEquals(cover, book.coverImage)
        assertEquals(listOf("Uno", "", ""), book.chapters.map { it.title })
        assertEquals(
            listOf(
                "Uno", "Prima della figura.", "[IMG 0]", "Didascalia.",
                "Testo con", "[IMG 1]", "simbolo dentro.", "Fine.",
                "Ancora", "[IMG 2]", "[IMG 3]", "[IMG 4]",
                "[IMG 5]",
            ),
            flat(book),
        )
        assertEquals(listOf(imageMarker(5)), book.chapters[2].paragraphs)
        val expected = listOf(figure, symbol, symbol, figure, webp, figure)
        assertEquals(expected.size, book.images.size)
        expected.forEachIndexed { i, b -> assertArrayEquals("image $i", b, book.images[i]) }
        // Stesso file ripetuto: stessi byte in memoria.
        assertSame(book.images[1], book.images[2])
    }

    @Test
    fun epubWithOnlyImagesIsNotEmptyButNoTextNoImagesIs() {
        val book = EpubParser.parse(
            epub(mapOf("a.xhtml" to "<html><body><img src=\"f.png\"/></body></html>"), mapOf("OPS/f.png" to figure), coverItem = false),
        )
        assertEquals(listOf("[IMG 0]"), flat(book))
        try {
            EpubParser.parse(epub(mapOf("a.xhtml" to "<html><body><img src=\"s.gif\"/></body></html>"), mapOf("OPS/s.gif" to spacer), coverItem = false))
            fail("expected NO_TEXT")
        } catch (e: BookParseException) {
            assertEquals(ParseError.NO_TEXT, e.reason)
        }
    }

    // ---- MOBI / KF8 ----

    @Test
    fun mobi6RecindexImages() {
        val html = "<html><body><p><img recindex=\"00001\"/></p><mbp:pagebreak/>" +
            "<h2>Capitolo</h2><p>Prima <img recindex=\"00002\" align=\"middle\"/> dopo.</p>" +
            "<p><img recindex=\"3\"/></p><p><img recindex=\"00009\"/>Fine <img hirecindex=\"00002\"/></p></body></html>"
        val text = html.toByteArray()
        // record: 0 header, 1 testo, 2 copertina (immagine 1), 3 figura, 4 spaziatore
        val r0 = MobiFixture.record0(textRecords = 1, textLength = text.size, firstImage = 2, exth = listOf(201 to MobiFixture.be32(0)))
        val book = MobiParser.parse(MobiFixture.palmDb(listOf(r0, text, cover, figure, spacer)))
        assertContract(book)
        assertArrayEquals(cover, book.coverImage)
        assertEquals(listOf("Capitolo"), book.chapters.map { it.title })
        assertEquals(listOf("Capitolo", "Prima", "[IMG 0]", "dopo.", "Fine", "[IMG 1]"), flat(book))
        assertArrayEquals(figure, book.images[0])
        assertArrayEquals(figure, book.images[1])
    }

    @Test
    fun standaloneKf8KindleEmbedImages() {
        val xhtml = "<html><body><h1>Uno</h1><p>Testo <img src=\"kindle:embed:0002?mime=image/png\"/> dopo.</p>" +
            "<p><img src=\"kindle:embed:000A?mime=image/gif\"/></p>" +
            "<svg><image xlink:href=\"kindle:embed:0001?mime=image/jpeg\"/></svg><p>Fine.</p></body></html>"
        val flow = xhtml.toByteArray()
        // record: 0 header, 1 testo, 2..11 risorse (1 = copertina, 2 = figura, 10 = simbolo)
        val resources = MutableList(10) { "RESC".toByteArray() + ByteArray(300) }
        resources[0] = cover
        resources[1] = figure
        resources[9] = symbol
        val r0 = MobiFixture.record0(version = 8, textRecords = 1, textLength = flow.size, firstImage = 2, exth = listOf(201 to MobiFixture.be32(0)))
        val book = MobiParser.parse(MobiFixture.palmDb(listOf(r0, flow) + resources))
        assertContract(book)
        assertEquals(listOf("Uno", "Testo", "[IMG 0]", "dopo.", "[IMG 1]", "Fine."), flat(book))
        assertArrayEquals(figure, book.images[0])
        assertArrayEquals(symbol, book.images[1])
    }

    @Test
    fun combinedFileKf8UsesSharedImages() {
        val mobi6 = "<html><body><p>Versione MOBI 6 <img recindex=\"00002\"/></p></body></html>".toByteArray()
        val kf8 = "<html><body><p>Versione KF8.</p><p><img src=\"kindle:embed:0002?mime=image/png\"/></p></body></html>".toByteArray()
        // record: 0 r0 MOBI6, 1 testo, 2 copertina, 3 figura, 4 BOUNDARY, 5 r0 KF8 (nessun indice di risorse), 6 testo KF8
        val r0 = MobiFixture.record0(textRecords = 1, textLength = mobi6.size, firstImage = 2, exth = listOf(121 to MobiFixture.be32(5)))
        val k0 = MobiFixture.record0(version = 8, textRecords = 1, textLength = kf8.size)
        val book = MobiParser.parse(MobiFixture.palmDb(listOf(r0, mobi6, cover, figure, "BOUNDARY".toByteArray(), k0, kf8)))
        assertEquals(listOf("Versione KF8.", "[IMG 0]"), flat(book))
        assertArrayEquals(figure, book.images.single())
    }

    @Test
    fun mobiHeadingMarkersDoNotCollideWithImages() {
        val html = "<html><body><h1>Titolo</h1><p><img recindex=\"1\"/></p></body></html>".toByteArray()
        val r0 = MobiFixture.record0(textRecords = 1, textLength = html.size, firstImage = 2)
        val book = MobiParser.parse(MobiFixture.palmDb(listOf(r0, html, figure)))
        assertEquals("Titolo", book.chapters.single().title)
        assertEquals(listOf("Titolo", "[IMG 0]"), flat(book))
    }

    // ---- FB2 ----

    @Test
    fun fb2BinaryImages() {
        fun b64(b: ByteArray) = Base64.getMimeEncoder().encodeToString(b)
        val fb2 = """<?xml version="1.0" encoding="utf-8"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:xlink="http://www.w3.org/1999/xlink">
  <description><title-info><book-title>Libro</book-title><coverpage><image xlink:href="#cover.jpg"/></coverpage></title-info></description>
  <body>
    <image xlink:href="#cover.jpg"/>
    <section>
      <title><p>Capitolo</p></title>
      <p>Prima.</p>
      <image xlink:href="#fig.png"/>
      <p>Testo <image xlink:href="#sym"/> con simbolo<image xlink:href="#spacer"/>.</p>
      <p>Fine <image xlink:href="#missing"/></p>
    </section>
    <section><title><p>Tavola</p></title><image xlink:href="#fig.png"/></section>
  </body>
  <binary id="cover.jpg" content-type="image/jpeg">${b64(cover)}</binary>
  <binary id="fig.png" content-type="image/png">${b64(figure)}</binary>
  <binary id="sym" content-type="image/gif">${b64(symbol)}</binary>
  <binary id="spacer" content-type="image/gif">${b64(spacer)}</binary>
</FictionBook>"""
        val book = Fb2Parser.parse(fb2.toByteArray())
        assertContract(book)
        assertArrayEquals(cover, book.coverImage)
        assertEquals(listOf("Capitolo", "Tavola"), book.chapters.map { it.title })
        assertEquals(
            listOf("Capitolo", "Prima.", "[IMG 0]", "Testo", "[IMG 1]", "con simbolo.", "Fine", "Tavola", "[IMG 2]"),
            flat(book),
        )
        listOf(figure, symbol, figure).forEachIndexed { i, b -> assertArrayEquals(b, book.images[i]) }
    }

    // ---- DOCX ----

    @Test
    fun docxDrawingAndVmlImages() {
        val ns = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" " +
            "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" " +
            "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" " +
            "xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\" " +
            "xmlns:v=\"urn:schemas-microsoft-com:vml\" " +
            "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
        fun drawing(rid: String) = "<w:r><w:drawing><wp:inline><a:graphic><a:graphicData><pic:pic><pic:blipFill>" +
            "<a:blip r:embed=\"$rid\"/></pic:blipFill></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"
        val body = "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>Capitolo</w:t></w:r></w:p>" +
            "<w:p><w:r><w:t>Prima del disegno</w:t></w:r>${drawing("rId5")}<w:r><w:t>dopo.</w:t></w:r></w:p>" +
            "<w:p>${drawing("rId6")}</w:p>" +
            "<w:p><w:r><w:pict><v:shape><v:imagedata r:id=\"rId7\" o:title=\"\"/></v:shape></w:pict></w:r><w:r><w:t>VML.</w:t></w:r></w:p>" +
            // Alternativa: solo mc:Choice conta, il Fallback (VML) duplicherebbe l'immagine.
            "<w:p><w:r><mc:AlternateContent><mc:Choice>${drawing("rId5")}</mc:Choice>" +
            "<mc:Fallback><w:pict><v:imagedata r:id=\"rId5\"/></w:pict></mc:Fallback></mc:AlternateContent></w:r></w:p>" +
            "<w:p>${drawing("rId8")}${drawing("rId9")}<w:r><w:t>Fine.</w:t></w:r></w:p>"
        val rels = """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.png"/>
            <Relationship Id="rId6" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/spacer.gif"/>
            <Relationship Id="rId7" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="/word/media/image2.gif"/>
            <Relationship Id="rId8" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="http://example.com/x.png" TargetMode="External"/>
            <Relationship Id="rId9" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/missing.png"/>
            </Relationships>"""
        val file = zip(
            linkedMapOf(
                "[Content_Types].xml" to "<Types/>".toByteArray(),
                "word/document.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document $ns><w:body>$body</w:body></w:document>".toByteArray(),
                "word/_rels/document.xml.rels" to rels.toByteArray(),
                "word/media/image1.png" to figure,
                "word/media/spacer.gif" to spacer,
                "word/media/image2.gif" to symbol,
            ),
            ".docx",
        )
        val book = DocxParser.parse(file)
        assertContract(book)
        assertEquals(listOf("Capitolo"), book.chapters.map { it.title })
        assertEquals(
            listOf("Capitolo", "Prima del disegno", "[IMG 0]", "dopo.", "[IMG 1]", "VML.", "[IMG 2]", "Fine."),
            flat(book),
        )
        listOf(figure, symbol, figure).forEachIndexed { i, b -> assertArrayEquals(b, book.images[i]) }
    }

    @Test
    fun capAt400Images() {
        val imgs = (0 until 450).joinToString("") { "<p>w$it <img src=\"f.png\"/></p>" }
        val book = EpubParser.parse(
            epub(mapOf("a.xhtml" to "<html><body>$imgs</body></html>"), mapOf("OPS/f.png" to figure), coverItem = false),
        )
        assertContract(book)
        assertEquals(400, book.images.size)
        assertTrue(flat(book).contains("w449"))
    }
}
