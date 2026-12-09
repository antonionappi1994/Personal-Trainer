package app.lampo.parser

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
import java.util.Base64
import java.util.zip.ZipFile

/** Estrae titolo, autore e testo (capitolo per capitolo) da un file EPUB 2/3. */
object EpubParser {

    private class ManifestItem(val id: String, val href: String, val path: String, val mediaType: String, val properties: String)

    /** Algoritmi di offuscamento dei font: non sono DRM, il testo resta leggibile. */
    private val fontObfuscation = setOf("http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC")

    private val blockTags = setOf(
        "p", "div", "section", "article", "aside", "header", "footer", "main", "nav",
        "h1", "h2", "h3", "h4", "h5", "h6", "li", "ul", "ol", "dl", "dt", "dd",
        "blockquote", "pre", "table", "tr", "td", "th", "figure", "figcaption", "hr", "body",
    )

    fun parse(file: File): ParsedBook {
        val zip = try {
            ZipFile(file)
        } catch (e: Exception) {
            throw BookParseException(ParseError.CORRUPT, cause = e)
        }
        zip.use { return parse(zip) }
    }

    private fun parse(zip: ZipFile): ParsedBook {
        val entries = zip.entries().asSequence().associateBy { it.name.lowercase() }
        fun readBytes(path: String): ByteArray? {
            val entry = zip.getEntry(path) ?: entries[path.lowercase()] ?: return null
            return zip.getInputStream(entry).use { it.readBytes() }
        }
        fun read(path: String): String? = readBytes(path)?.toString(Charsets.UTF_8)
        fun readImage(path: String): ByteArray? {
            val entry = zip.getEntry(path) ?: entries[path.lowercase()] ?: return null
            if (entry.isDirectory || entry.size > InlineImages.MAX_BYTES) return null
            return zip.getInputStream(entry).use { it.readBytes() }
        }

        checkDrm(entries.containsKey("meta-inf/rights.xml"), read("META-INF/encryption.xml"))

        val container = read("META-INF/container.xml")
            ?: throw BookParseException(ParseError.CORRUPT, "missing container.xml")
        val opfPath = xml(container).allElements.firstOrNull { local(it) == "rootfile" }?.attr("full-path")
            ?.takeIf { it.isNotBlank() }
            ?: throw BookParseException(ParseError.CORRUPT, "missing OPF reference")
        val opf = xml(read(opfPath) ?: throw BookParseException(ParseError.CORRUPT, "missing OPF"))
        val opfDir = opfPath.substringBeforeLast('/', "")

        val metadata = opf.allElements.firstOrNull { local(it) == "metadata" }
        val title = metadata?.allElements?.firstOrNull { local(it) == "title" }?.text()?.let(TextClean::normalize)
        val author = metadata?.allElements?.firstOrNull { local(it) == "creator" }?.text()?.let(TextClean::normalize)

        val manifest = LinkedHashMap<String, ManifestItem>()
        opf.allElements.filter { local(it) == "item" }.forEach {
            manifest[it.attr("id")] = ManifestItem(
                id = it.attr("id"),
                href = it.attr("href"),
                path = resolve(opfDir, it.attr("href")),
                mediaType = it.attr("media-type"),
                properties = it.attr("properties"),
            )
        }
        val spine = opf.allElements.firstOrNull { local(it) == "spine" }
            ?: throw BookParseException(ParseError.CORRUPT, "missing spine")

        val tocTitles = HashMap<String, String>()
        manifest.values.firstOrNull { "nav" in it.properties.split(' ') }?.let { nav ->
            read(nav.path)?.let { readNavToc(it, nav.path.substringBeforeLast('/', ""), tocTitles) }
        }
        if (tocTitles.isEmpty()) {
            val ncx = manifest[spine.attr("toc")]
                ?: manifest.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" }
            ncx?.let { item -> read(item.path)?.let { readNcxToc(it, item.path.substringBeforeLast('/', ""), tocTitles) } }
        }

        val cover = findCover(metadata, manifest)?.let { readBytes(it.path) }?.takeIf { it.isNotEmpty() }
        val images = InlineImages(cover)
        fun imageFor(baseDir: String, el: Element): String? {
            val src = imageSource(el) ?: return null
            if (src.startsWith("data:", ignoreCase = true)) return images.add(dataUri(src))
            // Risorse remote (http:, https:...) non sono scaricate.
            if (uriScheme.containsMatchIn(src)) return null
            val path = resolve(baseDir, src.substringBefore('#').substringBefore('?'))
            if (path.isEmpty()) return null
            return images.add(path) { readImage(path) }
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
            val baseDir = item.path.substringBeforeLast('/', "")
            val paragraphs = htmlToParagraphs(body) { imageFor(baseDir, it) }
            if (paragraphs.isEmpty()) continue
            val chapterTitle = tocTitles[item.path]
                ?: body.selectFirst("h1, h2, h3")?.text()?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() }
                ?: doc.title().let(TextClean::normalize).takeIf { it.isNotEmpty() && it != title }
                ?: ""
            chapters += ParsedChapter(chapterTitle, paragraphs)
        }
        val (withImages, imageList) = images.finish(chapters)
        if (withImages.isEmpty()) throw BookParseException(ParseError.NO_TEXT)
        return ParsedBook(title, author, withImages, cover, imageList)
    }

    /** DRM: `rights.xml` (Adobe), o risorse cifrate con algoritmi diversi dall'offuscamento dei font. */
    internal fun checkDrm(hasRights: Boolean, encryptionXml: String?) {
        if (hasRights) throw BookParseException(ParseError.DRM_PROTECTED, "META-INF/rights.xml")
        if (encryptionXml == null) return
        val doc = xml(encryptionXml)
        for (data in doc.allElements.filter { local(it) == "encrypteddata" }) {
            val algorithm = data.allElements.firstOrNull { local(it) == "encryptionmethod" }?.attr("Algorithm")?.trim()
            if (algorithm !in fontObfuscation) {
                throw BookParseException(ParseError.DRM_PROTECTED, "encrypted resources: $algorithm")
            }
        }
    }

    /**
     * Copertina: voce del manifest con `properties="cover-image"` (EPUB 3), quella indicata
     * da `<meta name="cover" content="ID">` (EPUB 2), o un'immagine con "cover" nell'id o nel percorso.
     */
    private fun findCover(metadata: Element?, manifest: Map<String, ManifestItem>): ManifestItem? {
        fun isImage(item: ManifestItem) = item.mediaType.startsWith("image/") ||
            item.path.substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
        manifest.values.firstOrNull { "cover-image" in it.properties.split(' ') }?.let { return it }
        val metaCover = metadata?.allElements?.firstOrNull { local(it) == "meta" && it.attr("name") == "cover" }?.attr("content")
        if (!metaCover.isNullOrEmpty()) {
            val item = manifest[metaCover] ?: manifest.values.firstOrNull { it.href == metaCover }
            if (item != null && isImage(item)) return item
        }
        return manifest.values.firstOrNull {
            isImage(it) && ("cover" in it.id.lowercase() || "cover" in it.href.lowercase())
        }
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

    private val uriScheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

    /** Indirizzo di un'immagine: `<img src>`, `<image xlink:href>` / `<image href>` (SVG). */
    internal fun imageSource(el: Element): String? =
        listOf("src", "xlink:href", "href").map { el.attr(it).trim() }.firstOrNull { it.isNotEmpty() }

    /** Byte di un URI `data:...;base64,...`, o null. */
    internal fun dataUri(uri: String): ByteArray? {
        val comma = uri.indexOf(',')
        if (comma < 0 || !uri.substring(0, comma).endsWith(";base64", ignoreCase = true)) return null
        if ((uri.length - comma) / 4 * 3 > InlineImages.MAX_BYTES) return null
        return try {
            Base64.getMimeDecoder().decode(uri.substring(comma + 1))
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /**
     * Converte il corpo HTML in paragrafi di testo semplice. Con [image], ogni `<img>` /
     * `<image>` (SVG) diventa il paragrafo restituito da [image] (un segnaposto, o null per
     * saltarla); un'immagine in mezzo a un paragrafo lo divide in due.
     */
    fun htmlToParagraphs(root: Element, image: ((Element) -> String?)? = null): List<String> {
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
                        if (image != null && (name == "img" || name == "image")) {
                            // Un'immagine scartata (es. spaziatore) non divide il paragrafo.
                            image(node)?.let {
                                flush()
                                out += it
                            }
                        }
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
