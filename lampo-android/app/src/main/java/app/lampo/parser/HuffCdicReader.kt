package app.lampo.parser

/**
 * Decompressore HUFF/CDIC dei file MOBI (porting di `huffcdic.py` di Calibre).
 *
 * [records] sono i record indicati dall'header MOBI: il primo è "HUFF", i successivi "CDIC".
 */
internal class HuffCdicReader(records: List<ByteArray>) {

    private class Dict1Entry(val codeLen: Int, val term: Boolean, val maxCode: Long)

    private class Phrase(var data: ByteArray, var decoded: Boolean)

    private val dict1: Array<Dict1Entry>
    private val minCode = LongArray(33)
    private val maxCode = LongArray(33)
    private val dictionary = ArrayList<Phrase?>()

    init {
        require(records.isNotEmpty()) { "missing HUFF record" }
        val huff = records[0]
        if (huff.size < 24 || !huff.startsWith("HUFF") || u32(huff, 4) != 0x18L) {
            throw BookParseException(ParseError.CORRUPT, "invalid HUFF header")
        }
        val off1 = u32(huff, 8).toInt()
        val off2 = u32(huff, 12).toInt()
        if (off1 < 0 || off1 + 256 * 4 > huff.size || off2 < 0 || off2 + 64 * 4 > huff.size) {
            throw BookParseException(ParseError.CORRUPT, "invalid HUFF tables")
        }
        dict1 = Array(256) { i ->
            val v = u32(huff, off1 + i * 4)
            val codeLen = (v and 0x1F).toInt()
            val term = (v and 0x80) != 0L
            if (codeLen == 0 || (codeLen <= 8 && !term)) {
                throw BookParseException(ParseError.CORRUPT, "invalid HUFF code table")
            }
            val max = (((v ushr 8) + 1) shl (32 - codeLen)) - 1
            Dict1Entry(codeLen, term, max)
        }
        // dict2: 32 coppie (mincode, maxcode) per lunghezze di codice 1..32.
        minCode[0] = 0
        maxCode[0] = (1L shl 32) - 1
        for (codeLen in 1..32) {
            val min = u32(huff, off2 + (codeLen - 1) * 8)
            val max = u32(huff, off2 + (codeLen - 1) * 8 + 4)
            minCode[codeLen] = min shl (32 - codeLen)
            maxCode[codeLen] = ((max + 1) shl (32 - codeLen)) - 1
        }
        for (i in 1 until records.size) loadCdic(records[i])
    }

    private fun loadCdic(cdic: ByteArray) {
        if (cdic.size < 16 || !cdic.startsWith("CDIC") || u32(cdic, 4) != 0x10L) {
            throw BookParseException(ParseError.CORRUPT, "invalid CDIC header")
        }
        val phrases = u32(cdic, 8)
        val bits = u32(cdic, 12).toInt()
        val n = minOf(1L shl bits, phrases - dictionary.size).toInt()
        for (i in 0 until n) {
            val off = u16(cdic, 16 + i * 2)
            val blen = u16(cdic, 16 + off)
            val start = 18 + off
            val end = minOf(start + (blen and 0x7FFF), cdic.size)
            dictionary += Phrase(cdic.copyOfRange(start, end), (blen and 0x8000) != 0)
        }
    }

    fun unpack(input: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(input.size * 3)
        unpackInto(input, out, 0)
        return out.toByteArray()
    }

    private fun unpackInto(input: ByteArray, out: java.io.ByteArrayOutputStream, depth: Int) {
        if (depth > 64) throw BookParseException(ParseError.CORRUPT, "HUFF recursion too deep")
        var bitsLeft = input.size.toLong() * 8
        val data = input.copyOf(input.size + 8)
        var pos = 0
        var x = u64(data, pos)
        var n = 32
        while (true) {
            if (n <= 0) {
                pos += 4
                x = u64(data, pos)
                n += 32
            }
            val code = (x ushr n) and 0xFFFFFFFFL
            val entry = dict1[(code ushr 24).toInt()]
            var codeLen = entry.codeLen
            var max = entry.maxCode
            if (!entry.term) {
                while (codeLen < 32 && code < minCode[codeLen]) codeLen++
                max = maxCode[codeLen]
            }
            n -= codeLen
            bitsLeft -= codeLen
            if (bitsLeft < 0) break
            val r = ((max - code) ushr (32 - codeLen)).toInt()
            if (r < 0 || r >= dictionary.size) throw BookParseException(ParseError.CORRUPT, "HUFF index out of range")
            val phrase = dictionary[r] ?: throw BookParseException(ParseError.CORRUPT, "recursive HUFF phrase")
            if (!phrase.decoded) {
                // Come in Calibre: la frase viene decompressa una sola volta e messa in cache.
                dictionary[r] = null
                val sub = java.io.ByteArrayOutputStream(phrase.data.size * 2)
                unpackInto(phrase.data, sub, depth + 1)
                phrase.data = sub.toByteArray()
                phrase.decoded = true
                dictionary[r] = phrase
            }
            out.write(phrase.data)
        }
    }

    private companion object {
        fun ByteArray.startsWith(magic: String): Boolean =
            size >= magic.length && magic.indices.all { this[it] == magic[it].code.toByte() }

        fun u16(b: ByteArray, off: Int): Int {
            if (off < 0 || off + 2 > b.size) throw BookParseException(ParseError.CORRUPT, "truncated CDIC")
            return ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)
        }

        fun u32(b: ByteArray, off: Int): Long {
            if (off < 0 || off + 4 > b.size) throw BookParseException(ParseError.CORRUPT, "truncated HUFF/CDIC")
            return ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
                ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)
        }

        /** Legge 8 byte big-endian come intero senza segno (contenuto in un Long: bit alto incluso). */
        fun u64(b: ByteArray, off: Int): Long {
            var v = 0L
            for (i in 0 until 8) {
                val idx = off + i
                v = (v shl 8) or (if (idx < b.size) (b[idx].toLong() and 0xFF) else 0L)
            }
            return v
        }
    }
}
