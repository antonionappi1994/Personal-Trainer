package com.flashread.data

import android.content.Context
import com.flashread.reader.BookText
import com.flashread.reader.Tokenizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Libreria dei libri importati (metadati in SharedPreferences, testo in file). */
class BookRepository(private val context: Context) {
    private val libraryPrefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val settingsPrefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _books = MutableStateFlow(sorted(loadBooks()))
    val books: StateFlow<List<Book>> = _books.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    fun get(id: String): Book? = _books.value.firstOrNull { it.id == id }

    fun textFile(id: String): File = File(File(context.filesDir, "books"), "$id.txt")

    suspend fun loadText(id: String): BookText = withContext(Dispatchers.IO) {
        Tokenizer.readCache(textFile(id))
    }

    fun upsert(book: Book) = mutate { list -> list.filterNot { it.id == book.id } + book }

    fun updatePosition(id: String, position: Int) = mutate { list ->
        list.map { if (it.id == id && it.position != position) it.copy(position = position) else it }
    }

    fun markOpened(id: String) = mutate { list ->
        list.map { if (it.id == id) it.copy(lastOpenedAt = System.currentTimeMillis()) else it }
    }

    fun delete(id: String) {
        mutate { list -> list.filterNot { it.id == id } }
        textFile(id).delete()
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        _settings.update(transform)
        val s = _settings.value
        settingsPrefs.edit()
            .putInt("wpm", s.wpm)
            .putInt("fontSize", s.fontSizeSp)
            .putBoolean("punctuationPause", s.punctuationPause)
            .putBoolean("highlightOrp", s.highlightOrp)
            .putBoolean("rampUp", s.rampUp)
            .putString("theme", s.theme.name)
            .apply()
    }

    @Synchronized
    private fun mutate(transform: (List<Book>) -> List<Book>) {
        val old = _books.value
        val new = sorted(transform(old))
        if (new == old) return
        _books.value = new
        saveBooks(new)
    }

    private fun sorted(list: List<Book>) = list.sortedByDescending { it.lastOpenedAt }

    private fun loadSettings(): ReaderSettings {
        val d = ReaderSettings()
        return ReaderSettings(
            wpm = settingsPrefs.getInt("wpm", d.wpm),
            fontSizeSp = settingsPrefs.getInt("fontSize", d.fontSizeSp),
            punctuationPause = settingsPrefs.getBoolean("punctuationPause", d.punctuationPause),
            highlightOrp = settingsPrefs.getBoolean("highlightOrp", d.highlightOrp),
            rampUp = settingsPrefs.getBoolean("rampUp", d.rampUp),
            theme = runCatching { ThemeMode.valueOf(settingsPrefs.getString("theme", null)!!) }.getOrDefault(d.theme),
        )
    }

    private fun loadBooks(): List<Book> {
        val json = libraryPrefs.getString("books", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Book(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    author = if (o.has("author")) o.getString("author") else null,
                    format = BookFormat.valueOf(o.getString("format")),
                    wordCount = o.getInt("wordCount"),
                    position = o.getInt("position"),
                    addedAt = o.getLong("addedAt"),
                    lastOpenedAt = o.getLong("lastOpenedAt"),
                )
            }.filter { textFile(it.id).exists() }
        }.getOrDefault(emptyList())
    }

    private fun saveBooks(list: List<Book>) {
        val arr = JSONArray()
        for (b in list) {
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("title", b.title)
                    .apply { b.author?.let { put("author", it) } }
                    .put("format", b.format.name)
                    .put("wordCount", b.wordCount)
                    .put("position", b.position)
                    .put("addedAt", b.addedAt)
                    .put("lastOpenedAt", b.lastOpenedAt)
            )
        }
        libraryPrefs.edit().putString("books", arr.toString()).apply()
    }
}
