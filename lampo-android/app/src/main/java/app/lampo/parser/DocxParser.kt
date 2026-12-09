package app.lampo.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.File
import java.util.zip.ZipFile

/** Estrae il testo da un documento Word (.docx); i titoli diventano capitoli. */
object DocxParser {

    private class Para(val segments: List<String>, val level: Int?)

    private class StyleInfo(val name: String, val outlineLevel: Int?, val basedOn: String?)

    /** Prefissi degli id/nomi di stile dei titoli (inglese, italiano, tedesco, francese, spagnolo). */
    private val headingPrefixes = listOf("heading", "titolo", "überschrift", "berschrift", "titre", "título", "ttulo")
    private val titleNames = setOf("title", "titolo", "titel", "titre", "título", "ttulo")

    fun parse(file: File): ParsedBook {
        val zip = try {
            ZipFile(file)
        } catch (e: Exception) {
            throw BookParseException(ParseError.CORRUPT, cause = e)
        }
        zip.use {
            try {
                return parse(zip)
            } catch (e: BookParseException) {
                throw e
            } catch (e: Exception) {
                throw BookParseException(ParseError.CORRUPT, cause = e)
            }
        }
    }

    private fun parse(zip: ZipFile): ParsedBook {
        fun entry(path: String) = zip.getEntry(path)
            ?: zip.entries().asSequence().firstOrNull { it.name.equals(path, ignoreCase = true) }
        fun read(path: String): String? {
            val entry = entry(path) ?: return null
            return zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
        }
        fun readImage(path: String): ByteArray? {
            val entry = entry(path) ?: return null
            if (entry.isDirectory || entry.size > InlineImages.MAX_BYTES) return null
            return zip.getInputStream(entry).use { it.readBytes() }
        }
        val document = read("word/document.xml") ?: throw BookParseException(ParseError.CORRUPT, "missing word/document.xml")
        val styles = read("word/styles.xml")?.let { readStyles(xml(it)) } ?: emptyMap()
        val rels = read("word/_rels/document.xml.rels")?.let { readRelationships(xml(it)) } ?: emptyMap()

        val images = InlineImages()
        val imageFor = { relId: String ->
            rels[relId]?.let { path -> images.add(path) { readImage(path) } }
        }
        val paras = readParagraphs(xml(document), styles, imageFor)
        val (chapters, imageList) = images.finish(buildChapters(paras))
        if (chapters.isEmpty()) throw BookParseException(ParseError.NO_TEXT)

        val core = read("docProps/core.xml")?.let(::xml)
        fun meta(name: String) = core?.allElements?.firstOrNull { local(it) == name }?.text()
            ?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() }
        return ParsedBook(meta("title"), meta("creator"), chapters, images = imageList)
    }

    /** Relazioni del documento interne al pacchetto: id → percorso nello zip (es. `word/media/image1.png`). */
    private fun readRelationships(doc: Document): Map<String, String> {
        val out = HashMap<String, String>()
        for (rel in doc.allElements.filter { local(it) == "Relationship" }) {
            if (rel.attr("TargetMode").equals("External", ignoreCase = true)) continue
            val id = rel.attr("Id").takeIf { it.isNotEmpty() } ?: continue
            val target = rel.attr("Target").takeIf { it.isNotEmpty() } ?: continue
            out[id] = EpubParser.resolve("word", target)
        }
        return out
    }

    private fun readStyles(doc: Document): Map<String, StyleInfo> {
        val out = HashMap<String, StyleInfo>()
        for (style in doc.allElements.filter { local(it) == "style" }) {
            val id = attr(style, "styleId") ?: continue
            val name = style.children().firstOrNull { local(it) == "name" }?.let { attr(it, "val") }.orEmpty()
            val basedOn = style.children().firstOrNull { local(it) == "basedOn" }?.let { attr(it, "val") }
            val outline = style.allElements.firstOrNull { local(it) == "outlineLvl" }?.let { attr(it, "val") }?.toIntOrNull()
            out[id] = StyleInfo(name, outline, basedOn)
        }
        return out
    }

    private fun readParagraphs(doc: Document, styles: Map<String, StyleInfo>, image: (String) -> String?): List<Para> {
        val out = ArrayList<Para>()
        for (p in doc.allElements) {
            if (local(p) != "p" || p.parents().any { local(it) == "Fallback" }) continue
            val segments = ArrayList<String>()
            val sb = StringBuilder()
            collect(p, sb, segments, image)
            segments += sb.toString()
            val texts = segments.map(TextClean::normalize).filter { it.isNotEmpty() }
            if (texts.isEmpty()) continue
            val pPr = p.children().firstOrNull { local(it) == "pPr" }
            val styleId = pPr?.children()?.firstOrNull { local(it) == "pStyle" }?.let { attr(it, "val") }
            val outline = pPr?.children()?.firstOrNull { local(it) == "outlineLvl" }?.let { attr(it, "val") }?.toIntOrNull()
            val level = styleId?.let { styleLevel(it, styles) } ?: outline?.takeIf { it in 0..8 }?.plus(1)
            out += Para(texts, level)
        }
        return out
    }

    /**
     * Concatena il testo dei run di [el]; `w:br`/`w:cr` chiudono un paragrafo. Un'immagine
     * (`a:blip r:embed`, `v:imagedata r:id`) diventa un segmento a sé: il segnaposto
     * restituito da [image] per l'id della relazione.
     */
    private fun collect(el: Element, sb: StringBuilder, segments: MutableList<String>, image: (String) -> String?) {
        for (child in el.children()) {
            val parentIsRun = local(el) == "r"
            when (local(child)) {
                "t" -> sb.append(child.wholeText())
                "tab", "ptab" -> if (parentIsRun) sb.append(' ')
                "br", "cr" -> if (parentIsRun) {
                    segments += sb.toString()
                    sb.setLength(0)
                }
                "noBreakHyphen" -> sb.append('-')
                "blip", "imagedata" -> {
                    val relId = attr(child, if (local(child) == "blip") "embed" else "id")
                    val marker = relId?.let(image)
                    if (marker != null) {
                        segments += sb.toString()
                        sb.setLength(0)
                        segments += marker
                    }
                }
                // Paragrafi annidati (caselle di testo) sono letti a parte; proprietà e
                // testo cancellato non contengono testo da leggere.
                "p", "pPr", "rPr", "Fallback", "del", "moveFrom", "instrText", "delText" -> Unit
                else -> collect(child, sb, segments, image)
            }
        }
    }

    /** Livello di titolo dello stile (0 = titolo del documento), o null se non è un titolo. */
    private fun styleLevel(styleId: String, styles: Map<String, StyleInfo>): Int? {
        var id: String? = styleId
        val seen = HashSet<String>()
        while (id != null && seen.add(id)) {
            headingLevel(id)?.let { return it }
            val info = styles[id] ?: return null
            headingLevel(info.name)?.let { return it }
            info.outlineLevel?.takeIf { it in 0..8 }?.let { return it + 1 }
            id = info.basedOn
        }
        return null
    }

    internal fun headingLevel(styleKey: String): Int? {
        val k = styleKey.lowercase().replace(" ", "")
        if (k in titleNames) return 0
        val prefix = headingPrefixes.firstOrNull { k.startsWith(it) } ?: return null
        return k.removePrefix(prefix).takeWhile { it.isDigit() }.toIntOrNull() ?: 1
    }

    private fun buildChapters(paras: List<Para>): List<ParsedChapter> {
        // Si divide ai titoli di livello ≤ 2 (Titolo, Titolo 1, Titolo 2); se il documento usa
        // solo livelli più profondi, al livello più alto presente.
        val minLevel = paras.mapNotNull { it.level }.minOrNull()
        val splitLevel = minLevel?.let { maxOf(2, it) } ?: -1
        val chapters = ArrayList<ParsedChapter>()
        var title = ""
        var current = ArrayList<String>()
        var headingOnly = 0
        for (p in paras) {
            if (p.level != null && p.level <= splitLevel) {
                val carried = if (current.isNotEmpty() && current.size == headingOnly) current else null
                if (carried == null && current.isNotEmpty()) chapters += ParsedChapter(title, current)
                current = ArrayList(carried.orEmpty())
                title = TextClean.normalize(p.segments.filter { imageIndex(it) == null }.joinToString(" "))
                current += p.segments
                headingOnly = current.size
            } else {
                current += p.segments
            }
        }
        if (current.isNotEmpty()) chapters += ParsedChapter(title, current)
        return chapters
    }

    private fun xml(text: String): Document = Jsoup.parse(text, "", Parser.xmlParser())

    private fun local(e: Element): String = e.tagName().substringAfter(':')

    private fun attr(e: Element, localName: String): String? =
        e.attributes().firstOrNull { it.key == localName || it.key.endsWith(":$localName") }?.value
}
