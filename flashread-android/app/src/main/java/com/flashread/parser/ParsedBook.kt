package com.flashread.parser

class ParsedChapter(val title: String, val paragraphs: List<String>)

class ParsedBook(
    val title: String?,
    val author: String?,
    val chapters: List<ParsedChapter>,
)

class BookParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal object TextClean {
    private val spaces = Regex("[\\s\\u00A0\\u2000-\\u200A\\u202F\\u205F\\u3000]+")
    private val invisible = Regex("[\\u00AD\\u200B-\\u200D\\u2060\\uFEFF]")

    fun normalize(s: String): String = s.replace(invisible, "").replace(spaces, " ").trim()
}
