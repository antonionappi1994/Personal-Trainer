package app.lampo.parser

import java.util.Collections
import java.util.IdentityHashMap

/**
 * Raccoglie le immagini nel testo mentre un parser legge il libro.
 *
 * Il parser chiede un segnaposto con [add] e lo mette fra i paragrafi; alla fine [finish]
 * rinumera i segnaposto nell'ordine di lettura (0, 1, 2...), toglie le immagini scartate
 * e la copertina ripetuta all'inizio del libro, e restituisce le immagini corrispondenti.
 * Le stesse regole valgono per tutti i formati: tra [MIN_BYTES] e [MAX_BYTES], solo formati
 * che Android sa decodificare, al massimo [MAX_IMAGES] per libro e [MAX_TOTAL_BYTES] in tutto
 * (un'immagine ripetuta conta una volta sola).
 */
internal class InlineImages(private val cover: ByteArray? = null) {

    private val images = ArrayList<ByteArray>()
    private val cache = HashMap<Any, ByteArray?>()
    private val counted = Collections.newSetFromMap(IdentityHashMap<ByteArray, Boolean>())
    private var totalBytes = 0L

    /** Si possono ancora aggiungere immagini (il limite non è stato raggiunto). */
    val hasRoom: Boolean get() = images.size < MAX_IMAGES

    /** Segnaposto provvisorio per [bytes], o null se l'immagine va saltata. */
    fun add(bytes: ByteArray?): String? {
        if (bytes == null || !hasRoom || !acceptable(bytes)) return null
        if (bytes !in counted) {
            if (totalBytes + bytes.size > MAX_TOTAL_BYTES) return null
            totalBytes += bytes.size
            counted += bytes
        }
        images += bytes
        return imageMarker(images.size - 1)
    }

    /**
     * Come [add], ma i byte sono letti con [load] una volta sola per [key] (stesso file dello
     * zip, stesso record...): un'immagine ripetuta nel testo compare ogni volta, senza
     * occupare altra memoria.
     */
    fun add(key: Any, load: () -> ByteArray?): String? {
        if (!hasRoom) return null
        if (cache.containsKey(key)) return add(cache[key])
        // Budget esaurito: inutile leggere altre immagini nuove.
        if (totalBytes + MIN_BYTES > MAX_TOTAL_BYTES) return null
        val loaded = try {
            load()?.takeIf(::acceptable)
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
        val marker = add(loaded)
        // Un'immagine scartata non resta in memoria.
        cache[key] = if (marker != null) loaded else null
        return marker
    }

    /**
     * Rinumera i segnaposto di [chapters] nell'ordine di lettura e restituisce i capitoli con
     * le immagini corrispondenti. I capitoli rimasti senza paragrafi sono tolti.
     */
    fun finish(chapters: List<ParsedChapter>): Pair<List<ParsedChapter>, List<ByteArray>> {
        val out = ArrayList<ByteArray>()
        val result = ArrayList<ParsedChapter>(chapters.size)
        var position = 0
        chapters.forEachIndexed { ci, chapter ->
            val ps = ArrayList<String>(chapter.paragraphs.size)
            for (p in chapter.paragraphs) {
                val atStart = ci == 0 || position < COVER_WINDOW
                position++
                val idx = imageIndex(p)
                if (idx == null) {
                    ps += p
                    continue
                }
                val bytes = images.getOrNull(idx) ?: continue
                // La pagina di copertina di EPUB/MOBI: la copertina è già mostrata a parte.
                if (atStart && cover != null && bytes.contentEquals(cover)) continue
                ps += imageMarker(out.size)
                out += bytes
            }
            if (ps.isNotEmpty()) result += ParsedChapter(chapter.title, ps)
        }
        return result to out
    }

    companion object {
        const val MIN_BYTES = 200
        const val MAX_BYTES = 8 * 1024 * 1024
        const val MAX_IMAGES = 400
        const val MAX_TOTAL_BYTES = 96L * 1024 * 1024

        /** Paragrafi iniziali del libro in cui si cerca la copertina ripetuta. */
        private const val COVER_WINDOW = 10

        fun acceptable(bytes: ByteArray): Boolean =
            bytes.size in MIN_BYTES..MAX_BYTES && isSupportedImage(bytes)

        /** JPEG, PNG, GIF, BMP o WebP (riconosciuti dai primi byte). */
        fun isSupportedImage(b: ByteArray): Boolean {
            if (b.size < 12) return false
            fun at(i: Int, s: String) = s.indices.all { b[i + it] == s[it].code.toByte() }
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            return (b0 == 0xFF && b1 == 0xD8) ||
                (b0 == 0x89 && at(1, "PNG")) ||
                at(0, "GIF8") ||
                at(0, "BM") ||
                (at(0, "RIFF") && at(8, "WEBP"))
        }
    }
}
