package com.flashread.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile

/** Estrae titolo, autore e testo (capitolo per capitolo) da un file EPUB 2/3. */
object EpubParser {

    private class ManifestItem(val path: String, val mediaType: String, val properties: String)

    private val blockTags = setOf(
        "p", "div", "section", "article", "aside", "header", "footer", "main", "nav",
        "h1", "h2", "h3", "h4", "h5", "h6", "li", "ul", "ol", "dl", "dt", "dd",
        "blockquote", "pre", "table", "tr", "td", "th", "figure", "figcaption", "hr", "body",
    )

    fun parse(file: File): ParsedBook {
        val zip = try {
            ZipFile(file)
        } catch (e: Exception) {
            throw BookParseException("Il file EPUB è danneggiato o non valido.", e)
        }
        zip.use { return parse(zip) }
    }

    private fun parse(zip: ZipFile): ParsedBook {
        val entries = zip.entries().asSequence().associateBy { it.name.lowercase() }
        fun read(path: String): String? {
            val entry = zip.getEntry(path) ?: entries[path.lowercase()] ?: return null
            return zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
        }

        val container = read("META-INF/container.xml")
            ?: throw BookParseException("EPUB non valido: manca META-INF/container.xml.")
        val opfPath = xml(container).allElements.firstOrNull { local(it) == "rootfile" }?.attr("full-path")
            ?.takeIf { it.isNotBlank() }
            ?: throw BookParseException("EPUB non valido: manca il riferimento al file OPF.")
        val opf = xml(read(opfPath) ?: throw BookParseException("EPUB non valido: file OPF mancante."))
        val opfDir = opfPath.substringBeforeLast('/', "")

        val metadata = opf.allElements.firstOrNull { local(it) == "metadata" }
        val title = metadata?.allElements?.firstOrNull { local(it) == "title" }?.text()?.let(TextClean::normalize)
        val author = metadata?.allElements?.firstOrNull { local(it) == "creator" }?.text()?.let(TextClean::normalize)

        val manifest = LinkedHashMap<String, ManifestItem>()
        opf.allElements.filter { local(it) == "item" }.forEach {
            manifest[it.attr("id")] = ManifestItem(
                path = resolve(opfDir, it.attr("href")),
                mediaType = it.attr("media-type"),
                properties = it.attr("properties"),
            )
        }
        val spine = opf.allElements.firstOrNull { local(it) == "spine" }
            ?: throw BookParseException("EPUB non valido: manca lo spine.")

        val tocTitles = HashMap<String, String>()
        manifest.values.firstOrNull { "nav" in it.properties.split(' ') }?.let { nav ->
            read(nav.path)?.let { readNavToc(it, nav.path.substringBeforeLast('/', ""), tocTitles) }
        }
        if (tocTitles.isEmpty()) {
            val ncx = manifest[spine.attr("toc")]
                ?: manifest.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" }
            ncx?.let { item -> read(item.path)?.let { readNcxToc(it, item.path.substringBeforeLast('/', ""), tocTitles) } }
        }

        val chapters = ArrayList<ParsedChapter>()
        val itemRefs = spine.allElements.filter { local(it) == "itemref" }
        for (ref in itemRefs) {
            if (ref.attr("linear") == "no") continue
            val item = manifest[ref.attr("idref")] ?: continue
            if (!item.mediaType.contains("html") && !item.path.endsWith("html", ignoreCase = true)) continue
            val html = read(item.path) ?: continue
            val doc = Jsoup.parse(html)
            val body = doc.body()
            val paragraphs = htmlToParagraphs(body)
            if (paragraphs.isEmpty()) continue
            val chapterTitle = tocTitles[item.path]
                ?: body.selectFirst("h1, h2, h3")?.text()?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() }
                ?: doc.title().let(TextClean::normalize).takeIf { it.isNotEmpty() && it != title }
                ?: "Sezione ${chapters.size + 1}"
            chapters += ParsedChapter(chapterTitle, paragraphs)
        }
        if (chapters.isEmpty()) throw BookParseException("Nessun testo trovato nell'EPUB.")
        return ParsedBook(title, author, chapters)
    }

    private fun readNavToc(html: String, baseDir: String, out: MutableMap<String, String>) {
        val doc = Jsoup.parse(html)
        val navs = doc.select("nav")
        val toc = navs.firstOrNull { it.attr("epub:type") == "toc" || it.attr("role") == "doc-toc" } ?: navs.firstOrNull() ?: return
        for (a in toc.select("a[href]")) {
            val path = resolve(baseDir, a.attr("href").substringBefore('#'))
            val text = TextClean.normalize(a.text())
            if (text.isNotEmpty()) out.putIfAbsent(path, text)
        }
    }

    private fun readNcxToc(ncx: String, baseDir: String, out: MutableMap<String, String>) {
        val doc = xml(ncx)
        for (point in doc.allElements.filter { local(it) == "navpoint" }) {
            val label = point.allElements.firstOrNull { local(it) == "text" }?.text()?.let(TextClean::normalize)
            val src = point.allElements.firstOrNull { local(it) == "content" }?.attr("src")
            if (!label.isNullOrEmpty() && !src.isNullOrEmpty()) {
                out.putIfAbsent(resolve(baseDir, src.substringBefore('#')), label)
            }
        }
    }

    /** Converte il corpo HTML in paragrafi di testo semplice. */
    fun htmlToParagraphs(root: Element): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        fun flush() {
            val text = TextClean.normalize(sb.toString())
            if (text.isNotEmpty()) out += text
            sb.setLength(0)
        }
        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                when (node) {
                    is TextNode -> sb.append(node.wholeText)
                    is Element -> {
                        val name = node.normalName()
                        if (name == "br" || name in blockTags) flush()
                    }
                }
            }

            override fun tail(node: Node, depth: Int) {
                if (node is Element && node.normalName() in blockTags) flush()
            }
        }, root)
        flush()
        return out
    }

    private fun xml(text: String): Document = Jsoup.parse(text, "", Parser.xmlParser())

    private fun local(e: Element): String = e.tagName().substringAfter(':').lowercase()

    /** Risolve un href relativo rispetto alla cartella [baseDir] all'interno dello zip. */
    internal fun resolve(baseDir: String, href: String): String {
        val decoded = try {
            URLDecoder.decode(href.replace("+", "%2B"), "UTF-8")
        } catch (e: Exception) {
            href
        }
        val parts = ArrayList<String>()
        if (!decoded.startsWith("/") && baseDir.isNotEmpty()) parts += baseDir.split('/')
        for (seg in decoded.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += seg
            }
        }
        return parts.joinToString("/")
    }
}
