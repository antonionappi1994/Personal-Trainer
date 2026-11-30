package com.flashread

import com.flashread.parser.EpubParser
import com.flashread.parser.TxtParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ParserTest {
    private fun epub(files: Map<String, String>): File {
        val file = File.createTempFile("test", ".epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun parsesEpub3WithNav() {
        val file = epub(
            mapOf(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to """<?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>""",
                "OEBPS/content.opf" to """<?xml version="1.0"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Il mio libro</dc:title><dc:creator>Autore Prova</dc:creator>
                      </metadata>
                      <manifest>
                        <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
                        <item id="c1" href="text/cap%201.xhtml" media-type="application/xhtml+xml"/>
                        <item id="c2" href="text/cap2.xhtml" media-type="application/xhtml+xml"/>
                        <item id="cover" href="cover.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine><itemref idref="cover" linear="no"/><itemref idref="c1"/><itemref idref="c2"/></spine>
                    </package>""",
                "OEBPS/nav.xhtml" to """<html xmlns:epub="http://www.idpf.org/2007/ops"><body>
                    <nav epub:type="toc"><ol>
                      <li><a href="text/cap%201.xhtml">Primo capitolo</a></li>
                      <li><a href="text/cap2.xhtml#start">Secondo capitolo</a></li>
                    </ol></nav></body></html>""",
                "OEBPS/text/cap 1.xhtml" to """<html><head><title>x</title><style>p{}</style></head><body>
                    <h1>Uno</h1><p>Ciao&nbsp;mondo, questo è <i>un</i> test.</p><p>Secondo<br/>verso</p></body></html>""",
                "OEBPS/text/cap2.xhtml" to """<html><body><div><p>Fine.</p></div></body></html>""",
                "OEBPS/cover.xhtml" to """<html><body><p>Copertina</p></body></html>""",
            )
        )
        try {
            val book = EpubParser.parse(file)
            assertEquals("Il mio libro", book.title)
            assertEquals("Autore Prova", book.author)
            assertEquals(listOf("Primo capitolo", "Secondo capitolo"), book.chapters.map { it.title })
            assertEquals(listOf("Uno", "Ciao mondo, questo è un test.", "Secondo", "verso"), book.chapters[0].paragraphs)
            assertEquals(listOf("Fine."), book.chapters[1].paragraphs)
        } finally {
            file.delete()
        }
    }

    @Test
    fun resolvesRelativePaths() {
        assertEquals("OEBPS/img/a.png", EpubParser.resolve("OEBPS/text", "../img/a.png"))
        assertEquals("a b.xhtml", EpubParser.resolve("", "a%20b.xhtml"))
    }

    @Test
    fun parsesTxt() {
        val file = File.createTempFile("test", ".txt")
        file.writeText("Capitolo 1\nC'era una volta\nun re.\n\nE poi\nfinì.\n\nCapitolo 2\n\nAltro testo.\n", Charsets.ISO_8859_1)
        try {
            val book = TxtParser.parse(file, "Fiaba")
            assertEquals("Fiaba", book.title)
            assertEquals(listOf("Capitolo 1", "Capitolo 2"), book.chapters.map { it.title })
            assertEquals(listOf("Capitolo 1", "C'era una volta un re.", "E poi finì."), book.chapters[0].paragraphs)
        } finally {
            file.delete()
        }
    }
}
