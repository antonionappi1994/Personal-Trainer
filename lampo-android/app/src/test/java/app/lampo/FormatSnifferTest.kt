package app.lampo

import app.lampo.parser.BookParseException
import app.lampo.parser.DetectedFormat
import app.lampo.parser.FormatSniffer
import app.lampo.parser.ParseError
import app.lampo.parser.Parsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class FormatSnifferTest {
    private fun file(bytes: ByteArray, suffix: String = ".bin"): File = File.createTempFile("sniff", suffix).apply {
        writeBytes(bytes)
        deleteOnExit()
    }

    private fun detect(bytes: ByteArray, name: String? = null, mime: String? = null) = FormatSniffer.detect(file(bytes), name, mime)

    @Test
    fun detectsByMagicBytes() {
        assertEquals(DetectedFormat.PDF, detect("%PDF-1.7\n%âãÏÓ\n".toByteArray(), "x.txt"))
        assertEquals(DetectedFormat.MOBI, detect(MobiFixture.palmDb(listOf(MobiFixture.record0(), "<p>x</p>".toByteArray())), "book.azw3"))
        assertEquals(
            DetectedFormat.FB2,
            detect("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<FictionBook xmlns=\"x\"><body/></FictionBook>".toByteArray()),
        )
        assertEquals(DetectedFormat.HTML, detect("﻿  <!DOCTYPE html><html><body>x</body></html>".toByteArray()))
        assertEquals(DetectedFormat.HTML, detect("<HTML><body>x</body></HTML>".toByteArray()))
        assertEquals(DetectedFormat.HTML, detect("<div><p>frammento</p></div>".toByteArray(), "pagina.htm"))
        assertEquals(DetectedFormat.TXT, detect("<div>non so</div>".toByteArray(), "nota.txt"))
        assertEquals(DetectedFormat.TXT, detect("Testo semplice, città.\n".toByteArray(), null, "text/plain"))
        assertNull(detect(byteArrayOf(1, 2, 0, 4, 5)))
        assertNull(detect(ByteArray(0)))
    }

    @Test
    fun detectsZipContainers() {
        val epub = DocxParserTest.zip(mapOf("mimetype" to "application/epub+zip", "OEBPS/x.xhtml" to "<html/>"), ".zip")
        assertEquals(DetectedFormat.EPUB, FormatSniffer.detect(epub, "libro.zip", null))
        val epub2 = DocxParserTest.zip(mapOf("META-INF/container.xml" to "<container/>"), ".zip")
        assertEquals(DetectedFormat.EPUB, FormatSniffer.detect(epub2, null, null))
        assertEquals(DetectedFormat.DOCX, FormatSniffer.detect(DocxParserTest.sampleDocx(), null, null))
        val fb2zip = DocxParserTest.zip(mapOf("libro.fb2" to "<FictionBook/>"), ".zip")
        assertEquals(DetectedFormat.FB2, FormatSniffer.detect(fb2zip, null, null))
        val other = DocxParserTest.zip(mapOf("a.txt" to "ciao"), ".zip")
        assertNull(FormatSniffer.detect(other, "a.zip", "application/zip"))
    }

    @Test
    fun parsersDispatchAndFallbackTitle() {
        val docx = Parsers.parse(DocxParserTest.sampleDocx(), DetectedFormat.DOCX, "Ripiego")
        assertEquals("Report 2025", docx.title)
        val txt = Parsers.parse(file("Una riga.\nAltra riga.".toByteArray(), ".txt"), DetectedFormat.TXT, "Note")
        assertEquals("Note", txt.title)
        val words = (1..40).joinToString(" ") { "parola$it" }
        val html = Parsers.parse(file("<html><body><article><p>$words</p></article></body></html>".toByteArray(), ".html"), DetectedFormat.HTML, "Pagina")
        assertEquals("Pagina", html.title)
        assertEquals(words, html.chapters.single().paragraphs.single())
        val mobi = MobiFixture.palmDb(listOf(MobiFixture.record0(fullName = ""), "<p>Ciao mondo.</p>".toByteArray()))
        assertEquals("Libro", Parsers.parse(file(mobi), DetectedFormat.MOBI, "Libro").title)
        try {
            Parsers.parse(file("%PDF-1.4".toByteArray()), DetectedFormat.PDF, "x")
            fail()
        } catch (e: BookParseException) {
            assertEquals(ParseError.UNSUPPORTED_FORMAT, e.reason)
        }
    }
}
