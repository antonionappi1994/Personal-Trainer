package app.lampo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import app.lampo.LampoApplication
import app.lampo.data.Book
import app.lampo.ui.theme.Brand
import app.lampo.ui.theme.DisplayFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copertina del libro: l'immagine originale se c'è, altrimenti una copertina generata. */
@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(10.dp), titleSize: Int = 17) {
    val app = LocalContext.current.applicationContext as LampoApplication
    val version by app.books.covers.version.collectAsState()
    val image by produceState<ImageBitmap?>(null, book.id, version) {
        value = withContext(Dispatchers.IO) { app.books.covers.load(book.id)?.asImageBitmap() }
    }
    Box(modifier.clip(shape)) {
        val img = image
        if (img != null) {
            Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            GenerativeCover(book.title, book.author, Modifier.fillMaxSize(), titleSize)
        }
    }
}

/**
 * Copertina generata dal titolo: colore e motivo derivano in modo stabile dal titolo,
 * così ogni libro ha la sua "faccia" riconoscibile sullo scaffale.
 */
@Composable
fun GenerativeCover(title: String, author: String?, modifier: Modifier = Modifier, titleSize: Int = 17) {
    val hash = title.hashCode() xor (author?.hashCode() ?: 0)
    val bg = Brand.CoverPalette[Math.floorMod(hash, Brand.CoverPalette.size)]
    val pattern = Math.floorMod(hash ushr 8, 4)
    val ink = Brand.Paper
    Box(modifier.background(bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val line = Brand.Paper.copy(alpha = 0.16f)
            when (pattern) {
                0 -> { // archi concentrici attorno al punto di fissazione
                    val c = Offset(w * 0.4f, h * 0.32f)
                    for (i in 1..7) drawCircle(line, radius = w * 0.11f * i, center = c, style = Stroke(1.2.dp.toPx()))
                    drawCircle(Brand.Voltage, radius = w * 0.035f, center = c)
                }
                1 -> { // fasci diagonali
                    rotate(-24f, Offset(w / 2, h / 2)) {
                        for (i in -6..12) drawRect(line, topLeft = Offset(i * w * 0.16f, -h), size = Size(w * 0.05f, h * 3))
                    }
                    drawPath(boltPath(w * 0.55f, Offset(w * 0.42f, h * 0.06f)), Brand.Voltage.copy(alpha = 0.9f))
                }
                2 -> { // griglia di punti con un punto "acceso"
                    val step = w / 7f
                    val lit = Math.floorMod(hash, 20)
                    var k = 0
                    for (r in 1..4) for (c in 1..6) {
                        val on = k++ == lit
                        drawCircle(if (on) Brand.Voltage else line.copy(alpha = 0.35f), radius = if (on) step * 0.22f else step * 0.12f, center = Offset(c * step, r * step))
                    }
                }
                else -> { // guide di lettura
                    for (i in 0..5) {
                        val y = h * (0.1f + i * 0.085f)
                        drawRect(line, topLeft = Offset(w * 0.08f, y), size = Size(w * (0.3f + ((hash ushr i) and 7) / 14f), 2.dp.toPx()))
                    }
                    drawRect(Brand.Voltage, topLeft = Offset(w * 0.4f, h * 0.06f), size = Size(3.dp.toPx(), h * 0.48f))
                }
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(
                title,
                color = ink,
                fontFamily = DisplayFamily,
                fontWeight = FontWeight.Bold,
                fontSize = titleSize.sp,
                lineHeight = (titleSize * 1.08).sp,
                letterSpacing = (-0.3).sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (!author.isNullOrBlank()) {
                Text(author, color = ink.copy(alpha = 0.72f), fontSize = (titleSize * 0.62).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

fun coverHeight(width: Dp): Dp = width * 1.5f
