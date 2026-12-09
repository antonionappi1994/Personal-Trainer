package app.lampo.parser

/**
 * Funzioni pure usate da [PdfParser] (testabili senza Android): rimozione di intestazioni
 * e piè di pagina ripetuti, e costruzione dei capitoli dai paragrafi delle pagine.
 */
object PdfCleanup {

    private const val EDGE_LINES = 2
    private const val MIN_PAGES_FOR_RUNNING = 4

    private val dashes = "[-–—_.·•\\s]*"
    private val numberOnly = Regex("^$dashes\\d{1,5}$dashes$")
    private val numberOfTotal = Regex("^$dashes\\d{1,5}\\s*(/|of|di|de|von|sur|из)\\s*\\d{1,5}$dashes$", RegexOption.IGNORE_CASE)
    private val pageWord = Regex(
        "^$dashes(page|pag\\.?|pagina|p\\.|pg\\.?|seite|s\\.|página|страница|стр\\.?)\\s*\\d{1,5}" +
            "(\\s*(/|of|di|de|von|sur|из)\\s*\\d{1,5})?$dashes$",
        RegexOption.IGNORE_CASE,
    )
    private val roman = Regex("^$dashes(?=[ivxlcdm]+$dashes$)m{0,3}(cm|cd|d?c{0,3})(xc|xl|l?x{0,3})(ix|iv|v?i{0,3})$dashes$", RegexOption.IGNORE_CASE)
    private val digits = Regex("\\d+")
    private val spaces = Regex("\\s+")
    private val sentenceEnd = Regex("[.!?…:]['\"”’»)\\]]*$")

    /**
     * Toglie da ogni pagina (lista di righe) i numeri di pagina e le righe ripetute in testa
     * o in coda ad almeno il 40% delle pagine (solo con almeno 4 pagine).
     */
    fun removeRunningHeadersAndFooters(pages: List<List<String>>): List<List<String>> {
        val mask = keepMask(pages)
        return pages.mapIndexed { i, lines -> lines.filterIndexed { j, _ -> mask[i][j] } }
    }

    /** Per ogni riga di ogni pagina, `true` se va tenuta. */
    internal fun keepMask(pages: List<List<String>>): List<BooleanArray> {
        val tops = pages.map { lines -> lines.indices.filter { lines[it].isNotBlank() }.take(EDGE_LINES).toSet() }
        val bottoms = pages.map { lines -> lines.indices.filter { lines[it].isNotBlank() }.takeLast(EDGE_LINES).toSet() }
        val edges = pages.indices.map { tops[it] + bottoms[it] }
        val running = HashSet<String>()
        if (pages.size >= MIN_PAGES_FOR_RUNNING) {
            val counts = HashMap<String, Int>()
            pages.forEachIndexed { i, lines ->
                edges[i].filter { !isImage(lines[it]) }.map { key(lines[it]) }.filter { it.isNotEmpty() }.toSet()
                    .forEach { counts[it] = (counts[it] ?: 0) + 1 }
            }
            counts.filterTo(HashMap()) { (_, n) -> n * 10 >= pages.size * 4 }.keys.let(running::addAll)
        }
        return pages.mapIndexed { i, lines ->
            val edge = edges[i]
            val bottom = bottoms[i]
            BooleanArray(lines.size) { j ->
                val line = lines[j]
                when {
                    line.isBlank() || isImage(line) -> true
                    isPageNumber(line, atEdge = j in edge, atBottom = j in bottom) -> false
                    j in edge && key(line) in running -> false
                    else -> true
                }
            }
        }
    }

    /** Segnaposto di un'immagine ([imageMarker]): mai tolto, mai unito al testo. */
    private fun isImage(p: String): Boolean = imageIndex(p.trim()) != null

    private fun key(line: String): String = line.trim().replace(digits, "#").replace(spaces, " ").lowercase()

    /**
     * Riga che contiene solo un numero di pagina ("12", "- 12 -", "Page 12", "12/300").
     * I numeri romani si riconoscono solo in testa/coda alla pagina (in maiuscolo solo in coda,
     * perché in testa sono spesso numeri di capitolo).
     */
    internal fun isPageNumber(line: String, atEdge: Boolean = true, atBottom: Boolean = true): Boolean {
        val t = line.trim()
        if (t.isEmpty()) return false
        if (numberOnly.matches(t) || numberOfTotal.matches(t) || pageWord.matches(t)) return true
        if (atEdge && roman.matches(t)) {
            val letters = t.filter { it.isLetter() }
            return letters.isNotEmpty() && (letters.all { it.isLowerCase() } || atBottom)
        }
        return false
    }

    /**
     * Costruisce i capitoli. Senza [starts] ogni pagina è un capitolo ([pageTitle]); con [starts]
     * (pagina 0-based → titolo, es. dal sommario del PDF) le pagine sono raggruppate, le pagine
     * prima del primo inizio formano un capitolo senza titolo, e un paragrafo interrotto a fine
     * pagina (senza punteggiatura finale) viene unito al primo della pagina seguente.
     * I segnaposto delle immagini restano paragrafi a sé e non sono mai uniti al testo.
     */
    fun buildChapters(pages: List<List<String>>, starts: List<Pair<Int, String>>): List<ParsedChapter> {
        if (starts.isEmpty()) {
            return pages.mapIndexedNotNull { i, ps -> if (ps.isEmpty()) null else ParsedChapter(pageTitle(i + 1), ps) }
        }
        // Un inizio per pagina (il primo nell'ordine del sommario), in ordine di pagina.
        val byPage = LinkedHashMap<Int, String>()
        starts.filter { it.first in pages.indices }.sortedBy { it.first }.forEach { (page, title) -> byPage.putIfAbsent(page, title) }
        if (byPage.isEmpty()) return buildChapters(pages, emptyList())

        val chapters = ArrayList<ParsedChapter>()
        var title = ""
        var current = ArrayList<String>()
        var lastPageEndedOpen = false
        for ((i, pageParagraphs) in pages.withIndex()) {
            var ps = pageParagraphs
            val startTitle = byPage[i]
            if (startTitle != null) {
                // Se il titolo compare a metà pagina, ciò che lo precede chiude il capitolo prima.
                val at = findHeading(ps, startTitle)
                if (at > 0) {
                    appendPage(current, ps.subList(0, at), lastPageEndedOpen)
                    ps = ps.subList(at, ps.size)
                }
                if (current.isNotEmpty()) chapters += ParsedChapter(title, current)
                current = ArrayList()
                title = startTitle
                lastPageEndedOpen = false
            }
            if (ps.isEmpty()) continue
            appendPage(current, ps, lastPageEndedOpen)
            lastPageEndedOpen = current.lastOrNull { !isImage(it) }?.let { !sentenceEnd.containsMatchIn(it) } ?: false
        }
        if (current.isNotEmpty()) chapters += ParsedChapter(title, current)
        return chapters
    }

    /**
     * Aggiunge i paragrafi di una pagina. Con [joinFirst] il primo continua l'ultimo paragrafo
     * di testo, anche se dopo questo ci sono immagini (che restano dopo il paragrafo unito).
     */
    private fun appendPage(current: MutableList<String>, ps: List<String>, joinFirst: Boolean) {
        if (ps.isEmpty()) return
        val at = if (joinFirst && !isImage(ps[0])) current.indexOfLast { !isImage(it) } else -1
        if (at >= 0) {
            current[at] = joinParagraphs(current[at], ps[0])
            current.addAll(ps.subList(1, ps.size))
        } else {
            current.addAll(ps)
        }
    }

    /** Unisce due pezzi di paragrafo, togliendo il trattino di una parola spezzata. */
    internal fun joinParagraphs(a: String, b: String): String {
        if (a.length >= 2 && (a.last() == '-' || a.last() == '­') && a[a.length - 2].isLetter() &&
            b.firstOrNull()?.isLowerCase() == true
        ) {
            return a.dropLast(1) + b
        }
        return "$a $b"
    }

    private fun simplify(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

    /** Indice del paragrafo che corrisponde al titolo [title], o -1. */
    private fun findHeading(ps: List<String>, title: String): Int {
        val t = simplify(title)
        if (t.length < 3) return -1
        return ps.indexOfFirst { p ->
            if (isImage(p)) return@indexOfFirst false
            val s = simplify(p)
            s.isNotEmpty() && (s == t || (s.length >= 4 && t.startsWith(s)) || (s.startsWith(t) && p.length <= title.length + 40))
        }
    }
}

/** Righe di una pagina estratte da PDFTextStripper; [breaks] = la riga inizia un paragrafo. */
internal class PdfPageLines(val lines: List<String>, val breaks: List<Boolean>) {

    /**
     * Paragrafi della pagina tenendo solo le righe con [keep] = true. Le righe dello stesso
     * paragrafo sono unite, togliendo il trattino delle parole spezzate a fine riga.
     */
    fun paragraphs(keep: BooleanArray = BooleanArray(lines.size) { true }): List<String> {
        val sb = StringBuilder()
        var pendingBreak = false
        var first = true
        for (i in lines.indices) {
            if (!keep[i]) {
                pendingBreak = pendingBreak || breaks[i]
                continue
            }
            if (!first) sb.append(if (breaks[i] || pendingBreak) PARAGRAPH else '\n')
            sb.append(lines[i])
            first = false
            pendingBreak = false
        }
        return sb.toString()
            .replace(hyphenatedBreak, "$1$2")
            .split(PARAGRAPH)
            .map { TextClean.normalize(it) }
            .filter { it.isNotEmpty() }
    }

    companion object {
        const val PARAGRAPH = ' '
        private val hyphenatedBreak = Regex("(\\p{L})[-\\u00AD]\\n(\\p{Ll})")

        /** Divide il testo di una pagina in righe; i paragrafi sono separati da [PARAGRAPH]. */
        fun from(raw: String): PdfPageLines {
            val lines = ArrayList<String>()
            val breaks = ArrayList<Boolean>()
            var pendingBreak = true
            for (rawLine in raw.split('\n')) {
                rawLine.split(PARAGRAPH).forEachIndexed { i, seg ->
                    if (i > 0) pendingBreak = true
                    if (seg.isNotBlank()) {
                        lines += seg
                        breaks += pendingBreak
                        pendingBreak = false
                    }
                }
            }
            return PdfPageLines(lines, breaks)
        }
    }
}
