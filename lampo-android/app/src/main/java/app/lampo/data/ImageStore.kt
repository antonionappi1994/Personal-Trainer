package app.lampo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Immagini contenute nei libri, salvate una volta all'importazione:
 * `files/images/<idLibro>/<n>.img` (JPEG o PNG ridimensionati).
 */
class ImageStore(context: Context) {
    private val root = File(context.filesDir, "images")

    fun dir(bookId: String) = File(root, bookId)

    fun file(bookId: String, n: Int) = File(dir(bookId), "$n.img")

    fun delete(bookId: String) {
        dir(bookId).deleteRecursively()
    }

    /**
     * Decodifica, riduce (lato lungo ≤ [MAX_SIDE]) e salva l'immagine.
     * Restituisce false se il formato non è leggibile da Android.
     */
    fun save(bookId: String, n: Int, bytes: ByteArray): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return false
        val scaled = maxOf(bitmap.width, bitmap.height).let { side ->
            if (side <= MAX_SIDE) bitmap
            else Bitmap.createScaledBitmap(bitmap, bitmap.width * MAX_SIDE / side, bitmap.height * MAX_SIDE / side, true)
        }
        val out = file(bookId, n)
        out.parentFile?.mkdirs()
        out.outputStream().use {
            if (scaled.hasAlpha()) scaled.compress(Bitmap.CompressFormat.PNG, 100, it)
            else scaled.compress(Bitmap.CompressFormat.JPEG, 88, it)
        }
        true
    }.getOrDefault(false)

    /** Carica l'immagine ridotta per stare in [maxSide] pixel. */
    fun load(bookId: String, n: Int, maxSide: Int): Bitmap? = runCatching {
        val f = file(bookId, n)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    companion object {
        const val MAX_SIDE = 1600
    }
}
