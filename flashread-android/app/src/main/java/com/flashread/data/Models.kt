package com.flashread.data

enum class BookFormat(val label: String) { EPUB("EPUB"), PDF("PDF"), TXT("TXT") }

data class Book(
    val id: String,
    val title: String,
    val author: String?,
    val format: BookFormat,
    val wordCount: Int,
    val position: Int,
    val addedAt: Long,
    val lastOpenedAt: Long,
) {
    val progress: Float
        get() = if (wordCount <= 1) 0f else (position.toFloat() / (wordCount - 1)).coerceIn(0f, 1f)
}

enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Chiaro"), DARK("Scuro") }

data class ReaderSettings(
    val wpm: Int = 300,
    val fontSizeSp: Int = 44,
    val punctuationPause: Boolean = true,
    val highlightOrp: Boolean = true,
    val rampUp: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
) {
    companion object {
        const val MIN_WPM = 100
        const val MAX_WPM = 1000
        const val WPM_STEP = 25
    }
}
