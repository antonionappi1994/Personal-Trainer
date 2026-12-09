package app.lampo.parser

import android.graphics.Bitmap
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.roundToInt

/**
 * Estrae il testo di un PDF. Se il PDF ha un sommario (outline) i capitoli seguono le sue
 * voci, altrimenti ogni pagina è una voce dell'indice. Intestazioni e piè di pagina ripetuti
 * sono rimossi prima di ricomporre i paragrafi (vedi [PdfCleanup]).
 *
 * Le immagini disegnate su una pagina (anche dentro form XObject) seguono il testo della
 * pagina, ricodificate in JPEG (PNG se trasparenti). Si saltano le immagini piccole e quelle
 * che compaiono su molte pagine (loghi, sfondi).
 */
object PdfParser {

    private const val MIN_IMAGE_PX = 48
    private const val MAX_IMAGE_SIDE = 1600
    private const val JPEG_QUALITY = 85

    /** Un'immagine presente su almeno tante pagine è un logo o uno sfondo. */
    private const val REPEATED_IMAGE_PAGES = 3

    /** Estrae il testo e annota le immagini disegnate (operatore `Do`) sulla pagina. */
    private class Stripper : PDFTextStripper() {
        val pageImages = ArrayList<PDImageXObject>()
        private val seen = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())

        fun newPage() {
            pageImages.clear()
            seen.clear()
        }

        override fun processOperator(operator: Operator, operands: List<COSBase>) {
            if (operator.name == "Do") {
                try {
                    val name = operands.firstOrNull() as? COSName
                    val xobject = name?.let { resources?.getXObject(it) }
                    if (xobject is PDImageXObject && seen.add(xobject.cosObject)) pageImages += xobject
                } catch (e: Exception) {
                    // Risorsa illeggibile: si salta l'immagine, il testo resta.
                }
            }
            super.processOperator(operator, operands)
        }
    }

    fun parse(file: File, onProgress: (page: Int, total: Int) -> Unit): ParsedBook {
        val document = try {
            PDDocument.load(file, MemoryUsageSetting.setupMixed(48L * 1024 * 1024))
        } catch (e: InvalidPasswordException) {
            throw BookParseException(ParseError.PASSWORD_PROTECTED, cause = e)
        } catch (e: Exception) {
            throw BookParseException(ParseError.CORRUPT, cause = e)
        }
        document.use { doc ->
            if (doc.isEncrypted) doc.isAllSecurityToBeRemoved = true
            val info = doc.documentInformation
            val stripper = Stripper().apply {
                lineSeparator = "\n"
                paragraphStart = ""
                paragraphEnd = PdfPageLines.PARAGRAPH.toString()
                pageStart = ""
                pageEnd = ""
            }
            val total = doc.numberOfPages
            val pages = ArrayList<PdfPageLines>(total)
            val pageImages = ArrayList<List<PDImageXObject>>(total)
            for (page in 1..total) {
                onProgress(page, total)
                stripper.startPage = page
                stripper.endPage = page
                stripper.newPage()
                val raw = try {
                    stripper.getText(doc)
                } catch (e: Exception) {
                    ""
                }
                pages += PdfPageLines.from(raw)
                pageImages += ArrayList(stripper.pageImages)
            }
            val mask = PdfCleanup.keepMask(pages.map { it.lines })
            val paragraphs = pages.mapIndexed { i, p -> p.paragraphs(mask[i]) }
            // Solo il testo: le immagini sono aggiunte dopo.
            val words = paragraphs.sumOf { ps -> ps.sumOf { it.count { c -> c == ' ' } + 1 } }
            // (Quasi) nessun testo: PDF scansionato, l'app lo passerà all'OCR.
            if (words < 5 || words < total * 2) {
                throw BookParseException(ParseError.SCANNED_PDF)
            }
            val starts = try {
                outlineStarts(doc)
            } catch (e: Exception) {
                emptyList()
            }
            val images = InlineImages()
            val withImages = addImages(paragraphs, pageImages, images)
            val (chapters, imageList) = images.finish(PdfCleanup.buildChapters(withImages, starts))
            return ParsedBook(
                title = info?.title?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
                author = info?.author?.let(TextClean::normalize)?.takeIf { it.isNotEmpty() },
                chapters = chapters,
                images = imageList,
            )
        }
    }

    /** Aggiunge ai paragrafi di ogni pagina i segnaposto delle sue immagini, nell'ordine in cui sono disegnate. */
    private fun addImages(
        paragraphs: List<List<String>>,
        pageImages: List<List<PDImageXObject>>,
        images: InlineImages,
    ): List<List<String>> {
        // Le immagini sono identificate dallo stream sottostante (lo stesso oggetto su ogni pagina).
        val pagesOf = IdentityHashMap<COSBase, Int>()
        for (list in pageImages) for (image in list) pagesOf[image.cosObject] = (pagesOf[image.cosObject] ?: 0) + 1
        val encoded = IdentityHashMap<COSBase, ByteArray?>()
        return paragraphs.mapIndexed { i, ps ->
            val markers = pageImages[i].mapNotNull { image ->
                val key = image.cosObject
                when {
                    !images.hasRoom -> null
                    (pagesOf[key] ?: 0) >= REPEATED_IMAGE_PAGES -> null
                    image.width < MIN_IMAGE_PX || image.height < MIN_IMAGE_PX -> null
                    else -> images.add(if (encoded.containsKey(key)) encoded[key] else encode(image).also { encoded[key] = it })
                }
            }
            if (markers.isEmpty()) ps else ps + markers
        }
    }

    /** L'immagine ridotta a [MAX_IMAGE_SIDE] px sul lato lungo, in JPEG (PNG se ha una maschera). */
    private fun encode(image: PDImageXObject): ByteArray? {
        var bitmap: Bitmap? = null
        try {
            // Sottocampionamento già in decodifica per le immagini enormi (meno memoria).
            val subsampling = maxOf(1, maxOf(image.width, image.height) / MAX_IMAGE_SIDE)
            var bmp = (if (subsampling > 1) image.getImage(null, subsampling) else image.image) ?: return null
            bitmap = bmp
            val scale = MAX_IMAGE_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
            if (scale < 1f) {
                val w = maxOf(1, (bmp.width * scale).roundToInt())
                val h = maxOf(1, (bmp.height * scale).roundToInt())
                val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
                if (scaled !== bmp) {
                    bmp.recycle()
                    bmp = scaled
                    bitmap = scaled
                }
            }
            val cos = image.cosObject
            val transparent = cos.containsKey(COSName.SMASK) || cos.containsKey(COSName.MASK) || image.isStencil
            val out = ByteArrayOutputStream()
            val format = if (transparent) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            if (!bmp.compress(format, JPEG_QUALITY, out)) return null
            return out.toByteArray()
        } catch (e: Exception) {
            return null
        } catch (e: OutOfMemoryError) {
            return null
        } finally {
            bitmap?.recycle()
        }
    }

    /** Voci di primo e secondo livello del sommario → (pagina 0-based, titolo). */
    private fun outlineStarts(doc: PDDocument): List<Pair<Int, String>> {
        val outline = doc.documentCatalog?.documentOutline ?: return emptyList()
        val out = ArrayList<Pair<Int, String>>()
        fun add(item: PDOutlineItem) {
            val page = try {
                item.findDestinationPage(doc)
            } catch (e: Exception) {
                null
            } ?: return
            val index = doc.pages.indexOf(page)
            if (index >= 0) out += index to TextClean.normalize(item.title.orEmpty())
        }
        for (item in outline.children()) {
            add(item)
            for (child in item.children()) add(child)
        }
        return out
    }
}
