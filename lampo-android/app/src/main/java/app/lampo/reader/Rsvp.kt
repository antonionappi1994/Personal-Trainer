package app.lampo.reader

import app.lampo.parser.imageIndex
import kotlin.math.min

/**
 * Regole di temporizzazione e allineamento per la lettura RSVP
 * (Rapid Serial Visual Presentation): una parola alla volta.
 */
object Rsvp {
    /** Caratteri di chiusura ignorati quando si cerca la punteggiatura finale. */
    private const val CLOSERS = "\"'»”’)]}*_"
    private const val SENTENCE_END = ".!?…"
    private const val CLAUSE_END = ",;:—–"

    /**
     * Indice della lettera su cui fissare lo sguardo (Optimal Recognition Point):
     * leggermente a sinistra del centro, ignorando la punteggiatura iniziale e finale.
     */
    fun orpIndex(word: String): Int {
        if (word.isEmpty()) return 0
        var start = 0
        while (start < word.length && !word[start].isLetterOrDigit()) start++
        if (start == word.length) return (word.length - 1) / 2
        var end = word.length - 1
        while (end > start && !word[end].isLetterOrDigit()) end--
        val offset = when (end - start + 1) {
            1 -> 0
            in 2..5 -> 1
            in 6..9 -> 2
            in 10..13 -> 3
            else -> 4
        }
        return start + offset
    }

    private fun trailingPunctuation(word: String): Char? {
        var i = word.length - 1
        while (i >= 0 && word[i] in CLOSERS) i--
        return if (i >= 0) word[i] else null
    }

    fun isSentenceEnd(word: String): Boolean = trailingPunctuation(word)?.let { it in SENTENCE_END } == true

    /**
     * Peso della lunghezza: una parola di 5 lettere vale 1, le più corte scorrono
     * più in fretta e le più lunghe restano di più (fra 0,8 e 1,6).
     */
    fun lengthFactor(letters: Int): Double = (0.7 + 0.06 * letters).coerceIn(0.8, 1.6)

    /** Moltiplicatore della durata base di una parola. */
    fun delayFactor(word: String, paragraphEnd: Boolean, punctuationPause: Boolean, lengthWeighting: Boolean = true): Double {
        var factor = 1.0
        if (punctuationPause) {
            val p = trailingPunctuation(word)
            factor = when {
                paragraphEnd -> 2.4
                p != null && p in SENTENCE_END -> 2.0
                p != null && p in CLAUSE_END -> 1.4
                else -> 1.0
            }
        }
        val letters = word.count { it.isLetterOrDigit() }
        factor *= if (lengthWeighting) lengthFactor(letters) else if (letters > 7) 1.0 + min(letters - 7, 8) * 0.04 else 1.0
        return factor
    }

    /** Durata in millisecondi della parola, con eventuale rallentamento iniziale. */
    fun durationMs(
        word: String,
        paragraphEnd: Boolean,
        wpm: Int,
        punctuationPause: Boolean,
        rampStep: Int? = null,
        lengthWeighting: Boolean = true,
    ): Long {
        // Le immagini restano sullo schermo per un tempo fisso, indipendente dalla velocità.
        if (imageIndex(word) != null) return IMAGE_MS
        val base = 60_000.0 / wpm.coerceAtLeast(1)
        var factor = delayFactor(word, paragraphEnd, punctuationPause, lengthWeighting)
        if (rampStep != null && rampStep < RAMP_WORDS) {
            // Le prime parole dopo l'avvio partono a metà velocità e accelerano.
            factor *= 1.0 + (RAMP_WORDS - rampStep).toDouble() / RAMP_WORDS
        }
        return (base * factor).toLong()
    }

    const val RAMP_WORDS = 10
    const val IMAGE_MS = 3_000L
}
