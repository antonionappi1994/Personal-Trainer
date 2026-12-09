package app.lampo.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup manuale in un unico file .zip (libreria, testi, copertine, segnalibri, statistiche),
 * salvato dove l'utente sceglie: memoria del telefono, Google Drive, ecc.
 */
class BackupManager(
    private val context: Context,
    private val books: BookRepository,
    private val stats: StatsRepository,
) {
    fun export(uri: Uri): Int {
        val list = books.books.value
        val out = context.contentResolver.openOutputStream(uri) ?: error("cannot open")
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("lampo/backup.json"))
            val bookmarks = JSONArray()
            books.bookmarks.value.forEach {
                bookmarks.put(JSONObject().put("b", it.bookId).put("i", it.index).put("at", it.createdAt).put("s", it.snippet))
            }
            val root = JSONObject()
                .put("version", 1)
                .put("books", JSONArray(BookRepository.booksToJson(list)))
                .put("bookmarks", bookmarks)
                .put("stats", StatsRepository.toJson(stats.stats.value))
            zip.write(root.toString().toByteArray())
            zip.closeEntry()
            for (b in list) {
                val text = books.textFile(b.id)
                if (text.exists()) {
                    zip.putNextEntry(ZipEntry("lampo/books/${b.id}.txt"))
                    text.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                books.images.dir(b.id).listFiles()?.forEach { img ->
                    zip.putNextEntry(ZipEntry("lampo/images/${b.id}/${img.name}"))
                    img.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                val cover = books.covers.file(b.id)
                if (cover.exists()) {
                    zip.putNextEntry(ZipEntry("lampo/covers/${b.id}.jpg"))
                    cover.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        return list.size
    }

    /** Unisce il backup ai dati presenti; restituisce il numero di libri ripristinati. */
    fun import(uri: Uri): Int {
        var root: JSONObject? = null
        val idPattern = Regex("[0-9a-f]{6,64}")
        val input = context.contentResolver.openInputStream(uri) ?: error("cannot open")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                when {
                    name == "lampo/backup.json" -> root = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                    name.startsWith("lampo/books/") && name.endsWith(".txt") -> {
                        val id = name.removePrefix("lampo/books/").removeSuffix(".txt")
                        if (id.matches(idPattern)) {
                            books.booksDir().mkdirs()
                            books.textFile(id).outputStream().use { zip.copyTo(it) }
                        }
                    }
                    name.startsWith("lampo/images/") && name.endsWith(".img") -> {
                        val parts = name.removePrefix("lampo/images/").split("/")
                        val n = parts.getOrNull(1)?.removeSuffix(".img")?.toIntOrNull()
                        if (parts.size == 2 && parts[0].matches(idPattern) && n != null) {
                            val f = books.images.file(parts[0], n)
                            f.parentFile?.mkdirs()
                            f.outputStream().use { zip.copyTo(it) }
                        }
                    }
                    name.startsWith("lampo/covers/") && name.endsWith(".jpg") -> {
                        val id = name.removePrefix("lampo/covers/").removeSuffix(".jpg")
                        if (id.matches(idPattern)) {
                            books.covers.file(id).parentFile?.mkdirs()
                            books.covers.file(id).outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
            }
        }
        val data = root ?: error("not a Lampo backup")
        val imported = BookRepository.booksFromJson(data.getJSONArray("books").toString())
        var count = 0
        for (b in imported) {
            if (!books.textFile(b.id).exists()) continue
            val existing = books.get(b.id)
            if (existing == null || b.lastOpenedAt > existing.lastOpenedAt) books.upsert(b)
            count++
        }
        data.optJSONArray("bookmarks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                books.addBookmark(Bookmark(o.getString("b"), o.getInt("i"), o.getLong("at"), o.optString("s")))
            }
        }
        data.optJSONObject("stats")?.let { s ->
            val incoming = StatsRepository.fromJson(s)
            val current = stats.stats.value
            val days = current.days.toMutableMap()
            incoming.days.forEach { (d, st) ->
                val cur = days[d]
                if (cur == null || st.millis > cur.millis) days[d] = st
            }
            val tests = (current.tests + incoming.tests).distinctBy { it.at }.sortedBy { it.at }.takeLast(200)
            stats.replaceAll(Stats(days, tests, maxOf(current.booksFinished, incoming.booksFinished)))
        }
        books.covers.invalidateAll()
        return count
    }
}
