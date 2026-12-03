package app.lampo

import app.lampo.parser.DocxParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocxParserTest {
    companion object {
        fun zip(files: Map<String, String>, suffix: String): File {
            val file = File.createTempFile("test", suffix)
            ZipOutputStream(file.outputStream()).use { zip ->
                for ((name, content) in files) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray())
                    zip.closeEntry()
                }
            }
            file.deleteOnExit()
            return file
        }

        private const val W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
            "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""

        private fun p(style: String?, vararg runs: String): String {
            val pPr = style?.let { "<w:pPr><w:pStyle w:val=\"$it\"/><w:tabs><w:tab w:val=\"left\" w:pos=\"720\"/></w:tabs></w:pPr>" }.orEmpty()
            return "<w:p>$pPr${runs.joinToString("") { "<w:r><w:rPr><w:b/></w:rPr>$it</w:r>" }}</w:p>"
        }

        fun docx(body: String, core: String? = null, styles: String? = null): File {
            val files = linkedMapOf(
                "[Content_Types].xml" to "<Types/>",
                "word/document.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document $W><w:body>$body<w:sectPr/></w:body></w:document>",
            )
            core?.let { files["docProps/core.xml"] = it }
            styles?.let { files["word/styles.xml"] = it }
            return zip(files, ".docx")
        }

        val sampleDocx: () -> File = {
            docx(
                p("Title", "<w:t>Relazione annuale</w:t>") +
                    p("Heading1", "<w:t>Introduzione</w:t>") +
                    p(null, "<w:t xml:space=\"preserve\">Primo </w:t>", "<w:t>paragrafo</w:t><w:tab/><w:t>con tab.</w:t>") +
                    p(null, "<w:t>Riga uno</w:t><w:br/><w:t>riga due</w:t>") +
                    p(null, "<w:t>Testo </w:t>", "<w:del><w:r><w:delText>cancellato</w:delText></w:r></w:del>", "<w:instrText>PAGE</w:instrText><w:t>valido</w:t>") +
                    p("Titolo2", "<w:t>Metodo</w:t>") +
                    p("Heading3", "<w:t>Dettaglio</w:t>") +
                    p(null, "<w:t>Testo del metodo.</w:t>") +
                    "<w:tbl><w:tr><w:tc>${p(null, "<w:t>Cella</w:t>")}</w:tc></w:tr></w:tbl>" +
                    p("berschrift1", "<w:t>Fazit</w:t>") +
                    p(null, "<w:t>Ende.</w:t>"),
                core = """<?xml version="1.0"?><cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
                    xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Report 2025</dc:title><dc:creator>Giulia Bianchi</dc:creator></cp:coreProperties>""",
            )
        }
    }

    @Test
    fun parsesHeadingsAsChapters() {
        val book = DocxParser.parse(sampleDocx())
        assertEquals("Report 2025", book.title)
        assertEquals("Giulia Bianchi", book.author)
        assertEquals(listOf("Introduzione", "Metodo", "Fazit"), book.chapters.map { it.title })
        assertEquals(
            listOf("Relazione annuale", "Introduzione", "Primo paragrafo con tab.", "Riga uno", "riga due", "Testo valido"),
            book.chapters[0].paragraphs,
        )
        assertEquals(listOf("Metodo", "Dettaglio", "Testo del metodo.", "Cella"), book.chapters[1].paragraphs)
        assertEquals(listOf("Fazit", "Ende."), book.chapters[2].paragraphs)
    }

    @Test
    fun usesStyleNamesFromStylesXmlAndTextBeforeFirstHeading() {
        val styles = """<w:styles $W>
            <w:style w:type="paragraph" w:styleId="Kop1"><w:name w:val="heading 1"/></w:style>
            <w:style w:type="paragraph" w:styleId="MioCapitolo"><w:name w:val="Capitolo"/><w:basedOn w:val="Kop1"/></w:style>
            </w:styles>"""
        val file = docx(
            p(null, "<w:t>Premessa.</w:t>") + p("MioCapitolo", "<w:t>Uno</w:t>") + p(null, "<w:t>Testo.</w:t>") +
                "<w:p><w:r><mc:AlternateContent><mc:Choice><w:t>Scelta</w:t></mc:Choice><mc:Fallback><w:t>Doppione</w:t></mc:Fallback></mc:AlternateContent></w:r></w:p>",
            styles = styles,
        )
        val book = DocxParser.parse(file)
        assertNull(book.title)
        assertEquals(listOf("", "Uno"), book.chapters.map { it.title })
        assertEquals(listOf("Premessa."), book.chapters[0].paragraphs)
        assertEquals(listOf("Uno", "Testo.", "Scelta"), book.chapters[1].paragraphs)
    }

    @Test
    fun headingLevels() {
        assertEquals(0, DocxParser.headingLevel("Title"))
        assertEquals(0, DocxParser.headingLevel("Titolo"))
        assertEquals(1, DocxParser.headingLevel("Heading1"))
        assertEquals(2, DocxParser.headingLevel("heading 2"))
        assertEquals(1, DocxParser.headingLevel("Titolo1"))
        assertEquals(1, DocxParser.headingLevel("berschrift1"))
        assertEquals(null, DocxParser.headingLevel("Normal"))
    }
}
