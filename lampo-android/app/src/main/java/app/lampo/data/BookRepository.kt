package app.lampo.data

import android.content.Context
import app.lampo.reader.BookText
import app.lampo.reader.Tokenizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Libreria dei libri importati: metadati e segnalibri in SharedPreferences, testo e copertine in file. */
class BookRepository(private val context: Context) {
    private val libraryPrefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val _books = MutableStateFlow(loadBooks())
    val books: StateFlow<List<Book>> = _books.asStateFlow()

    private val _bookmarks = MutableStateFlow(loadBookmarks())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    val covers = CoverStore(context)
    val images = ImageStore(context)

    fun get(id: String): Book? = _books.value.firstOrNull { it.id == id }

    fun booksDir(): File = File(context.filesDir, "books")

    fun textFile(id: String): File = File(booksDir(), "$id.txt")

    suspend fun loadText(id: String): BookText = withContext(Dispatchers.IO) {
        Tokenizer.readCache(textFile(id))
    }

    fun upsert(book: Book) = mutate { list -> list.filterNot { it.id == book.id } + book }

    fun updatePosition(id: String, position: Int) = mutate { list ->
        list.map { if (it.id == id && it.position != position) it.copy(position = position) else it }
    }

    /** Segna il libro come finito; restituisce true solo la prima volta. */
    fun markFinished(id: String): Boolean {
        val book = get(id) ?: return false
        if (book.finishedAt != null) return false
        mutate { list -> list.map { if (it.id == id) it.copy(finishedAt = System.currentTimeMillis()) else it } }
        return true
    }

    fun markOpened(id: String) = mutate { list ->
        list.map { if (it.id == id) it.copy(lastOpenedAt = System.currentTimeMillis()) else it }
    }

    fun delete(id: String) {
        mutate { list -> list.filterNot { it.id == id } }
        mutateBookmarks { list -> list.filterNot { it.bookId == id } }
        textFile(id).delete()
        covers.delete(id)
        images.delete(id)
    }

    fun bookmarksFor(id: String): List<Bookmark> =
        _bookmarks.value.filter { it.bookId == id }.sortedBy { it.index }

    fun addBookmark(bookmark: Bookmark) = mutateBookmarks { list ->
        list.filterNot { it.bookId == bookmark.bookId && it.index == bookmark.index } + bookmark
    }

    fun removeBookmark(bookId: String, index: Int) = mutateBookmarks { list ->
        list.filterNot { it.bookId == bookId && it.index == index }
    }

    /** Ricarica tutto dal disco (dopo il ripristino di un backup). */
    fun reload() {
        _books.value = loadBooks()
        _bookmarks.value = loadBookmarks()
    }

    @Synchronized
    private fun mutate(transform: (List<Book>) -> List<Book>) {
        val old = _books.value
        val new = transform(old)
        if (new == old) return
        _books.value = new
        libraryPrefs.edit().putString("books", booksToJson(new)).apply()
    }

    @Synchronized
    private fun mutateBookmarks(transform: (List<Bookmark>) -> List<Bookmark>) {
        val new = transform(_bookmarks.value)
        _bookmarks.value = new
        val arr = JSONArray()
        new.forEach {
            arr.put(JSONObject().put("b", it.bookId).put("i", it.index).put("at", it.createdAt).put("s", it.snippet))
        }
        libraryPrefs.edit().putString("bookmarks", arr.toString()).apply()
    }

    private fun loadBookmarks(): List<Bookmark> = runCatching {
        val arr = JSONArray(libraryPrefs.getString("bookmarks", null) ?: return emptyList())
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Bookmark(o.getString("b"), o.getInt("i"), o.getLong("at"), o.optString("s"))
        }
    }.getOrDefault(emptyList())

    private fun loadBooks(): List<Book> {
        val json = libraryPrefs.getString("books", null) ?: return emptyList()
        return runCatching { booksFromJson(json) }.getOrDefault(emptyList()).filter { textFile(it.id).exists() }
    }

    companion object {
        fun booksToJson(list: List<Book>): String {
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
                        .apply { b.sourceUrl?.let { put("url", it) } }
                        .apply { b.finishedAt?.let { put("finishedAt", it) } }
                )
            }
            return arr.toString()
        }

        fun booksFromJson(json: String): List<Book> {
            val arr = JSONArray(json)
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val format = BookFormat.entries.firstOrNull { it.name == o.getString("format") } ?: return@mapNotNull null
                Book(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    author = if (o.has("author")) o.getString("author") else null,
                    format = format,
                    wordCount = o.getInt("wordCount"),
                    position = o.getInt("position"),
                    addedAt = o.getLong("addedAt"),
                    lastOpenedAt = o.getLong("lastOpenedAt"),
                    sourceUrl = if (o.has("url")) o.getString("url") else null,
                    finishedAt = if (o.has("finishedAt")) o.getLong("finishedAt") else null,
                )
            }
        }
    }
}
