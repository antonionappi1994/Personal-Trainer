package app.lampo.reader

import app.lampo.parser.imageIndex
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

    /** Numero dell'immagine se la "parola" [index] è un'immagine del libro. */
    fun imageAt(index: Int): Int? = words.getOrNull(index)?.let(::imageIndex)

    /** Inizio e fine (esclusa) del capitolo [chapter]. */
    fun chapterRange(chapter: Int): IntRange {
        val start = chapters.getOrNull(chapter)?.startIndex ?: 0
        val end = chapters.getOrNull(chapter + 1)?.startIndex ?: size
        return start until end
    }

    /** I capitoli sono solo le pagine di un PDF senza sommario. */
    val chaptersArePages: Boolean by lazy {
        chapters.isNotEmpty() && chapters.all { it.title.startsWith(app.lampo.parser.PAGE_TITLE_PREFIX) }
    }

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

    /** Fine (esclusa) del gruppo di [size] parole che inizia da [start]; non scavalca la fine frase. */
    fun chunkEnd(start: Int, size: Int): Int {
        var end = start + 1
        while (end < this.size && end - start < size && !isSentenceBoundary(end - 1)) end++
        return end
    }

    /** Indici di inizio di ogni paragrafo (per la lettura normale). */
    val paragraphStarts: IntArray by lazy {
        val starts = ArrayList<Int>()
        if (size > 0) starts += 0
        var i = paragraphEnds.nextSetBit(0)
        while (i >= 0 && i < size - 1) {
            starts += i + 1
            i = paragraphEnds.nextSetBit(i + 1)
        }
        starts.toIntArray()
    }

    fun paragraphAt(index: Int): Int {
        val starts = paragraphStarts
        var lo = 0
        var hi = starts.size - 1
        var result = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (starts[mid] <= index) {
                result = mid
                lo = mid + 1
            } else hi = mid - 1
        }
        return result
    }

    fun paragraphEnd(paragraph: Int): Int =
        if (paragraph + 1 < paragraphStarts.size) paragraphStarts[paragraph + 1] else size

    /** Breve estratto di testo a partire da [index]. */
    fun snippet(index: Int, words: Int = 12): String {
        val start = index.coerceIn(0, (size - 1).coerceAtLeast(0))
        val end = minOf(size, start + words)
        return (start until end).filter { imageAt(it) == null }.joinToString(" ") { this.words[it] } + if (end < size) "…" else ""
    }

    fun nextSentence(index: Int): Int {
        var i = index.coerceIn(0, size - 1)
        while (i < size - 1 && !isSentenceBoundary(i)) i++
        return (i + 1).coerceAtMost(size - 1)
    }

    /**
     * Fino a |count| parole prima (count < 0) o dopo (count > 0) di [index], unite da spazi,
     * fermandosi ai confini di paragrafo e alle immagini.
     */
    fun neighbors(index: Int, count: Int): String {
        if (count == 0 || index !in 0 until size) return ""
        val out = ArrayList<String>(kotlin.math.abs(count))
        if (count > 0) {
            var i = index
            while (out.size < count && !isParagraphEnd(i) && i + 1 < size && imageAt(i + 1) == null) {
                i++
                out += words[i]
            }
        } else {
            var i = index
            while (out.size < -count && i - 1 >= 0 && !isParagraphEnd(i - 1) && imageAt(i - 1) == null) {
                i--
                out.add(0, words[i])
            }
        }
        return out.joinToString(" ")
    }
}
