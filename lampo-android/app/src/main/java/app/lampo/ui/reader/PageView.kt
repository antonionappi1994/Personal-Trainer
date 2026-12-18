package app.lampo.ui.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import app.lampo.R
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.isActive
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lampo.data.ReaderSettings
import app.lampo.reader.BookText
import app.lampo.ui.components.chapterLabel
import app.lampo.ui.theme.readerFontFamily

/** Elemento della lettura normale: titolo di capitolo (negativo) o paragrafo. */
private fun entries(text: BookText): IntArray {
    val out = ArrayList<Int>(text.paragraphStarts.size + text.chapters.size)
    var c = 0
    for (p in text.paragraphStarts.indices) {
        val start = text.paragraphStarts[p]
        while (c < text.chapters.size && text.chapters[c].startIndex <= start) {
            if (text.chapters[c].title.isNotBlank() || c > 0) out += -(c + 1)
            c++
        }
        out += p
    }
    return out.toIntArray()
}

class PageModel(val text: BookText) {
    val items: IntArray = entries(text)
    fun itemOfParagraph(p: Int): Int = items.indexOfFirst { it == p }.coerceAtLeast(0)
    /** Primo indice di parola visibile, dato il primo elemento visibile della lista. */
    fun wordAtItem(item: Int): Int {
        for (k in item until items.size) {
            val v = items[k]
            if (v >= 0) return text.paragraphStarts[v]
        }
        return 0
    }
}

@Composable
fun rememberPageState(model: PageModel, index: Int): LazyListState =
    rememberLazyListState(initialFirstVisibleItemIndex = model.itemOfParagraph(model.text.paragraphAt(index)))

/** Lettura tradizionale, sincronizzata con la posizione della lettura flash. */
@Composable
fun PageArea(
    model: PageModel,
    index: Int,
    settings: ReaderSettings,
    listState: LazyListState,
    onWordTap: (Int) -> Unit,
    loadImage: suspend (n: Int, maxSide: Int) -> android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
    /** Modalità guidata: il testo segue la parola evidenziata. */
    guided: Boolean = false,
    playing: Boolean = false,
    /** Durata della parola [index] nella lettura guidata. */
    wordDurationMs: (Int) -> Long = { 0L },
    /** Scorrimento automatico (modalità Pagina) alla velocità [scrollWpm]. */
    autoScroll: Boolean = false,
    scrollWpm: Int = 0,
    /** Il lettore ha toccato il testo (per mettere in pausa). */
    onTouch: () -> Unit = {},
    /** Lo scorrimento automatico è arrivato alla fine. */
    onScrollEnd: () -> Unit = {},
) {
    val text = model.text
    val family = readerFontFamily(settings.font)
    val bodySize = (settings.fontSizeSp * 0.42f).coerceIn(16f, 30f)
    // Posizione delle parole nei paragrafi disegnati, per seguire la parola evidenziata.
    val geometry = remember(model) { HashMap<Int, ParagraphGeometry>() }
    var touching by remember { mutableStateOf(false) }
    val touch by rememberUpdatedState(onTouch)
    val speed by rememberUpdatedState(scrollWpm)
    val end by rememberUpdatedState(onScrollEnd)

    // Scorrimento automatico a velocità costante in parole al minuto: i pixel per parola
    // si ricavano dai paragrafi visibili, così il ritmo resta uguale con caratteri diversi.
    LaunchedEffect(autoScroll, listState, model) {
        if (!autoScroll) return@LaunchedEffect
        var last = 0L
        while (isActive) {
            val t = withFrameNanos { it }
            val dt = if (last == 0L) 0f else ((t - last) / 1_000_000_000f).coerceAtMost(0.1f)
            last = t
            if (touching || dt == 0f) continue
            val ppw = pixelsPerWord(model, listState) ?: continue
            val px = speed / 60f * ppw * dt
            val consumed = listState.scrollBy(px)
            if (consumed < px * 0.5f && !listState.canScrollForward) {
                end()
                break
            }
        }
    }

    // Lettura guidata: la riga della parola resta all'altezza di lettura (un terzo dello
    // schermo); lo scorrimento è continuo e dura quanto la parola.
    LaunchedEffect(guided, index, playing, model) {
        if (!guided || index !in 0 until text.size) return@LaunchedEffect
        val p = text.paragraphAt(index)
        val item = model.itemOfParagraph(p)
        val info = listState.layoutInfo
        val target = info.viewportSize.height * READING_LINE
        val visible = info.visibleItemsInfo.firstOrNull { it.index == item }
        if (visible == null) {
            listState.scrollToItem(item, -target.toInt())
            return@LaunchedEffect
        }
        if (!playing) return@LaunchedEffect
        val top = visible.offset - info.viewportStartOffset
        val y = top + (geometry[p]?.yOf(index - text.paragraphStarts[p]) ?: visible.size / 2f)
        val delta = y - target
        if (kotlin.math.abs(delta) < 0.5f) return@LaunchedEffect
        listState.animateScrollBy(delta, tween(wordDurationMs(index).toInt().coerceIn(16, 4000), easing = LinearEasing))
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .then(if (guided) Modifier.fadingEdges() else Modifier)
            .pointerInput(Unit) {
                // Osserva i tocchi senza consumarli: in pausa lo scorrimento mentre il dito è giù.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val down = e.changes.any { it.pressed }
                        if (down && !touching) touch()
                        touching = down
                    }
                }
            },
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 120.dp),
    ) {
        items(model.items.size, key = { model.items[it] }) { k ->
            val v = model.items[k]
            if (v < 0) {
                val c = -v - 1
                Text(
                    chapterLabel(text.chapters[c].title, c),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 28.dp, bottom = 12.dp).widthIn(max = 720.dp),
                )
            } else {
                val start = text.paragraphStarts[v]
                val image = if (text.paragraphEnd(v) - start == 1) text.imageAt(start) else null
                if (image != null) {
                    PageImage(image, start, index == start, loadImage, onWordTap)
                } else {
                    Paragraph(text, v, index, family, bodySize, onWordTap) { geometry[v] = it }
                }
            }
        }
    }
}

@Composable
private fun Paragraph(
    text: BookText,
    p: Int,
    index: Int,
    family: androidx.compose.ui.text.font.FontFamily,
    size: Float,
    onWordTap: (Int) -> Unit,
    onGeometry: (ParagraphGeometry) -> Unit,
) {
    val start = text.paragraphStarts[p]
    val end = text.paragraphEnd(p)
    val current = index in start until end
    val highlight = SpanStyle(
        background = MaterialTheme.colorScheme.primaryContainer,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    // Posizione di inizio di ogni parola nella stringa del paragrafo.
    val (annotated, offsets) = remember(text, p, if (current) index else -1, highlight) {
        val offs = IntArray(end - start)
        val s = buildAnnotatedString {
            for (i in start until end) {
                if (i > start) append(' ')
                offs[i - start] = length
                if (i == index) withStyle(highlight) { append(text.words[i]) } else append(text.words[i])
            }
        }
        s to offs
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val tap by rememberUpdatedState(onWordTap)
    Text(
        annotated,
        fontFamily = family,
        fontSize = size.sp,
        lineHeight = (size * 1.62f).sp,
        color = MaterialTheme.colorScheme.onBackground,
        onTextLayout = { layout = it; onGeometry(ParagraphGeometry(it, offsets)) },
        modifier = Modifier
            .padding(bottom = 14.dp)
            .widthIn(max = 720.dp)
            .pointerInput(offsets) {
                detectTapGestures { pos ->
                    val l = layout ?: return@detectTapGestures
                    val off = l.getOffsetForPosition(pos)
                    var w = offsets.indexOfLast { it <= off }
                    if (w < 0) w = 0
                    tap(start + w)
                }
            },
    )
}

/** Immagine del libro nella lettura tradizionale. */
@Composable
private fun PageImage(
    n: Int,
    wordIndex: Int,
    current: Boolean,
    loadImage: suspend (n: Int, maxSide: Int) -> android.graphics.Bitmap?,
    onWordTap: (Int) -> Unit,
) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, n) {
        value = loadImage(n, 1400)?.asImageBitmap()
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .padding(vertical = 10.dp)
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .then(if (current) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clip(shape)
            .clickable { onWordTap(wordIndex) },
        contentAlignment = Alignment.Center,
    ) {
        val b = bitmap
        if (b != null) {
            Image(
                b,
                contentDescription = stringResource(R.string.image_desc),
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
            )
        } else {
            Icon(
                Icons.Rounded.Image,
                contentDescription = stringResource(R.string.image_desc),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(32.dp).size(48.dp),
            )
        }
    }
}

/** Altezza della riga di lettura nella modalità guidata, come frazione dello schermo. */
private const val READING_LINE = 0.33f

/** Disposizione di un paragrafo: dove si trova ogni sua parola. */
class ParagraphGeometry(private val layout: TextLayoutResult, private val offsets: IntArray) {
    /**
     * Altezza della parola [w] nel paragrafo, che avanza in modo continuo lungo la riga:
     * a inizio riga è il bordo superiore, a fine riga quello inferiore.
     */
    fun yOf(w: Int): Float {
        val off = offsets.getOrElse(w) { return 0f }.coerceIn(0, (layout.layoutInput.text.length - 1).coerceAtLeast(0))
        val line = layout.getLineForOffset(off)
        val top = layout.getLineTop(line)
        val bottom = layout.getLineBottom(line)
        val ls = layout.getLineStart(line)
        val le = layout.getLineEnd(line).coerceAtLeast(ls + 1)
        return top + (bottom - top) * ((off - ls).toFloat() / (le - ls)).coerceIn(0f, 1f)
    }
}

/** Pixel di testo per parola, misurati sugli elementi visibili. */
private fun pixelsPerWord(model: PageModel, state: LazyListState): Float? {
    var height = 0
    var words = 0
    for (info in state.layoutInfo.visibleItemsInfo) {
        val v = model.items.getOrNull(info.index) ?: continue
        height += info.size
        if (v >= 0) words += model.text.paragraphEnd(v) - model.text.paragraphStarts[v]
    }
    if (height <= 0) return null
    return height.toFloat() / words.coerceAtLeast(8)
}

/** Il testo sfuma in alto e in basso, così la riga di lettura resta il punto di attenzione. */
private fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to androidx.compose.ui.graphics.Color.Transparent,
                0.08f to androidx.compose.ui.graphics.Color.Black,
                0.85f to androidx.compose.ui.graphics.Color.Black,
                1f to androidx.compose.ui.graphics.Color.Transparent,
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }
