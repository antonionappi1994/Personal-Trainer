package app.lampo

import app.lampo.parser.BookParseException
import app.lampo.parser.HuffCdicReader
import app.lampo.parser.MobiParser
import app.lampo.parser.PalmDoc
import app.lampo.parser.ParseError
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset

/** Fixture MOBI costruite in memoria: PalmDB, record 0 (PalmDOC + MOBI + EXTH), testo, immagini. */
object MobiFixture {
    const val NULL = 0xFFFFFFFF.toInt()
    val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)

    fun palmDb(records: List<ByteArray>): ByteArray {
        val headerSize = 78 + records.size * 8 + 2
        val out = ByteBuffer.allocate(headerSize + records.sumOf { it.size })
        out.put("Test book".toByteArray().copyOf(32))
        out.position(60)
        out.put("BOOKMOBI".toByteArray())
        out.position(76)
        out.putShort(records.size.toShort())
        var offset = headerSize
        records.forEachIndexed { i, r ->
            out.putInt(offset)
            out.putInt(i * 2)
            offset += r.size
        }
        out.putShort(0)
        records.forEach { out.put(it) }
        return out.array()
    }

    fun record0(
        compression: Int = 1,
        textLength: Int = 0,
        textRecords: Int = 1,
        encryption: Int = 0,
        encoding: Int = 65001,
        version: Int = 6,
        fullName: String = "Full Name",
        firstImage: Int = NULL,
        huffOffset: Int = 0,
        huffCount: Int = 0,
        fdst: Int = NULL,
        extraFlags: Int = 0,
        exth: List<Pair<Int, ByteArray>> = emptyList(),
    ): ByteArray {
        val headerLen = 0xE8
        val head = ByteBuffer.allocate(16 + headerLen)
        head.putShort(0, compression.toShort())
        head.putInt(4, textLength)
        head.putShort(8, textRecords.toShort())
        head.putShort(10, 4096)
        head.putShort(12, encryption.toShort())
        for (i in 16 + 24 until 16 + headerLen step 4) head.putInt(i, NULL)
        head.position(16)
        head.put("MOBI".toByteArray())
        head.putInt(20, headerLen)
        head.putInt(24, 2)
        head.putInt(28, encoding)
        head.putInt(32, 1234)
        head.putInt(36, version)
        head.putInt(0x6C, firstImage)
        head.putInt(0x70, huffOffset)
        head.putInt(0x74, huffCount)
        head.putInt(0x80, if (exth.isEmpty()) 0 else 0x40)
        head.putInt(0xC0, fdst)
        head.putShort(0xF2, extraFlags.toShort())

        val exthBytes = ByteArrayOutputStream()
        if (exth.isNotEmpty()) {
            val recs = ByteArrayOutputStream()
            for ((type, data) in exth) {
                recs.write(be32(type))
                recs.write(be32(data.size + 8))
                recs.write(data)
            }
            val body = recs.toByteArray()
            val pad = (4 - body.size % 4) % 4
            exthBytes.write("EXTH".toByteArray())
            exthBytes.write(be32(12 + body.size + pad))
            exthBytes.write(be32(exth.size))
            exthBytes.write(body)
            exthBytes.write(ByteArray(pad))
        }
        val name = fullName.toByteArray(if (encoding == 65001) Charsets.UTF_8 else Charset.forName("windows-1252"))
        val nameOffset = 16 + headerLen + exthBytes.size()
        head.putInt(0x54, nameOffset)
        head.putInt(0x58, name.size)
        return head.array() + exthBytes.toByteArray() + name + ByteArray(4)
    }

    fun be32(v: Int) = ByteBuffer.allocate(4).putInt(v).array()

    /** Compressore PalmDOC semplice (back-reference, spazio+carattere, letterali). */
    fun palmDocEncode(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < data.size) {
            var bestLen = 0
            var bestDist = 0
            for (dist in 1..minOf(i, 2047)) {
                var l = 0
                while (l < 10 && i + l < data.size && data[i + l] == data[i - dist + l]) l++
                if (l >= 3 && l > bestLen) {
                    bestLen = l
                    bestDist = dist
                }
            }
            val b = data[i].toInt() and 0xFF
            when {
                bestLen >= 3 -> {
                    val v = 0x8000 or (bestDist shl 3) or (bestLen - 3)
                    out.write(v ushr 8)
                    out.write(v and 0xFF)
                    i += bestLen
                }
                b == 0x20 && i + 1 < data.size && (data[i + 1].toInt() and 0xFF) in 0x40..0x7F -> {
                    out.write((data[i + 1].toInt() and 0xFF) xor 0x80)
                    i += 2
                }
                b == 0 || b in 0x09..0x7F -> {
                    out.write(b)
                    i++
                }
                else -> {
                    var n = 0
                    while (n < 8 && i + n < data.size && (data[i + n].toInt() and 0xFF).let { it in 1..8 || it >= 0x80 }) n++
                    out.write(n)
                    out.write(data, i, n)
                    i += n
                }
            }
        }
        return out.toByteArray()
    }

    // ---- HUFF/CDIC sintetico ----
    // Codici: byte iniziale 1..255 → codice di 8 bit (frase 255 - byte); byte iniziale 0 → codice
    // di 9 bit (non terminale: risolto con le tabelle mincode/maxcode), 000000001 = frase 255,
    // 000000000 = frase 256.

    fun huffRecord(): ByteArray {
        val b = ByteBuffer.allocate(24 + 256 * 4 + 64 * 4)
        b.put("HUFF".toByteArray())
        b.putInt(0x18)
        b.putInt(24)
        b.putInt(24 + 1024)
        b.putInt(0)
        b.putInt(0)
        b.putInt(9) // byte 0: lunghezza minima 9, non terminale
        for (i in 1..255) b.putInt(8 or 0x80 or (255 shl 8))
        for (len in 1..32) {
            b.putInt(0) // mincode
            b.putInt(if (len == 9) 256 else 0) // maxcode
        }
        return b.array()
    }

    fun cdicRecord(phrases: List<Pair<ByteArray, Boolean>>, totalPhrases: Int, bits: Int): ByteArray {
        val table = ByteArrayOutputStream()
        val entries = ByteArrayOutputStream()
        val base = phrases.size * 2
        for ((data, literal) in phrases) {
            val off = base + entries.size()
            table.write(off ushr 8)
            table.write(off and 0xFF)
            val blen = data.size or (if (literal) 0x8000 else 0)
            entries.write(blen ushr 8)
            entries.write(blen and 0xFF)
            entries.write(data)
        }
        return "CDIC".toByteArray() + be32(0x10) + be32(totalPhrases) + be32(bits) + table.toByteArray() + entries.toByteArray()
    }

    fun huffEncode(symbols: List<Int>): ByteArray {
        val bits = StringBuilder()
        for (s in symbols) {
            when (s) {
                255 -> bits.append("000000001")
                256 -> bits.append("000000000")
                else -> bits.append(Integer.toBinaryString(255 - s).padStart(8, '0'))
            }
        }
        while (bits.length % 8 != 0) bits.append('0')
        return ByteArray(bits.length / 8) { Integer.parseInt(bits.substring(it * 8, it * 8 + 8), 2).toByte() }
    }

    /** 257 frasi "w0 ".."w256 "; la frase 3 è compressa a sua volta (= frase 0 + frase 1). */
    fun huffDictionary(): List<ByteArray> {
        val phrases = (0..256).map { ("w$it ".toByteArray()) to true }.toMutableList()
        phrases[3] = huffEncode(listOf(0, 1)) to false
        return listOf(
            huffRecord(),
            cdicRecord(phrases.subList(0, 256), 257, 8),
            cdicRecord(phrases.subList(256, 257), 257, 8),
        )
    }
}

class MobiParserTest {
    private fun write(bytes: ByteArray): File = File.createTempFile("test", ".mobi").apply {
        writeBytes(bytes)
        deleteOnExit()
    }

    private fun expectError(reason: ParseError, block: () -> Unit) {
        try {
            block()
            fail("expected $reason")
        } catch (e: BookParseException) {
            assertEquals(reason, e.reason)
        }
    }

    private val html = "<html><head><guide><reference type=\"toc\" title=\"Indice\" filepos=\"1\"/></guide></head><body>" +
        "<h2>Capitolo primo</h2><p>C'era una volta un re.</p><p>Fine del primo è qui.</p>" +
        "<mbp:pagebreak/><p>Testo senza titolo.</p><mbp:pagebreak/>" +
        "<h1>Capitolo terzo</h1><p>Ultimo paragrafo, con <b>grassetto</b>.</p></body></html>"

    private fun checkChapters(book: app.lampo.parser.ParsedBook) {
        assertEquals(listOf("Capitolo primo", "", "Capitolo terzo"), book.chapters.map { it.title })
        assertEquals(
            listOf("Capitolo primo", "C'era una volta un re.", "Fine del primo è qui."),
            book.chapters[0].paragraphs,
        )
        assertEquals(listOf("Testo senza titolo."), book.chapters[1].paragraphs)
        assertEquals(listOf("Capitolo terzo", "Ultimo paragrafo, con grassetto."), book.chapters[2].paragraphs)
    }

    @Test
    fun parsesUncompressedMobiWithTrailingEntriesAndCover() {
        val text = html.toByteArray(Charsets.UTF_8)
        // Divide il testo a metà di "è" (C3 A8): il record 1 finisce con C3, poi i byte
        // multibyte (A8 + contatore) e una voce TBS di 3 byte, tutti da togliere.
        val split = text.indexOf(0xA8.toByte())
        val rec1 = text.copyOfRange(0, split) + byteArrayOf(0xA8.toByte(), 0x01) + byteArrayOf(0x11, 0x22, 0x83.toByte())
        val rec2 = text.copyOfRange(split, text.size) + byteArrayOf(0x00) + byteArrayOf(0x81.toByte())
        val r0 = MobiFixture.record0(
            textLength = text.size,
            textRecords = 2,
            firstImage = 3,
            extraFlags = 0b11,
            exth = listOf(
                503 to "Il titolo vero".toByteArray(),
                100 to "Mario Rossi".toByteArray(),
                201 to MobiFixture.be32(1),
            ),
        )
        val other = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
        val book = MobiParser.parse(write(MobiFixture.palmDb(listOf(r0, rec1, rec2, other, MobiFixture.JPEG))))
        assertEquals("Il titolo vero", book.title)
        assertEquals("Mario Rossi", book.author)
        assertArrayEquals(MobiFixture.JPEG, book.coverImage)
        checkChapters(book)
    }

    @Test
    fun parsesPalmDocCompressedCp1252Mobi() {
        val text = html.toByteArray(Charset.forName("windows-1252"))
        val half = text.size / 2
        val records = listOf(text.copyOfRange(0, half), text.copyOfRange(half, text.size)).map { MobiFixture.palmDocEncode(it) }
        records.forEachIndexed { i, r ->
            assertArrayEquals(text.copyOfRange(if (i == 0) 0 else half, if (i == 0) half else text.size), PalmDoc.decompress(r))
        }
        val r0 = MobiFixture.record0(compression = 2, textLength = text.size, textRecords = 2, encoding = 1252, fullName = "Nome è completo")
        val book = MobiParser.parse(write(MobiFixture.palmDb(listOf(r0) + records)))
        assertEquals("Nome è completo", book.title) // nessun EXTH 503: campo full name
        assertNull(book.author)
        assertNull(book.coverImage)
        checkChapters(book)
    }

    @Test
    fun palmDocDecoderHandlesAllTokenTypes() {
        // letterali 0x09..0x7F e 0x00
        assertArrayEquals("Ab\t".toByteArray() + byteArrayOf(0), PalmDoc.decompress("Ab\t".toByteArray() + byteArrayOf(0)))
        // 0x01..0x08: copia di n byte letterali (anche ≥ 0x80)
        assertArrayEquals(
            byteArrayOf(0x80.toByte(), 0xFF.toByte(), 0x05, 'x'.code.toByte()),
            PalmDoc.decompress(byteArrayOf(0x03, 0x80.toByte(), 0xFF.toByte(), 0x05, 'x'.code.toByte())),
        )
        // 0xC0..0xFF: spazio + (byte xor 0x80)
        assertArrayEquals(" a b".toByteArray(), PalmDoc.decompress(byteArrayOf(0xE1.toByte(), 0xE2.toByte())))
        // 0x80..0xBF: back-reference (distanza 3, lunghezza 3+2=5, con sovrapposizione)
        val pair = 0x8000 or (3 shl 3) or 2
        assertArrayEquals(
            "abcabcab".toByteArray(),
            PalmDoc.decompress("abc".toByteArray() + byteArrayOf((pair ushr 8).toByte(), pair.toByte())),
        )
        // distanza 1 = ripetizione dell'ultimo byte
        val run = 0x8000 or (1 shl 3) or 7
        assertArrayEquals("zzzzzzzzzzz".toByteArray(), PalmDoc.decompress(byteArrayOf('z'.code.toByte(), (run ushr 8).toByte(), run.toByte())))
        // round trip del compressore di test
        val sample = "Nel mezzo del cammin di nostra vita mi ritrovai per una selva oscura, ché la diritta via era smarrita. àèìòù".toByteArray()
        assertArrayEquals(sample, PalmDoc.decompress(MobiFixture.palmDocEncode(sample)))
    }

    @Test
    fun trailingEntrySizes() {
        val text = "Hello".toByteArray()
        // nessun flag
        assertEquals(0, MobiParser.trailingEntriesSize(text, 0))
        // solo multibyte: 2 byte extra + contatore (2 → 3 byte)
        assertEquals(3, MobiParser.trailingEntriesSize(text + byteArrayOf(0x11, 0x22, 0x02), 1))
        // voce TBS con lunghezza su due byte, letta a ritroso: l'ultimo byte 0x01 (senza bit alto),
        // poi 0x82 (bit alto = fine): 1 | (2 << 7) = 257.
        val entry = ByteArray(257 - 2) { 7 } + byteArrayOf(0x82.toByte(), 0x01)
        assertEquals(257, MobiParser.trailingEntriesSize(text + entry, 0b10))
        // due voci TBS (bit 1 e 2) + multibyte
        val rec = text + byteArrayOf(0x00) + byteArrayOf(9, 0x82.toByte()) + byteArrayOf(0x81.toByte())
        assertEquals(4, MobiParser.trailingEntriesSize(rec, 0b111))
    }

    @Test
    fun huffCdicDecodesFixedAndVariableLengthCodes() {
        val reader = HuffCdicReader(MobiFixture.huffDictionary())
        val symbols = listOf(10, 255, 0, 256, 3, 254, 2)
        val expected = "w10 w255 w0 w256 w0 w1 w254 w2 "
        assertEquals(expected, String(reader.unpack(MobiFixture.huffEncode(symbols))))
        // la frase ricorsiva, ora in cache, dà lo stesso risultato
        assertEquals("w0 w1 w0 w1 ", String(reader.unpack(MobiFixture.huffEncode(listOf(3, 3)))))
    }

    @Test
    fun parsesHuffCdicMobi() {
        // Il testo HTML è composto da frasi "wN " del dizionario di test, più alcune frasi di markup.
        val dict = MobiFixture.huffDictionary().toMutableList()
        val phrases = (0..256).map { ("w$it ".toByteArray()) to true }.toMutableList()
        phrases[3] = MobiFixture.huffEncode(listOf(0, 1)) to false
        phrases[200] = "<p>".toByteArray() to true
        phrases[201] = "</p>".toByteArray() to true
        phrases[202] = "<mbp:pagebreak/>".toByteArray() to true
        dict[1] = MobiFixture.cdicRecord(phrases.subList(0, 256), 257, 8)
        val rec1 = MobiFixture.huffEncode(listOf(200, 4, 5, 6, 201, 202, 200, 3, 256, 201))
        val r0 = MobiFixture.record0(compression = 17480, textRecords = 1, huffOffset = 2, huffCount = 3)
        val book = MobiParser.parse(write(MobiFixture.palmDb(listOf(r0, rec1) + dict)))
        assertEquals(listOf("w4 w5 w6", "w0 w1 w256"), book.chapters.map { it.paragraphs.single() })
        assertEquals("Full Name", book.title)
    }

    @Test
    fun parsesStandaloneKf8SplittingAtHeadingsAndDroppingCssFlow() {
        val xhtml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><html xmlns=\"http://www.w3.org/1999/xhtml\">" +
            "<head><title>Non è testo</title></head><body aid=\"0\"><h1>Uno</h1><p>Primo testo.</p>" +
            "<h3>Sotto</h3><p>Ancora uno.</p><h2>Due</h2><p>Secondo testo.</p></body></html>"
        val css = "p { margin: 0 } .nascosto { display: none }"
        val flow0 = xhtml.toByteArray()
        val all = flow0 + css.toByteArray()
        val fdst = "FDST".toByteArray() + MobiFixture.be32(12) + MobiFixture.be32(2) +
            MobiFixture.be32(0) + MobiFixture.be32(flow0.size) + MobiFixture.be32(flow0.size) + MobiFixture.be32(all.size)
        val r0 = MobiFixture.record0(version = 8, textRecords = 1, textLength = all.size, fdst = 2, exth = listOf(503 to "KF8".toByteArray()))
        val book = MobiParser.parse(write(MobiFixture.palmDb(listOf(r0, all, fdst))))
        assertEquals("KF8", book.title)
        assertEquals(listOf("Uno", "Due"), book.chapters.map { it.title })
        assertEquals(listOf("Uno", "Primo testo.", "Sotto", "Ancora uno."), book.chapters[0].paragraphs)
        assertEquals(listOf("Due", "Secondo testo."), book.chapters[1].paragraphs)
    }

    @Test
    fun parsesCombinedMobiKf8UsingKf8PartWithRelativeHuffOffset() {
        val mobi6 = "<html><body><p>Versione MOBI 6.</p></body></html>".toByteArray()
        val phrases = (0..256).map { ("w$it ".toByteArray()) to true }.toMutableList()
        phrases[200] = "<html><body><h1>".toByteArray() to true
        phrases[201] = "</h1><p>".toByteArray() to true
        phrases[202] = "</p></body></html>".toByteArray() to true
        val dict = listOf(MobiFixture.huffRecord(), MobiFixture.cdicRecord(phrases.subList(0, 256), 257, 8), MobiFixture.cdicRecord(phrases.subList(256, 257), 257, 8))
        val kf8Text = MobiFixture.huffEncode(listOf(200, 7, 201, 8, 9, 202))
        // record: 0 r0 MOBI6, 1 testo, 2 copertina, 3 BOUNDARY, 4 r0 KF8, 5 testo KF8, 6-8 HUFF/CDIC
        val r0 = MobiFixture.record0(
            textRecords = 1,
            firstImage = 2,
            exth = listOf(121 to MobiFixture.be32(4), 201 to MobiFixture.be32(0), 100 to "Autrice".toByteArray()),
        )
        val k0 = MobiFixture.record0(version = 8, compression = 17480, textRecords = 1, huffOffset = 2, huffCount = 3)
        val records = listOf(r0, mobi6, MobiFixture.JPEG, "BOUNDARY".toByteArray(), k0, kf8Text) + dict
        val book = MobiParser.parse(write(MobiFixture.palmDb(records)))
        assertEquals("Autrice", book.author)
        assertArrayEquals(MobiFixture.JPEG, book.coverImage)
        assertEquals(listOf("w7"), book.chapters.map { it.title })
        assertEquals(listOf("w7", "w8 w9"), book.chapters[0].paragraphs)
    }

    @Test
    fun combinedFileFallsBackToMobi6WhenKf8PartIsBroken() {
        val mobi6 = "<html><body><p>Versione MOBI 6.</p></body></html>".toByteArray()
        val r0 = MobiFixture.record0(textRecords = 1, exth = listOf(121 to MobiFixture.be32(3)))
        val k0 = MobiFixture.record0(version = 8, compression = 17480, textRecords = 1, huffOffset = 50, huffCount = 1)
        val records = listOf(r0, mobi6, "BOUNDARY".toByteArray(), k0, "x".toByteArray())
        val book = MobiParser.parse(write(MobiFixture.palmDb(records)))
        assertEquals(listOf("Versione MOBI 6."), book.chapters.single().paragraphs)
    }

    @Test
    fun encryptedMobiIsDrmProtected() {
        val r0 = MobiFixture.record0(encryption = 2)
        val file = write(MobiFixture.palmDb(listOf(r0, "<p>segreto</p>".toByteArray())))
        expectError(ParseError.DRM_PROTECTED) { MobiParser.parse(file) }
    }

    @Test
    fun badMagicIsCorrupt() {
        val r0 = MobiFixture.record0().also { it[16] = 'X'.code.toByte() }
        expectError(ParseError.CORRUPT) { MobiParser.parse(write(MobiFixture.palmDb(listOf(r0, "<p>x</p>".toByteArray())))) }
        expectError(ParseError.CORRUPT) { MobiParser.parse(write(ByteArray(200) { 'a'.code.toByte() })) }
    }
}
