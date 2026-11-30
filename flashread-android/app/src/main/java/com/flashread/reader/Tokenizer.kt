package com.flashread.reader

import com.flashread.parser.ParsedBook
import java.io.File
import java.util.BitSet

/**
 * Formato della cache su disco: una riga per paragrafo; le righe che iniziano
 * con [CHAPTER_MARK] contengono il titolo di un nuovo capitolo.
 */
object Tokenizer {
    const val CHAPTER_MARK = '\u0001'
    private const val MAX_WORD = 20
    private const val CHUNK = 14

    private val whitespace = Regex("\\s+")
    private val dashJoin = Regex("(?<=[—–])(?=[\\p{L}\\p{N}])")
    private val hyphenJoin = Regex("(?<=-)(?=\\p{L})")
    private val lineBreaks = Regex("[\\r\\n\\u0001]+")

    fun writeCache(book: ParsedBook, file: File) {
        file.bufferedWriter().use { w ->
            for (chapter in book.chapters) {
                w.write(CHAPTER_MARK.toString())
                w.write(chapter.title.replace(lineBreaks, " ").trim())
                w.newLine()
                for (p in chapter.paragraphs) {
                    val clean = p.replace(lineBreaks, " ").trim()
                    if (clean.isNotEmpty()) {
                        w.write(clean)
                        w.newLine()
                    }
                }
            }
        }
    }

    fun readCache(file: File): BookText = file.bufferedReader().useLines { tokenize(it) }

    fun tokenize(lines: Sequence<String>): BookText {
        val words = ArrayList<String>()
        val paragraphEnds = BitSet()
        val chapters = ArrayList<Chapter>()

        for (line in lines) {
            if (line.startsWith(CHAPTER_MARK)) {
                val title = line.substring(1).trim()
                val chapter = Chapter(title, words.size)
                // Un capitolo senza parole viene sostituito dal successivo.
                if (chapters.isNotEmpty() && chapters.last().startIndex == words.size) {
                    chapters[chapters.lastIndex] = chapter
                } else {
                    chapters += chapter
                }
                continue
            }
            val before = words.size
            for (raw in line.split(whitespace)) {
                if (raw.isNotEmpty()) splitToken(raw, words)
            }
            if (words.size > before) paragraphEnds.set(words.size - 1)
        }

        if (chapters.isNotEmpty() && chapters.last().startIndex >= words.size) {
            chapters.removeAt(chapters.lastIndex)
        }
        if (words.isNotEmpty() && (chapters.isEmpty() || chapters.first().startIndex > 0)) {
            chapters.add(0, Chapter("Inizio", 0))
        }
        return BookText(words.toTypedArray(), paragraphEnds, chapters)
    }

    /** Divide parole unite da trattini lunghi e spezza le parole troppo lunghe. */
    internal fun splitToken(raw: String, out: MutableList<String>) {
        for (part in raw.split(dashJoin)) {
            if (part.isEmpty()) continue
            if (part.length <= MAX_WORD) {
                out += part
                continue
            }
            for (piece in part.split(hyphenJoin)) {
                if (piece.length <= MAX_WORD) {
                    out += piece
                } else {
                    var i = 0
                    while (i < piece.length) {
                        val end = minOf(i + CHUNK, piece.length)
                        // Evita un ultimo pezzo di 1-3 caratteri.
                        val realEnd = if (piece.length - end in 1..3) piece.length else end
                        out += if (realEnd < piece.length) piece.substring(i, realEnd) + "-" else piece.substring(i, realEnd)
                        i = realEnd
                    }
                }
            }
        }
    }
}
