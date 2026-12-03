package app.lampo.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.lampo.parser.BookParseException
import app.lampo.parser.ParseError
import app.lampo.parser.ParsedBook
import app.lampo.parser.ParsedChapter
import app.lampo.parser.pageTitle
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

/** Riconoscimento del testo (OCR) per i PDF scansionati, interamente sul dispositivo. */
object PdfOcr {
    private const val TARGET_WIDTH = 1600
    private val hyphenBreak = Regex("(\\p{L})-\\s*\\n\\s*(\\p{Ll})")
    private val spaces = Regex("\\s+")

    fun recognize(file: File, onProgress: (page: Int, total: Int) -> Unit, checkCancelled: () -> Unit): ParsedBook {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val total = renderer.pageCount
                    val chapters = ArrayList<ParsedChapter>()
                    var words = 0
                    for (i in 0 until total) {
                        checkCancelled()
                        onProgress(i + 1, total)
                        val bitmap = renderer.openPage(i).use { page ->
                            val scale = TARGET_WIDTH.toFloat() / page.width
                            val bmp = Bitmap.createBitmap(TARGET_WIDTH, (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            bmp
                        }
                        val result = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
                        bitmap.recycle()
                        val paragraphs = result.textBlocks
                            .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
                            .map { block -> block.text.replace(hyphenBreak, "$1$2").replace(spaces, " ").trim() }
                            .filter { it.length > 1 && !it.matches(Regex("[-–—\\s]*\\d{1,4}[-–—\\s]*")) }
                        if (paragraphs.isNotEmpty()) {
                            words += paragraphs.sumOf { it.split(' ').size }
                            chapters += ParsedChapter(pageTitle(i + 1), paragraphs)
                        }
                    }
                    if (words < 5) throw BookParseException(ParseError.NO_TEXT)
                    return ParsedBook(null, null, chapters)
                }
            }
        } finally {
            recognizer.close()
        }
    }
}
