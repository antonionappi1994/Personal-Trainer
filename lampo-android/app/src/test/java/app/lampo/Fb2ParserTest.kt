package app.lampo

import app.lampo.parser.Fb2Parser
import app.lampo.parser.ParsedBook
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Fb2ParserTest {
    private val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16, 'J'.code.toByte())

    private val fb2 = """<?xml version="1.0" encoding="windows-1251"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
  <description>
    <title-info>
      <genre>prose</genre>
      <author><first-name>Лев</first-name><middle-name>Николаевич</middle-name><last-name>Толстой</last-name></author>
      <author><first-name>Altro</first-name></author>
      <book-title>Война и мир</book-title>
      <coverpage><image l:href="#cover.jpg"/></coverpage>
    </title-info>
  </description>
  <body>
    <title><p>Лев Толстой</p><p>Война и мир</p></title>
    <epigraph><p>Эпиграф книги.</p><text-author>Кто-то</text-author></epigraph>
    <section>
      <title><p>Том первый</p></title>
      <section>
        <title><p>Глава I</p></title>
        <p>— Eh bien, mon prince<a l:href="#n1" type="note">[1]</a>.</p>
        <empty-line/>
        <poem><title><p>Стих</p></title><stanza><v>Первая строка</v><v>Вторая строка</v></stanza><text-author>Поэт</text-author></poem>
        <cite><p>Цитата.</p><text-author>Автор цитаты</text-author></cite>
        <subtitle>* * *</subtitle>
        <section><p>Безымянная подсекция.</p></section>
      </section>
      <section>
        <title><p>Глава II</p></title>
        <p>Второй текст.</p>
      </section>
    </section>
    <section>
      <p>Раздел без названия.</p>
    </section>
  </body>
  <body name="notes">
    <section id="n1"><title><p>1</p></title><p>Примечание.</p></section>
  </body>
  <binary id="cover.jpg" content-type="image/jpeg">${Base64.getMimeEncoder().encodeToString(cover)}</binary>
</FictionBook>
"""

    private fun check(book: ParsedBook) {
        assertEquals("Война и мир", book.title)
        assertEquals("Лев Николаевич Толстой", book.author)
        assertArrayEquals(cover, book.coverImage)
        assertEquals(listOf("", "Глава I", "Глава II", ""), book.chapters.map { it.title })
        assertEquals(listOf("Эпиграф книги.", "Кто-то"), book.chapters[0].paragraphs)
        assertEquals(
            listOf(
                "Том первый", "Глава I", "— Eh bien, mon prince.", "Стих", "Первая строка", "Вторая строка", "Поэт",
                "Цитата.", "Автор цитаты", "* * *", "Безымянная подсекция.",
            ),
            book.chapters[1].paragraphs,
        )
        assertEquals(listOf("Глава II", "Второй текст."), book.chapters[2].paragraphs)
        assertEquals(listOf("Раздел без названия."), book.chapters[3].paragraphs)
    }

    @Test
    fun parsesWindows1251Fb2() {
        val file = File.createTempFile("test", ".fb2")
        try {
            file.writeBytes(fb2.toByteArray(Charset.forName("windows-1251")))
            check(Fb2Parser.parse(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun parsesZippedFb2() {
        val file = File.createTempFile("test", ".fb2.zip")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("Tolstoj - Vojna i mir.fb2"))
                zip.write(fb2.toByteArray(Charset.forName("windows-1251")))
                zip.closeEntry()
            }
            check(Fb2Parser.parse(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun utf8WithoutDeclarationAndNoSections() {
        val xml = "<FictionBook><description><title-info><author><nickname>Anon</nickname></author></title-info></description>" +
            "<body><p>Solo testo, città.</p></body></FictionBook>"
        val book = Fb2Parser.parse(xml.toByteArray(Charsets.UTF_8))
        assertEquals(null, book.title)
        assertEquals("Anon", book.author)
        assertEquals(listOf("Solo testo, città."), book.chapters.single().paragraphs)
    }
}
