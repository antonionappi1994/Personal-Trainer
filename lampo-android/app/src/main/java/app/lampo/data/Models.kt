package app.lampo.data

enum class BookFormat(val label: String) {
    EPUB("EPUB"), PDF("PDF"), TXT("TXT"), MOBI("MOBI"), FB2("FB2"), DOCX("DOCX"), WEB("WEB");
}

data class Book(
    val id: String,
    val title: String,
    val author: String?,
    val format: BookFormat,
    val wordCount: Int,
    val position: Int,
    val addedAt: Long,
    val lastOpenedAt: Long,
    val sourceUrl: String? = null,
    val finishedAt: Long? = null,
) {
    val progress: Float
        get() = if (wordCount <= 1) 0f else (position.toFloat() / (wordCount - 1)).coerceIn(0f, 1f)
}

data class Bookmark(
    val bookId: String,
    val index: Int,
    val createdAt: Long,
    val snippet: String,
)

/** Temi dell'intera app: AUTO segue il sistema (Carta di giorno, Notte di sera). */
enum class ReaderTheme(val pro: Boolean) { AUTO(false), PAPER(false), SEPIA(true), NIGHT(false), ABYSS(true) }

/** Caratteri per la parola in lettura. I caratteri per l'accessibilità sono sempre gratuiti. */
enum class ReaderFont(val pro: Boolean) { LITERATA(false), HYPERLEGIBLE(false), DYSLEXIC(false), GROTESK(true), MONO(true) }

enum class VolumeKeyAction { OFF, SPEED, NAVIGATE }

/**
 * Modalità di lettura, in due famiglie:
 * - una parola alla volta nello stesso punto ([WORD], [CHUNK], [CONTEXT]);
 * - testo completo che scorre ([PAGE], [GUIDED]).
 */
enum class ReadingMode(val pro: Boolean, val flash: Boolean) {
    /** Una parola alla volta, con la lettera di fissazione. */
    WORD(false, true),
    /** Gruppi di 2 o 3 parole centrati. */
    CHUNK(true, true),
    /** La parola centrale con le vicine visibili accanto, più tenui. */
    CONTEXT(false, true),
    /** Testo tradizionale, con scorrimento automatico regolabile. */
    PAGE(false, false),
    /** Testo che scorre da solo evidenziando una parola alla volta. */
    GUIDED(true, false),
}

data class ReaderSettings(
    val wpm: Int = 300,
    val fontSizeSp: Int = 44,
    val punctuationPause: Boolean = true,
    val highlightOrp: Boolean = true,
    val rampUp: Boolean = true,
    /** Tempo di ogni parola ponderato anche sulla sua lunghezza. */
    val lengthWeighting: Boolean = true,
    /** La barra di avanzamento scorre nel capitolo corrente invece che nell'intero libro. */
    val chapterScope: Boolean = false,
    val theme: ReaderTheme = ReaderTheme.AUTO,
    val font: ReaderFont = ReaderFont.LITERATA,
    val readingMode: ReadingMode = ReadingMode.WORD,
    /** Parole per gruppo nella modalità [ReadingMode.CHUNK] (2 o 3). */
    val chunkSize: Int = 2,
    /** Parole vicine mostrate per lato nella modalità [ReadingMode.CONTEXT] (1 o 2). */
    val contextWords: Int = 2,
    /** Velocità dello scorrimento automatico della pagina, in parole al minuto. */
    val scrollWpm: Int = 220,
    val volumeKeys: VolumeKeyAction = VolumeKeyAction.OFF,
    val trainingMode: Boolean = false,
    val trainingTargetWpm: Int = 600,
    val dailyGoalMinutes: Int = 15,
    val onboardingDone: Boolean = false,
    val librarySort: LibrarySort = LibrarySort.RECENT,
) {
    /** Parole mostrate insieme a ogni lampo. */
    val frameWords: Int get() = if (readingMode == ReadingMode.CHUNK) chunkSize.coerceIn(2, MAX_CHUNK) else 1

    companion object {
        const val MIN_WPM = 100
        const val MIN_SCROLL_WPM = 60
        const val SCROLL_STEP = 20
        const val FREE_MAX_WPM = 500
        const val MAX_WPM = 1200
        const val WPM_STEP = 25
        const val MAX_CHUNK = 3
        const val TRAINING_STEP_WPM = 25
        const val TRAINING_STEP_MS = 60_000L
    }
}

enum class LibrarySort { RECENT, TITLE, AUTHOR, PROGRESS }

/** Limiti della versione gratuita. */
object FreeTier {
    const val MAX_BOOKS = 3
    const val STATS_DAYS = 7
}
