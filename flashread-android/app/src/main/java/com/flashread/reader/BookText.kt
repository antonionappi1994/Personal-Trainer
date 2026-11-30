package com.flashread.reader

import java.util.BitSet

data class Chapter(val title: String, val startIndex: Int)

/** Testo di un libro già suddiviso in parole, pronto per la lettura RSVP. */
class BookText(
    val words: Array<String>,
    private val paragraphEnds: BitSet,
    val chapters: List<Chapter>,
) {
    val size: Int get() = words.size

    fun isParagraphEnd(index: Int): Boolean = paragraphEnds[index]

    fun isSentenceBoundary(index: Int): Boolean =
        paragraphEnds[index] || Rsvp.isSentenceEnd(words[index])

    /** Indice del capitolo che contiene la parola [index]. */
    fun chapterAt(index: Int): Int {
        var lo = 0
        var hi = chapters.size - 1
        var result = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (chapters[mid].startIndex <= index) {
                result = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return result
    }

    fun sentenceStart(index: Int): Int {
        var i = index.coerceIn(0, size - 1)
        while (i > 0 && !isSentenceBoundary(i - 1)) i--
        return i
    }

    /** Inizio della frase corrente, o di quella precedente se siamo già all'inizio. */
    fun previousSentence(index: Int): Int {
        val start = sentenceStart(index)
        return if (index - start < 2 && start > 0) sentenceStart(start - 1) else start
    }

    fun nextSentence(index: Int): Int {
        var i = index.coerceIn(0, size - 1)
        while (i < size - 1 && !isSentenceBoundary(i)) i++
        return (i + 1).coerceAtMost(size - 1)
    }
}
