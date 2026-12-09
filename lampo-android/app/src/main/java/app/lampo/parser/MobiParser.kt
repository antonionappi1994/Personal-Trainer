package app.lampo.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset

/**
 * Legge file MOBI / AZW / AZW3 (KF8) senza DRM, compresi i file combinati MOBI 6 + KF8.
 *
 * Riferimenti: il formato PalmDB/MOBI documentato su MobileRead e il lettore di Calibre
 * (`calibre/ebooks/mobi/reader`), da cui derivano la gestione dei byte finali dei record
 * di testo e la decompressione HUFF/CDIC.
 */
object MobiParser {

    private const val NULL_INDEX = 0xFFFFFFFFL
    private const val BREAK = "\u0001"
    // Non "\u0003": è il prefisso dei segnaposto delle immagini ([IMAGE_PREFIX]).
    private const val HEADING = "\u0004"

    /** Header MOBI (record 0, o il record 0 della parte KF8 di un file combinato). */
    internal class MobiHeader(
        val compression: Int,
        val textLength: Long,
        val textRecordCount: Int,
        val encryption: Int,
        val mobiVersion: Int,
        val charset: Charset,
        val fullName: String?,
        val firstImageIndex: Long,
        val huffOffset: Long,
        val huffCount: Long,
        val fdstIndex: Long,
        val extraFlags: Int,
        val exth: Map<Int, List<ByteArray>>,
    )

    fun parse(file: File): ParsedBook {
        val data = try {
            file.readBytes()
        } catch (e: Exception) {
            throw BookParseException(ParseError.READ_FAILED, cause = e)
        }
        return parse(data)
    }

    fun parse(data: ByteArray): ParsedBook {
        val records = try {
            readRecords(data)
        } catch (e: BookParseException) {
            throw e
        } catch (e: Exception) {
            throw BookParseException(ParseError.CORRUPT, cause = e)
        }
        try {
            return parseRecords(records)
        } catch (e: BookParseException) {
            throw e
        } catch (e: Exception) {
            throw BookParseException(ParseError.CORRUPT, cause = e)
        }
    }

    private fun parseRecords(records: List<ByteArray>): ParsedBook {
        val header = readHeader(records[0])
        if (header.encryption != 0) throw BookParseException(ParseError.DRM_PROTECTED)

        // File combinato: EXTH 121 indica il record 0 della parte KF8, preceduto da "BOUNDARY".
        var kf8Base = -1
        var kf8Header: MobiHeader? = null
        if (header.mobiVersion == 8) {
            kf8Base = 0
            kf8Header = header
        } else {
            val k8i = header.exth[121]?.firstOrNull()?.takeIf { it.size >= 4 }?.let { u32(it, 0) }
            if (k8i != null && k8i in 1 until records.size.toLong()) {
                val idx = k8i.toInt()
                if (String(records[idx - 1], Charsets.ISO_8859_1).startsWith("BOUNDARY")) {
                    kf8Header = runCatching { readHeader(records[idx]) }.getOrNull()
                    if (kf8Header != null) kf8Base = idx
                }
            }
        }

        val cover = cover(records, header)
        val (chapters, images) = kf8Header?.let { h ->
            if (h.encryption != 0) throw BookParseException(ParseError.DRM_PROTECTED)
            try {
                // Risorse KF8: nei file autonomi contano dal primo record di risorse dell'header
                // KF8; nei file combinati si prova anche l'indice relativo alla parte KF8 e
                // quello della parte MOBI 6 (le immagini sono spesso condivise).
                val own = h.firstImageIndex.takeIf { it != NULL_INDEX }
                val bases = listOfNotNull(own?.plus(kf8Base), own, header.firstImageIndex)
                buildChapters(records, extractText(records, h, kf8Base), kf8 = true, bases, cover)
                    .takeIf { it.first.isNotEmpty() }
            } catch (e: BookParseException) {
                if (kf8Base == 0) throw e else null
            } catch (e: Exception) {
                if (kf8Base == 0) throw e else null
            }
        } ?: if (kf8Base != 0) {
            buildChapters(records, extractText(records, header, 0), kf8 = false, listOf(header.firstImageIndex), cover)
        } else {
            emptyList<ParsedChapter>() to emptyList()
        }
        if (chapters.isEmpty()) throw BookParseException(ParseError.NO_TEXT)

        val meta = kf8Header ?: header
        val title = exthString(header, 503) ?: exthString(meta, 503) ?: header.fullName
        val author = exthString(header, 100) ?: exthString(meta, 100)
        return ParsedBook(
            title = title?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
            author = author?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
            chapters = chapters,
            coverImage = cover,
            images = images,
        )
    }

    // ---- PalmDB ----

    internal fun readRecords(data: ByteArray): List<ByteArray> {
        // Topaz (vecchi .azw "TPZ"): formato diverso, non supportato.
        if (data.size >= 3 && String(data, 0, 3, Charsets.ISO_8859_1) == "TPZ") {
            throw BookParseException(ParseError.UNSUPPORTED_FORMAT, "Topaz")
        }
        if (data.size < 78 + 8) throw BookParseException(ParseError.CORRUPT, "file too short")
        val type = String(data, 60, 8, Charsets.ISO_8859_1)
        if (type != "BOOKMOBI") throw BookParseException(ParseError.CORRUPT, "not a MOBI file: $type")
        val count = u16(data, 76)
        if (count == 0 || 78 + count * 8 > data.size) throw BookParseException(ParseError.CORRUPT, "bad record list")
        val offsets = LongArray(count) { u32(data, 78 + it * 8) }
        return List(count) { i ->
            val start = offsets[i]
            val end = if (i + 1 < count) offsets[i + 1] else data.size.toLong()
            if (start < 0 || start > data.size || end < start || end > data.size) {
                throw BookParseException(ParseError.CORRUPT, "bad record offset")
            }
            data.copyOfRange(start.toInt(), end.toInt())
        }
    }

    internal fun readHeader(r0: ByteArray): MobiHeader {
        if (r0.size < 16 + 8 || String(r0, 16, 4, Charsets.ISO_8859_1) != "MOBI") {
            throw BookParseException(ParseError.CORRUPT, "missing MOBI header")
        }
        val compression = u16(r0, 0)
        val textLength = u32(r0, 4)
        val textRecords = u16(r0, 8)
        val encryption = u16(r0, 12)
        val headerLength = u32(r0, 20).toInt()
        fun field(offset: Int): Long = if (offset + 4 <= 16 + headerLength && offset + 4 <= r0.size) u32(r0, offset) else NULL_INDEX
        val encoding = field(28)
        val version = field(36).let { if (it == NULL_INDEX) 0 else it.toInt() }
        val charset = when (encoding) {
            65001L -> Charsets.UTF_8
            else -> Charset.forName("windows-1252")
        }
        val fullNameOffset = field(0x54)
        val fullNameLength = field(0x58)
        val fullName = if (fullNameOffset != NULL_INDEX && fullNameLength != NULL_INDEX &&
            fullNameLength > 0 && fullNameOffset + fullNameLength <= r0.size
        ) {
            String(r0, fullNameOffset.toInt(), fullNameLength.toInt(), charset)
        } else {
            null
        }
        val exthFlags = field(0x80)
        // Come Calibre: i flag dei dati extra esistono solo per header abbastanza lunghi (versione ≥ 5).
        val extraFlags = if (version >= 5 && headerLength >= 0xE4 && 0xF4 <= r0.size) u16(r0, 0xF2) else 0
        val exth = HashMap<Int, MutableList<ByteArray>>()
        if (exthFlags != NULL_INDEX && (exthFlags and 0x40) != 0L) {
            readExth(r0, 16 + headerLength, exth)
        }
        return MobiHeader(
            compression = compression,
            textLength = textLength,
            textRecordCount = textRecords,
            encryption = encryption,
            mobiVersion = version,
            charset = charset,
            fullName = fullName,
            firstImageIndex = field(0x6C),
            huffOffset = field(0x70),
            huffCount = field(0x74),
            fdstIndex = if (version >= 8) field(0xC0) else NULL_INDEX,
            extraFlags = extraFlags,
            exth = exth,
        )
    }

    private fun readExth(r0: ByteArray, start: Int, out: MutableMap<Int, MutableList<ByteArray>>) {
        if (start + 12 > r0.size || String(r0, start, 4, Charsets.ISO_8859_1) != "EXTH") return
        val count = u32(r0, start + 8)
        var pos = start + 12
        var i = 0L
        while (i < count && pos + 8 <= r0.size) {
            val type = u32(r0, pos).toInt()
            val len = u32(r0, pos + 4).toInt()
            if (len < 8 || pos + len > r0.size) break
            out.getOrPut(type) { ArrayList() } += r0.copyOfRange(pos + 8, pos + len)
            pos += len
            i++
        }
    }

    private fun exthString(h: MobiHeader, type: Int): String? =
        h.exth[type]?.firstOrNull()?.let { String(it, h.charset) }?.takeIf { it.isNotBlank() }

    // ---- Testo ----

    /** Decomprime i record di testo; [base] è l'indice del record 0 dell'header usato. */
    internal fun extractText(records: List<ByteArray>, h: MobiHeader, base: Int): String {
        val huff = if (h.compression == 17480) {
            if (h.huffOffset == NULL_INDEX || h.huffCount == NULL_INDEX || h.huffCount < 1) {
                throw BookParseException(ParseError.CORRUPT, "missing HUFF records")
            }
            val first = base + h.huffOffset.toInt()
            val last = first + h.huffCount.toInt()
            if (first < 0 || last > records.size) throw BookParseException(ParseError.CORRUPT, "bad HUFF records")
            HuffCdicReader(records.subList(first, last))
        } else {
            null
        }
        val out = ByteArrayOutputStream()
        val lastRecord = minOf(base + h.textRecordCount, records.size - 1)
        for (i in base + 1..lastRecord) {
            val rec = records[i]
            val body = rec.copyOf(maxOf(0, rec.size - trailingEntriesSize(rec, h.extraFlags)))
            val text = when (h.compression) {
                1 -> body
                2 -> PalmDoc.decompress(body)
                17480 -> huff!!.unpack(body)
                else -> throw BookParseException(ParseError.UNSUPPORTED_FORMAT, "compression ${h.compression}")
            }
            out.write(text)
        }
        var raw = out.toByteArray()
        // KF8: il flusso 0 (l'XHTML) è seguito da CSS/SVG; la tabella FDST ne indica i confini.
        if (h.fdstIndex != NULL_INDEX) {
            val fdst = records.getOrNull(base + h.fdstIndex.toInt())
            if (fdst != null && fdst.size >= 20 && String(fdst, 0, 4, Charsets.ISO_8859_1) == "FDST") {
                val tableOffset = u32(fdst, 4).toInt()
                val flows = u32(fdst, 8)
                if (flows >= 1 && tableOffset + 8 <= fdst.size) {
                    val end = u32(fdst, tableOffset + 4)
                    if (end in 1..raw.size.toLong()) raw = raw.copyOf(end.toInt())
                }
            }
        }
        return String(raw, h.charset)
    }

    /**
     * Numero di byte "extra" in coda a un record di testo (porting di
     * `sizeof_trailing_entries` di Calibre): voci TBS/indice (bit 1..15 dei flag),
     * con lunghezza codificata a ritroso, e i byte multibyte (bit 0).
     */
    internal fun trailingEntriesSize(data: ByteArray, extraFlags: Int): Int {
        fun entrySize(end: Int): Int {
            var bitPos = 0
            var result = 0
            var p = end
            while (true) {
                if (p <= 0) return result
                val v = data[p - 1].toInt() and 0xFF
                result = result or ((v and 0x7F) shl bitPos)
                bitPos += 7
                p--
                if ((v and 0x80) != 0 || bitPos >= 28 || p == 0) return result
            }
        }
        var num = 0
        val size = data.size
        var flags = extraFlags ushr 1
        while (flags != 0) {
            if ((flags and 1) != 0) {
                num += entrySize(size - num)
                if (num > size) return size
            }
            flags = flags ushr 1
        }
        if ((extraFlags and 1) != 0 && size - num - 1 >= 0) {
            num += (data[size - num - 1].toInt() and 0x3) + 1
        }
        return minOf(num, size)
    }

    // ---- Immagini ----

    private val kindleEmbed = Regex("kindle:embed:([0-9A-Va-v]+)")
    private val recIndexAttrs = listOf("recindex", "hirecindex", "lorecindex")

    /**
     * Capitoli e immagini dall'HTML. [bases] sono gli indici candidati del primo record di
     * immagini/risorse: `recindex` (MOBI 6) e `kindle:embed:XXXX` (KF8, base 32) contano da 1.
     */
    private fun buildChapters(
        records: List<ByteArray>,
        html: String,
        kf8: Boolean,
        bases: List<Long>,
        cover: ByteArray?,
    ): Pair<List<ParsedChapter>, List<ByteArray>> {
        val images = InlineImages(cover)
        val valid = bases.filter { it != NULL_INDEX && it in 0 until records.size.toLong() }.distinct()
        val base = if (valid.size > 1) chooseBase(records, html, valid) else valid.firstOrNull()
        val resolver: ((Element) -> String?)? = base?.let { b -> { el -> imageFor(records, images, b, el) } }
        return images.finish(htmlToChapters(html, kf8, resolver))
    }

    /** La base con cui il maggior numero di riferimenti `kindle:embed` porta a un'immagine. */
    private fun chooseBase(records: List<ByteArray>, html: String, bases: List<Long>): Long {
        val refs = kindleEmbed.findAll(html).mapNotNull { it.groupValues[1].toLongOrNull(32) }.distinct().take(64).toList()
        return bases.maxByOrNull { b -> refs.count { n -> records.getOrNull((b + n - 1).toInt())?.let(::isImage) == true } }!!
    }

    private fun imageFor(records: List<ByteArray>, images: InlineImages, base: Long, el: Element): String? {
        val n = recIndexAttrs.firstNotNullOfOrNull { el.attr(it).trim().toLongOrNull() }
            ?: EpubParser.imageSource(el)?.let { kindleEmbed.find(it)?.groupValues?.get(1)?.toLongOrNull(32) }
            ?: return null
        val idx = base + n - 1
        if (n < 1 || idx >= records.size) return null
        return images.add(idx) { records[idx.toInt()].takeIf(::isImage) }
    }

    // ---- HTML → capitoli ----

    private val xmlDecl = Regex("<\\?xml[^>]*\\?>", RegexOption.IGNORE_CASE)
    private val doctype = Regex("<!DOCTYPE[^>]*>", RegexOption.IGNORE_CASE)
    private val headOpen = Regex("<head[\\s>]", RegexOption.IGNORE_CASE)
    private val headClose = Regex("</head\\s*>", RegexOption.IGNORE_CASE)
    private val bodyOpen = Regex("<body[\\s>]", RegexOption.IGNORE_CASE)

    /** Toglie i blocchi `<head>…</head>` (KF8 concatena più documenti XHTML). */
    private fun removeHeads(html: String): String {
        val sb = StringBuilder(html.length)
        var pos = 0
        while (true) {
            val open = headOpen.find(html, pos) ?: break
            val close = headClose.find(html, open.range.last) ?: break
            val body = bodyOpen.find(html, open.range.last)
            if (body != null && body.range.first < close.range.first) {
                // <head> non chiuso: lo si lascia a Jsoup.
                sb.append(html, pos, body.range.first)
                pos = body.range.first
                continue
            }
            sb.append(html, pos, open.range.first)
            pos = close.range.last + 1
        }
        sb.append(html, pos, html.length)
        return sb.toString()
    }

    /**
     * Divide l'HTML ai `<mbp:pagebreak>`; se assenti e il file è KF8, ai titoli h1/h2.
     * Il titolo del capitolo è il primo h1–h3 della parte, altrimenti "". Le immagini
     * diventano i paragrafi restituiti da [image] (vedi [EpubParser.htmlToParagraphs]).
     */
    internal fun htmlToChapters(html: String, kf8: Boolean, image: ((Element) -> String?)? = null): List<ParsedChapter> {
        val cleaned = html.replace(xmlDecl, "").replace(doctype, "").let(::removeHeads)
        val doc = Jsoup.parse(cleaned)
        doc.select("head, title, script, style, link, meta, guide").remove()
        val body = doc.body()
        val breaks = body.getElementsByTag("mbp:pagebreak")
        val splitAtHeadings = kf8 && breaks.isEmpty()
        for (br in breaks.toList()) {
            br.before(marker(BREAK))
            br.unwrap()
        }
        for (h in body.select("h1, h2, h3").toList()) {
            val level = h.normalName()[1]
            h.before(marker(HEADING + level + TextClean.normalize(h.text())))
        }
        val chapters = ArrayList<ParsedChapter>()
        var title: String? = null
        var current = ArrayList<String>()
        fun close() {
            if (current.isNotEmpty()) chapters += ParsedChapter(title ?: "", current)
            current = ArrayList()
            title = null
        }
        for (p in EpubParser.htmlToParagraphs(body, image)) {
            when {
                p.startsWith(BREAK) -> close()
                p.startsWith(HEADING) -> {
                    val level = p[1]
                    if (splitAtHeadings && level <= '2' && current.isNotEmpty()) close()
                    val text = p.substring(2)
                    if (title == null && text.isNotEmpty()) title = text
                }
                else -> current += p
            }
        }
        close()
        return chapters
    }

    private fun marker(text: String): Element = Element("p").text(text)

    // ---- Copertina ----

    private fun cover(records: List<ByteArray>, h: MobiHeader): ByteArray? {
        if (h.firstImageIndex == NULL_INDEX) return null
        val offsets = buildList {
            h.exth[201]?.firstOrNull()?.takeIf { it.size >= 4 }?.let { add(u32(it, 0)) }
            h.exth[202]?.firstOrNull()?.takeIf { it.size >= 4 }?.let { add(u32(it, 0)) }
        }
        for (off in offsets) {
            if (off == NULL_INDEX) continue
            val idx = h.firstImageIndex + off
            if (idx < 0 || idx >= records.size) continue
            val img = records[idx.toInt()]
            if (isImage(img)) return img
        }
        return null
    }

    internal fun isImage(b: ByteArray): Boolean {
        if (b.size < 4) return false
        val b0 = b[0].toInt() and 0xFF
        val b1 = b[1].toInt() and 0xFF
        return (b0 == 0xFF && b1 == 0xD8) || // JPEG
            (b0 == 0x89 && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte() && b[3] == 'G'.code.toByte()) ||
            (b0 == 'G'.code && b1 == 'I'.code && b[2] == 'F'.code.toByte()) ||
            (b0 == 'B'.code && b1 == 'M'.code) ||
            (b.size >= 12 && String(b, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(b, 8, 4, Charsets.ISO_8859_1) == "WEBP")
    }

    // ---- Utilità ----

    internal fun u16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    internal fun u32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)
}

/** Compressione PalmDOC (LZ77 semplificato) usata da PDB e MOBI. */
object PalmDoc {
    fun decompress(input: ByteArray): ByteArray {
        var buf = ByteArray(input.size * 2 + 16)
        var len = 0
        fun put(b: Int) {
            if (len == buf.size) buf = buf.copyOf(buf.size * 2)
            buf[len++] = b.toByte()
        }
        var i = 0
        while (i < input.size) {
            val c = input[i++].toInt() and 0xFF
            when {
                c in 1..8 -> {
                    var k = 0
                    while (k < c && i < input.size) {
                        put(input[i++].toInt())
                        k++
                    }
                }
                c < 0x80 -> put(c)
                c >= 0xC0 -> {
                    put(' '.code)
                    put(c xor 0x80)
                }
                else -> {
                    if (i >= input.size) break
                    val pair = ((c shl 8) or (input[i++].toInt() and 0xFF)) and 0x3FFF
                    val distance = pair ushr 3
                    val length = (pair and 7) + 3
                    if (distance == 0 || distance > len) continue
                    var src = len - distance
                    repeat(length) { put(buf[src++].toInt()) }
                }
            }
        }
        return buf.copyOf(len)
    }
}
