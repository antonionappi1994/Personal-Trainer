package com.flashread.parser

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Legge un file di testo semplice, riconoscendo paragrafi e intestazioni di capitolo. */
object TxtParser {
    private val chapterHeading = Regex(
        "^(capitolo|chapter|parte|part|libro|book|prologo|prologue|epilogo|epilogue)\\b.{0,60}$",
        RegexOption.IGNORE_CASE,
    )

    fun parse(file: File, fallbackTitle: String): ParsedBook {
        val text = decode(file.readBytes()).replace("\r\n", "\n").replace('\r', '\n')
        val blocks = text.split(Regex("\\n[ \\t]*\\n+"))
        // Se non ci sono righe vuote, ogni riga è un paragrafo; altrimenti
        // le righe dentro un blocco sono testo a capo "rigido" da riunire.
        val paragraphs: List<String> = if (blocks.size < 3) {
            text.lines()
        } else {
            blocks.flatMap { block ->
                // Un'intestazione di capitolo sulla prima riga del blocco diventa un paragrafo a sé.
                val lines = block.trim().lines()
                if (lines.size > 1 && chapterHeading.matches(lines[0].trim())) {
                    listOf(lines[0], lines.drop(1).joinToString(" "))
                } else {
                    listOf(block)
                }
            }
        }.map(TextClean::normalize).filter { it.isNotEmpty() }

        val chapters = ArrayList<ParsedChapter>()
        var currentTitle = "Inizio"
        var current = ArrayList<String>()
        for (p in paragraphs) {
            if (chapterHeading.matches(p)) {
                if (current.isNotEmpty()) chapters += ParsedChapter(currentTitle, current)
                currentTitle = p
                current = ArrayList()
                current += p
            } else {
                current += p
            }
        }
        if (current.isNotEmpty()) chapters += ParsedChapter(currentTitle, current)
        if (chapters.isEmpty()) throw BookParseException("Il file di testo è vuoto.")
        return ParsedBook(fallbackTitle, null, chapters)
    }

    internal fun decode(bytes: ByteArray): String {
        val (data, offset) = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes to 3
        } else {
            bytes to 0
        }
        val buffer = ByteBuffer.wrap(data, offset, data.size - offset)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(buffer).toString()
        } catch (e: CharacterCodingException) {
            String(data, offset, data.size - offset, Charset.forName("windows-1252"))
        }
    }
}
