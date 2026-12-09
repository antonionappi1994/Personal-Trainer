package app.lampo.reader

import java.text.Normalizer

/** Ricerca nel testo, senza distinzione tra maiuscole, accenti e punteggiatura. */
object TextSearch {
    private val marks = Regex("\\p{Mn}+")
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")

    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(marks, "").replace(nonWord, "")

    /** Indici delle parole in cui inizia ogni occorrenza di [query] (al massimo [limit]). */
    fun find(text: BookText, query: String, limit: Int = 200): List<Int> {
        val terms = query.split(Regex("\\s+")).map(::normalize).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        val normalized = Array(text.size) { if (text.imageAt(it) != null) "" else normalize(text.words[it]) }
        val results = ArrayList<Int>()
        var i = 0
        while (i < normalized.size && results.size < limit) {
            var ok = true
            for (t in terms.indices) {
                val w = normalized.getOrNull(i + t)
                val term = terms[t]
                val match = when {
                    w == null -> false
                    terms.size == 1 -> w.contains(term)
                    t == terms.lastIndex -> w.startsWith(term)
                    t == 0 -> w.endsWith(term)
                    else -> w == term
                }
                if (!match) {
                    ok = false
                    break
                }
            }
            if (ok) results += i
            i++
        }
        return results
    }
}
