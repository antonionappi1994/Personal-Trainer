package app.lampo

import app.lampo.parser.ParsedBook
import app.lampo.parser.ParsedChapter
import app.lampo.reader.Tokenizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TokenizerTest {
    @Test
    fun chaptersAndParagraphs() {
        val book = ParsedBook(
            "Titolo", null,
            listOf(
                ParsedChapter("Uno", listOf("Era una notte buia.", "E tempestosa.")),
                ParsedChapter("Vuoto", emptyList()),
                ParsedChapter("Due", listOf("Fine della   storia")),
            ),
        )
        val file = File.createTempFile("cache", ".txt")
        try {
            Tokenizer.writeCache(book, file)
            val text = Tokenizer.readCache(file)
            assertEquals(listOf("Era", "una", "notte", "buia.", "E", "tempestosa.", "Fine", "della", "storia"), text.words.toList())
            assertEquals(listOf("Uno" to 0, "Due" to 6), text.chapters.map { it.title to it.startIndex })
            assertTrue(text.isParagraphEnd(3))
            assertTrue(text.isParagraphEnd(5))
            assertFalse(text.isParagraphEnd(4))
            assertEquals(1, text.chapterAt(7))
            assertEquals(0, text.chapterAt(5))
            // Navigazione per frasi
            assertEquals(4, text.nextSentence(1))
            assertEquals(4, text.sentenceStart(5))
            assertEquals(0, text.previousSentence(4))
            // A inizio frase si torna alla frase precedente
            assertEquals(0, text.previousSentence(5))
            assertEquals(0, text.previousSentence(2))
        } finally {
            file.delete()
        }
    }

    @Test
    fun splitsLongWordsAndDashes() {
        val out = mutableListOf<String>()
        Tokenizer.splitToken("parola—altra", out)
        assertEquals(listOf("parola—", "altra"), out)

        out.clear()
        Tokenizer.splitToken("supercalifragilistichespiralidoso", out)
        assertEquals("supercalifragilistichespiralidoso", out.joinToString("") { it.removeSuffix("-") })
        assertTrue(out.size > 1 && out.all { it.length <= 20 })

        out.clear()
        Tokenizer.splitToken("anglo-sassone-normanno-francese", out)
        assertEquals(listOf("anglo-", "sassone-", "normanno-", "francese"), out)
    }

    @Test
    fun addsInitialChapterWhenMissing() {
        val text = Tokenizer.tokenize(sequenceOf("prima riga", "${Tokenizer.CHAPTER_MARK}Capitolo", "seconda"))
        assertEquals(listOf("" to 0, "Capitolo" to 2), text.chapters.map { it.title to it.startIndex })
    }

    @Test
    fun imagesAndChapterRanges() {
        val book = ParsedBook(
            null, null,
            listOf(
                ParsedChapter("Uno", listOf("Prima parte.", app.lampo.parser.imageMarker(0), "Dopo l'immagine.")),
                ParsedChapter("Due", listOf("Seconda parte del libro.")),
            ),
        )
        val file = File.createTempFile("cache", ".txt")
        try {
            Tokenizer.writeCache(book, file)
            val text = Tokenizer.readCache(file)
            assertEquals(0, text.imageAt(2))
            assertEquals(null, text.imageAt(1))
            assertTrue(text.isParagraphEnd(2))
            assertEquals(0..4, text.chapterRange(0))
            assertEquals(5..8, text.chapterRange(1))
            assertFalse(text.chaptersArePages)
        } finally {
            file.delete()
        }
    }

    @Test
    fun neighborsStayInParagraph() {
        val book = ParsedBook(null, null, listOf(ParsedChapter("Uno", listOf("a b c d e", "f g", app.lampo.parser.imageMarker(0), "h i"))))
        val file = File.createTempFile("cache", ".txt")
        try {
            Tokenizer.writeCache(book, file)
            val t = Tokenizer.readCache(file)
            assertEquals("a b", t.neighbors(2, -2))
            assertEquals("d e", t.neighbors(2, 2))
            assertEquals("b", t.neighbors(2, -1))
            assertEquals("", t.neighbors(0, -2))
            // Non attraversa la fine del paragrafo né l'immagine.
            assertEquals("", t.neighbors(4, 2))
            assertEquals("", t.neighbors(5, -1))
            assertEquals("", t.neighbors(6, 1))
            assertEquals("", t.neighbors(8, -1))
        } finally {
            file.delete()
        }
    }
}
