package app.lampo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Copertine dei libri, ridimensionate e salvate come JPEG. */
class CoverStore(context: Context) {
    private val dir = File(context.filesDir, "covers")
    private val cache = LruCache<String, Bitmap>(24)

    /** Cambia ogni volta che una copertina viene salvata o rimossa (per aggiornare l'interfaccia). */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun file(id: String) = File(dir, "$id.jpg")

    fun has(id: String) = file(id).exists()

    fun saveImage(id: String, bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (bounds.outHeight / (sample * 2) >= MAX_HEIGHT) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return false
        // Le "copertine" troppo larghe (banner, loghi) non sono copertine.
        if (bitmap.width > bitmap.height * 1.4f) return false
        return save(id, bitmap)
    }

    /** Usa la prima pagina del PDF come copertina. */
    fun savePdfFirstPage(id: String, pdf: File): Boolean = runCatching {
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                if (renderer.pageCount == 0) return false
                renderer.openPage(0).use { page ->
                    val scale = MAX_HEIGHT.toFloat() / page.height
                    val w = (page.width * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(w, MAX_HEIGHT, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    save(id, bitmap)
                }
            }
        }
    }.getOrDefault(false)

    fun load(id: String): Bitmap? {
        cache.get(id)?.let { return it }
        val f = file(id)
        if (!f.exists()) return null
        val bmp = BitmapFactory.decodeFile(f.absolutePath) ?: return null
        cache.put(id, bmp)
        return bmp
    }

    fun delete(id: String) {
        file(id).delete()
        cache.remove(id)
        _version.value++
    }

    fun invalidateAll() {
        cache.evictAll()
        _version.value++
    }

    private fun save(id: String, bitmap: Bitmap): Boolean {
        dir.mkdirs()
        val scaled = if (bitmap.height > MAX_HEIGHT) {
            Bitmap.createScaledBitmap(bitmap, bitmap.width * MAX_HEIGHT / bitmap.height, MAX_HEIGHT, true)
        } else bitmap
        file(id).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        cache.remove(id)
        _version.value++
        return true
    }

    companion object {
        const val MAX_HEIGHT = 720
    }
}
