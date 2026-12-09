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
import androidx.compose.runtime.getValue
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
) {
    val text = model.text
    val family = readerFontFamily(settings.font)
    val bodySize = (settings.fontSizeSp * 0.42f).coerceIn(16f, 30f)
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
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
                    Paragraph(text, v, index, family, bodySize, onWordTap)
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
) {
    val start = text.paragraphStarts[p]
    val end = text.paragraphEnd(p)
    val current = index in start until end
    val highlight = SpanStyle(
        background = MaterialTheme.colorScheme.primaryContainer,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        fontWeight = FontWeight.Bold,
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
        onTextLayout = { layout = it },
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
