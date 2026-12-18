package app.lampo.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lampo.reader.Rsvp
import app.lampo.ui.theme.LampoTheme
import kotlin.math.max
import kotlin.math.roundToInt

/** Posizione orizzontale (frazione della larghezza) della lettera di fissazione. */
const val PIVOT_ANCHOR = 0.4f

/**
 * La parola (o il gruppo di parole) in lettura.
 *
 * - Parola singola: la lettera di fissazione resta sempre sotto le tacche, a [PIVOT_ANCHOR].
 * - [centered] (gruppi di parole): il gruppo è sempre centrato e le tacche stanno sempre al
 *   centro, anche quando il gruppo contiene una sola parola; nessuna lettera evidenziata.
 * - [leading]/[trailing]: parole vicine, più tenui, accanto a quella centrale.
 */
@Composable
fun WordDisplay(
    text: String,
    fontSizeSp: Int,
    fontFamily: FontFamily,
    highlight: Boolean,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    centered: Boolean = false,
    leading: String = "",
    trailing: String = "",
) {
    val colors = LampoTheme.colors
    val anchor = if (centered) 0.5f else PIVOT_ANCHOR
    val pivot = if (!centered && text.isNotEmpty()) Rsvp.orpIndex(text).coerceIn(0, text.length - 1) else -1
    val before = if (pivot >= 0) text.substring(0, pivot) else text
    val center = if (pivot >= 0) text.substring(pivot, pivot + 1) else ""
    val after = if (pivot >= 0) text.substring(pivot + 1) else ""
    val baseStyle = TextStyle(fontFamily = fontFamily, fontSize = fontSizeSp.sp)
    val measurer = rememberTextMeasurer()
    val textColor = MaterialTheme.colorScheme.onBackground
    val neighborColor = textColor.copy(alpha = 0.32f)
    val pivotColor = if (highlight) colors.pivot else textColor
    val tickColor = if (highlight) colors.pivot else colors.guide
    val glowAlpha by animateFloatAsState(if (playing) 1f else 0.45f, tween(400), label = "glow")
    val hasNeighbors = leading.isNotEmpty() || trailing.isNotEmpty()

    Column(
        modifier
            .fillMaxWidth()
            .semantics { contentDescription = text }
            .drawBehind {
                if (colors.glow.alpha > 0f) {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(colors.glow.copy(alpha = colors.glow.alpha * glowAlpha), Color.Transparent),
                            center = Offset(size.width * anchor, size.height / 2),
                            radius = size.height * 1.6f,
                        ),
                        radius = size.height * 1.6f,
                        center = Offset(size.width * anchor, size.height / 2),
                    )
                }
            },
    ) {
        Guide(colors.guide, tickColor, anchor, top = true)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Rimpicciolisce solo le parole che altrimenti uscirebbero dallo schermo,
        // mantenendo ferma la lettera di fissazione (o il centro del gruppo).
        val widthPx = constraints.maxWidth.toFloat()
        val margin = with(LocalDensity.current) { 12.dp.toPx() }
        val style = remember(text, fontSizeSp, fontFamily, widthPx, centered) {
            fun w(t: String) = if (t.isEmpty()) 0f else measurer.measure(t, baseStyle, softWrap = false, maxLines = 1).size.width.toFloat()
            val scale = if (pivot >= 0) {
                val half = w(center) / 2f
                val left = w(before) + half
                val right = w(after) + half
                minOf(1f, (widthPx * anchor - margin) / left.coerceAtLeast(1f), (widthPx * (1 - anchor) - margin) / right.coerceAtLeast(1f))
            } else {
                minOf(1f, (widthPx - 2 * margin) / w(text).coerceAtLeast(1f))
            }
            baseStyle.copy(fontSize = (fontSizeSp * scale.coerceAtLeast(0.3f)).sp)
        }
        val fade = if (hasNeighbors) {
            Modifier
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    // Le parole vicine sfumano verso i bordi.
                    drawRect(
                        Brush.horizontalGradient(0f to Color.Transparent, 0.1f to Color.Black, 0.9f to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                }
        } else Modifier
        Layout(
            content = {
                Text(before, style = style, color = textColor, maxLines = 1, softWrap = false)
                Text(center, style = style, color = pivotColor, maxLines = 1, softWrap = false)
                Text(after, style = style, color = textColor, maxLines = 1, softWrap = false)
                Text(if (leading.isEmpty()) "" else "$leading ", style = style, color = neighborColor, maxLines = 1, softWrap = false)
                Text(if (trailing.isEmpty()) "" else " $trailing", style = style, color = neighborColor, maxLines = 1, softWrap = false)
            },
            modifier = Modifier.fillMaxWidth().clipToBounds().then(fade).padding(vertical = 10.dp),
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(Constraints()) }
            val width = constraints.maxWidth
            val height = max(placeables.maxOf { it.height }, 1)
            val anchorX = (width * anchor).roundToInt()
            val startX = if (pivot >= 0) anchorX - placeables[1].width / 2 - placeables[0].width else anchorX - placeables[0].width / 2
            val endX = startX + placeables[0].width + placeables[1].width + placeables[2].width
            layout(width, height) {
                placeables[0].place(startX, 0)
                placeables[1].place(startX + placeables[0].width, 0)
                placeables[2].place(startX + placeables[0].width + placeables[1].width, 0)
                placeables[3].place(startX - placeables[3].width, 0)
                placeables[4].place(endX, 0)
            }
        }
        }
        Guide(colors.guide, tickColor, anchor, top = false)
    }
}

@Composable
private fun Guide(lineColor: Color, tickColor: Color, anchor: Float, top: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val y = if (top) 2.dp.toPx() else size.height - 2.dp.toPx()
        val x = size.width * anchor
        // Linea che sfuma verso i bordi.
        drawLine(
            Brush.horizontalGradient(
                0f to Color.Transparent, 0.12f to lineColor, 0.88f to lineColor, 1f to Color.Transparent,
            ),
            Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
        )
        val tickEnd = if (top) size.height else 0f
        drawLine(tickColor, Offset(x, y), Offset(x, tickEnd), 3.dp.toPx(), cap = StrokeCap.Round)
    }
}
