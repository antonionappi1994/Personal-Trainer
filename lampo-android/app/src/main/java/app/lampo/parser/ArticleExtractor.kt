package app.lampo.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Estrae il testo principale di una pagina web (in stile "readability"): toglie menu,
 * barre laterali, commenti e pubblicità e tiene il contenitore con più testo in paragrafi.
 */
object ArticleExtractor {

    private const val MIN_WORDS = 30

    private val junkTags = "script, style, noscript, iframe, nav, header, footer, aside, form, figcaption, " +
        "svg, canvas, button, input, select, textarea, template, object, embed, dialog, [hidden], [aria-hidden=true]"

    /** Nomi di classe/id di parti della pagina che non sono certo l'articolo. */
    private val negative = Regex(
        "comment|disqus|share|sharing|social|related|promo|newsletter|cookie|consent|sponsor|advert|" +
            "subscribe|outbrain|taboola",
        RegexOption.IGNORE_CASE,
    )

    /** Nomi che di solito indicano parti accessorie, ma a volte un contenitore di layout ("with-sidebar"). */
    private val weakNegative = Regex("sidebar|menu|breadcrumb|banner|popup|modal", RegexOption.IGNORE_CASE)

    /** "ad" / "ads" solo come parola intera (non dentro "header", "read", "shadow"...). */
    private val adToken = Regex("(^|[\\s_-])(ad|ads|adv|dfp|gpt)([\\s_-]|\\d|$)", RegexOption.IGNORE_CASE)

    private val titleSeparators = listOf(" | ", " - ", " – ", " — ", " :: ", " · ", " • ")

    fun extract(html: String, url: String): ParsedBook = extract(Jsoup.parse(html, url))

    internal fun extract(doc: Document): ParsedBook {
        val title = findTitle(doc)
        val author = findAuthor(doc)

        doc.select(junkTags).remove()
        doc.select("[style]").filter {
            it.attr("style").replace(" ", "").lowercase().let { s -> "display:none" in s || "visibility:hidden" in s }
        }.forEach { it.remove() }
        removeNegative(doc.body())

        val content = pickContent(doc.body())
        cleanContent(content)
        val paragraphs = content.flatMap { EpubParser.htmlToParagraphs(it) }
        val words = paragraphs.sumOf { p -> p.split(' ').count { it.isNotEmpty() } }
        if (words < MIN_WORDS) throw BookParseException(ParseError.NO_TEXT)
        return ParsedBook(title, author, listOf(ParsedChapter("", paragraphs)))
    }

    /** Testo condiviso come testo semplice (non HTML). */
    fun fromPlainText(text: String, title: String?): ParsedBook {
        val paragraphs = TxtParser.splitParagraphs(text)
        if (paragraphs.isEmpty()) throw BookParseException(ParseError.NO_TEXT)
        return ParsedBook(title?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() }, null, listOf(ParsedChapter("", paragraphs)))
    }

    // ---- Metadati ----

    private fun meta(doc: Document, query: String): String? =
        doc.select(query).asSequence().map { TextClean.normalize(it.attr("content")) }.firstOrNull { it.isNotEmpty() }

    internal fun findTitle(doc: Document): String? {
        meta(doc, "meta[property=og:title], meta[name=og:title], meta[name=twitter:title]")?.let { return it }
        TextClean.normalize(doc.title()).takeIf { it.isNotEmpty() }?.let { return stripSiteName(it) }
        return doc.selectFirst("h1")?.text()?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() }
    }

    /** "Titolo dell'articolo | Nome del sito" → "Titolo dell'articolo". */
    internal fun stripSiteName(title: String): String {
        val (index, sep) = titleSeparators.map { title.lastIndexOf(it) to it }.maxByOrNull { it.first } ?: return title
        if (index <= 0) return title
        val head = title.substring(0, index).trim()
        val tail = title.substring(index + sep.length).trim()
        // Si toglie solo se ciò che resta è un titolo plausibile e il suffisso è breve.
        return if (head.split(' ').size >= 2 && tail.split(' ').size <= 6) head else title
    }

    private fun findAuthor(doc: Document): String? {
        meta(doc, "meta[name=author], meta[property=article:author], meta[name=article:author], meta[name=byl], meta[name=dc.creator]")
            ?.takeIf { !it.startsWith("http", ignoreCase = true) }
            ?.let { return it }
        return doc.select("[itemprop=author] [itemprop=name], [itemprop=author], [rel=author]").asSequence()
            .map { TextClean.normalize(it.text()) }
            .firstOrNull { it.isNotEmpty() && it.length < 100 }
    }

    // ---- Pulizia ----

    private fun removeNegative(body: Element) {
        val totalText = paragraphTextLength(body).coerceAtLeast(1)
        for (e in body.allElements.toList()) {
            if (e === body || e.parent() == null) continue // già rimosso insieme a un antenato
            val name = e.className() + " " + e.id()
            if (name.isBlank()) continue
            val strong = negative.containsMatchIn(name) || adToken.containsMatchIn(name)
            if (!strong && !weakNegative.containsMatchIn(name)) continue
            // Non si toglie un contenitore che racchiude l'articolo.
            if (e.attr("itemprop") == "articleBody" || e.selectFirst("article, main, [itemprop=articleBody]") != null) continue
            if (!strong && paragraphTextLength(e) * 2 > totalText) continue
            e.remove()
        }
    }

    /** Toglie dal contenuto scelto i blocchi fatti quasi solo di link (elenchi "leggi anche"...). */
    private fun cleanContent(content: List<Element>) {
        for (root in content) {
            for (e in root.select("ul, ol, div, section, table").toList()) {
                if (e === root || e.parent() == null) continue
                val text = TextClean.normalize(e.text())
                if (text.isEmpty()) continue
                if (linkDensity(e, text.length) > 0.5) e.remove()
            }
        }
    }

    // ---- Scelta del contenuto ----

    private fun words(e: Element): Int = TextClean.normalize(e.text()).split(' ').count { it.isNotEmpty() }

    private fun pickContent(body: Element): List<Element> {
        // Marcature esplicite, se contengono abbastanza testo.
        for (query in listOf("[itemprop=articleBody]", "article", "main, [role=main]")) {
            val best = body.select(query).maxByOrNull { paragraphTextLength(it) } ?: continue
            if (words(best) >= MIN_WORDS && paragraphTextLength(best) > 0) return listOf(best)
        }
        return scoreCandidates(body)
    }

    private fun paragraphTextLength(e: Element): Int = e.select("p").sumOf { TextClean.normalize(it.text()).length }

    private fun linkDensity(e: Element, textLength: Int = TextClean.normalize(e.text()).length): Double {
        if (textLength == 0) return 0.0
        val linkLength = e.select("a").sumOf { TextClean.normalize(it.text()).length }
        return linkLength.toDouble() / textLength
    }

    /** Punteggio alla readability: i paragrafi danno punti al genitore (e metà al nonno). */
    private fun scoreCandidates(body: Element): List<Element> {
        val scores = LinkedHashMap<Element, Double>()
        for (p in body.select("p, pre, td, blockquote")) {
            val text = TextClean.normalize(p.text())
            if (text.length < 25) continue
            val score = 1.0 + text.count { it == ',' } + minOf(text.length / 100, 3)
            val parent = p.parent() ?: continue
            scores[parent] = (scores[parent] ?: 0.0) + score
            parent.parent()?.let { gp -> scores[gp] = (scores[gp] ?: 0.0) + score / 2 }
        }
        if (scores.isEmpty()) return listOf(body)
        val adjusted = scores.mapValues { (e, s) -> s * (1 - linkDensity(e)) }
        val (top, topScore) = adjusted.maxBy { it.value }
        // Fratelli con un buon punteggio (articolo spezzato in più blocchi).
        val parent = top.parent() ?: return listOf(top)
        val threshold = maxOf(10.0, topScore * 0.2)
        val result = ArrayList<Element>()
        for (sibling in parent.children()) {
            if (sibling === top) {
                result += sibling
                continue
            }
            val s = adjusted[sibling] ?: 0.0
            val text = TextClean.normalize(sibling.text())
            val goodParagraph = sibling.normalName() == "p" && text.length > 80 && linkDensity(sibling, text.length) < 0.25
            if (s >= threshold || goodParagraph) result += sibling
        }
        return result
    }
}
