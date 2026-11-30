package com.flashread

import com.flashread.parser.ParsedBook
import com.flashread.parser.ParsedChapter
import com.flashread.reader.Tokenizer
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
        assertEquals(listOf("Inizio" to 0, "Capitolo" to 2), text.chapters.map { it.title to it.startIndex })
    }
}
