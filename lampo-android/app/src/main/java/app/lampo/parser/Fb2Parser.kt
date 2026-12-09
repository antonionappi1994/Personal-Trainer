package app.lampo.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import java.io.File
import java.nio.charset.Charset
import java.util.Base64
import java.util.zip.ZipFile

/** Legge file FictionBook 2 (`.fb2`, e `.fb2.zip` contenente un solo `.fb2`). */
object Fb2Parser {

    /** Elementi che sono sempre un paragrafo a sé. */
    private val paragraphTags = setOf("p", "v", "subtitle", "text-author", "td", "th")
    private val skippedTags = setOf("image", "binary", "empty-line")
    private val encodingDecl = Regex("encoding\\s*=\\s*[\"']([A-Za-z0-9._:-]+)[\"']")

    fun parse(file: File): ParsedBook {
        val bytes = try {
            readFb2Bytes(file)
        } catch (e: BookParseException) {
            throw e
        } catch (e: Exception) {
            throw BookParseException(ParseError.READ_FAILED, cause = e)
        }
        return try {
            parse(bytes)
        } catch (e: BookParseException) {
            throw e
        } catch (e: Exception) {
            throw BookParseException(ParseError.CORRUPT, cause = e)
        }
    }

    private fun readFb2Bytes(file: File): ByteArray {
        val head = ByteArray(4)
        val n = file.inputStream().use { it.read(head) }
        if (n == 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() &&
            head[2] == 3.toByte() && head[3] == 4.toByte()
        ) {
            val zip = try {
                ZipFile(file)
            } catch (e: Exception) {
                throw BookParseException(ParseError.CORRUPT, cause = e)
            }
            zip.use {
                val entry = zip.entries().asSequence()
                    .filter { !it.isDirectory && it.name.endsWith(".fb2", ignoreCase = true) }
                    .maxByOrNull { it.size }
                    ?: throw BookParseException(ParseError.CORRUPT, "no .fb2 in zip")
                return zip.getInputStream(entry).use { it.readBytes() }
            }
        }
        return file.readBytes()
    }

    fun parse(bytes: ByteArray): ParsedBook {
        val doc = Jsoup.parse(decode(bytes), "", Parser.xmlParser())
        val root = doc.allElements.firstOrNull { local(it) == "fictionbook" }
            ?: throw BookParseException(ParseError.CORRUPT, "not a FictionBook")
        // Rimuove i rimandi alle note ("[1]" attaccato alla parola).
        root.allElements.filter { local(it) == "a" && it.attr("type") == "note" }.forEach { it.remove() }

        val titleInfo = child(root, "description")?.let { child(it, "title-info") }
        val title = titleInfo?.let { child(it, "book-title") }?.text()?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() }
        val author = titleInfo?.let { child(it, "author") }?.let { a ->
            val name = listOf("first-name", "middle-name", "last-name")
                .mapNotNull { child(a, it)?.text()?.let(TextClean::normalize) }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
            name.ifEmpty { child(a, "nickname")?.text()?.let(TextClean::normalize).orEmpty() }
        }?.takeIf { it.isNotEmpty() }

        val binaries = HashMap<String, Element>()
        for (b in root.allElements) if (local(b) == "binary") binaries.putIfAbsent(b.attr("id"), b)
        val cover = cover(binaries, titleInfo)
        val images = InlineImages(cover)
        val imageFor = { el: Element ->
            imageId(el)?.let { id -> images.add(id) { binaries[id]?.let(::decodeBinary) } }
        }

        val chapters = ArrayList<ParsedChapter>()
        for (body in children(root, "body")) {
            val name = body.attr("name").lowercase()
            if (name == "notes" || name == "footnotes" || name == "comments") continue
            Builder(chapters, imageFor).apply {
                walkSection(body, isBody = true)
                flush()
            }
        }
        val (withImages, imageList) = images.finish(chapters)
        if (withImages.isEmpty()) throw BookParseException(ParseError.NO_TEXT)
        return ParsedBook(title, author, withImages, cover, imageList)
    }

    /** Costruisce i capitoli visitando le sezioni in ordine. */
    private class Builder(val out: MutableList<ParsedChapter>, val image: (Element) -> String?) {
        var title = ""
        var paragraphs = ArrayList<String>()
        /** Quanti paragrafi iniziali sono solo titoli di sezione (nessun testo vero). */
        var titleParagraphs = 0

        fun flush() {
            if (paragraphs.isNotEmpty()) out += ParsedChapter(title, paragraphs)
            paragraphs = ArrayList()
            titleParagraphs = 0
            title = ""
        }

        /**
         * Visita una sezione (o un body, con [isBody]). Le sezioni di primo livello sono sempre
         * capitoli; quelle annidate lo sono solo se hanno un titolo, altrimenti il loro testo
         * resta nel capitolo corrente.
         */
        fun walkSection(section: Element, isBody: Boolean = false) {
            for (child in section.children()) {
                when (local(child)) {
                    // Il titolo del body ripete di solito titolo e autore del libro: lo si salta.
                    "title" -> if (!isBody) {
                        val ps = blockParagraphs(child)
                        if (paragraphs.size == titleParagraphs) titleParagraphs += ps.size
                        paragraphs += ps
                    }
                    "section" -> {
                        val sectionTitle = children(child, "title").firstOrNull()
                            ?.let { t -> TextClean.normalize(blockParagraphs(t).joinToString(" ")) }
                            .orEmpty()
                        if (isBody || sectionTitle.isNotEmpty()) {
                            // Se il capitolo corrente contiene solo titoli (es. "Parte prima"),
                            // questi passano al nuovo capitolo invece di formarne uno vuoto.
                            val carried = if (paragraphs.isNotEmpty() && paragraphs.size == titleParagraphs) paragraphs else null
                            if (carried == null) flush()
                            paragraphs = ArrayList(carried.orEmpty())
                            titleParagraphs = paragraphs.size
                            title = sectionTitle
                            walkSection(child)
                            flush()
                        } else {
                            walkSection(child)
                        }
                    }
                    else -> paragraphs += blockParagraphs(child, image)
                }
            }
        }
    }

    /**
     * Paragrafi contenuti in un elemento di blocco (p, poem, cite, epigraph, table...). Con
     * [image], ogni `<image>` diventa il paragrafo restituito da [image] (segnaposto o null);
     * un'immagine dentro un paragrafo lo divide in due.
     */
    private fun blockParagraphs(e: Element, image: ((Element) -> String?)? = null): List<String> {
        val out = ArrayList<String>()
        fun add(text: String) {
            TextClean.normalize(text).takeIf { it.isNotEmpty() }?.let { out += it }
        }
        fun text(el: Element) {
            if (image == null || el.allElements.none { local(it) == "image" }) {
                add(el.text())
                return
            }
            val sb = StringBuilder()
            NodeTraversor.traverse(NodeVisitor { node, _ ->
                if (node is TextNode) {
                    sb.append(node.wholeText)
                } else if (node is Element && local(node) == "image") {
                    image(node)?.let {
                        add(sb.toString())
                        sb.setLength(0)
                        out += it
                    }
                }
            }, el)
            add(sb.toString())
        }
        fun visit(el: Element) {
            val name = local(el)
            when {
                name == "image" && image != null -> image(el)?.let { out += it }
                name in skippedTags -> Unit
                name in paragraphTags -> text(el)
                el.children().isEmpty() -> text(el)
                else -> {
                    // Testo "sciolto" dentro un contenitore (FB2 non valido ma frequente).
                    val loose = el.textNodes().joinToString(" ") { it.text() }
                    if (loose.isNotBlank()) {
                        text(el)
                    } else {
                        el.children().forEach(::visit)
                    }
                }
            }
        }
        visit(e)
        return out
    }

    private fun cover(binaries: Map<String, Element>, titleInfo: Element?): ByteArray? {
        val image = titleInfo?.let { child(it, "coverpage") }?.let { cp -> cp.allElements.firstOrNull { local(it) == "image" } }
            ?: return null
        return imageId(image)?.let { binaries[it] }?.let(::decodeBinary)
    }

    /** Id del `<binary>` a cui rimanda `<image l:href="#id">` (qualsiasi prefisso per xlink). */
    private fun imageId(image: Element): String? =
        image.attributes().firstOrNull { it.key == "href" || it.key.endsWith(":href") }?.value
            ?.trim()?.removePrefix("#")?.takeIf { it.isNotEmpty() }

    private fun decodeBinary(binary: Element): ByteArray? = try {
        Base64.getMimeDecoder().decode(binary.wholeText().trim())
    } catch (e: IllegalArgumentException) {
        null
    }?.takeIf { it.isNotEmpty() }

    /** Decodifica rispettando BOM e la codifica dichiarata nella dichiarazione XML. */
    internal fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val head = String(bytes, 0, minOf(bytes.size, 256), Charsets.ISO_8859_1)
        val declared = head.takeIf { it.trimStart().startsWith("<?xml") }
            ?.substringBefore("?>")
            ?.let { encodingDecl.find(it)?.groupValues?.get(1) }
        val charset = declared?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
        return String(bytes, charset).removePrefix("\uFEFF")
    }

    private fun local(e: Element): String = e.tagName().substringAfter(':').lowercase()

    private fun child(e: Element, name: String): Element? = e.children().firstOrNull { local(it) == name }

    private fun children(e: Element, name: String): List<Element> = e.children().filter { local(it) == name }
}
