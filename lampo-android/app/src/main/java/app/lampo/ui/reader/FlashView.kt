package app.lampo.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lampo.R
import app.lampo.data.ReaderSettings
import app.lampo.data.ReadingMode
import app.lampo.reader.BookText
import app.lampo.ui.components.WordDisplay
import app.lampo.ui.library.formatDuration
import app.lampo.ui.theme.LampoTheme
import app.lampo.ui.theme.readerFontFamily
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Area di lettura flash con i gesti: tocco, pressione lunga, scorrimenti. */
@Composable
fun FlashArea(
    text: BookText,
    index: Int,
    frameEnd: Int,
    playing: Boolean,
    settings: ReaderSettings,
    mode: ReadingMode,
    onToggle: () -> Unit,
    onBookmark: () -> Unit,
    onPrevSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onWpmDelta: (Int) -> Unit,
    onJump: (Int) -> Unit,
    loadImage: suspend (n: Int, maxSide: Int) -> android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeX = with(density) { 72.dp.toPx() }
    val stepY = with(density) { 36.dp.toPx() }
    var speedHint by remember { mutableStateOf<Int?>(null) }
    val toggle by rememberUpdatedState(onToggle)
    val bookmark by rememberUpdatedState(onBookmark)
    val prev by rememberUpdatedState(onPrevSentence)
    val next by rememberUpdatedState(onNextSentence)
    val wpmDelta by rememberUpdatedState(onWpmDelta)
    val currentWpm by rememberUpdatedState(settings.wpm)
    val toggleLabel = stringResource(if (playing) R.string.pause else R.string.play)

    LaunchedEffect(speedHint) {
        if (speedHint != null) {
            delay(900)
            speedHint = null
        }
    }

    Box(
        modifier
            .semantics {
                role = Role.Button
                stateDescription = toggleLabel
                onClick(label = toggleLabel) { toggle(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { toggle() },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        bookmark()
                    },
                )
            }
            .pointerInput(Unit) {
                var dx = 0f
                var dy = 0f
                var steps = 0
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f; steps = 0 },
                    onDragEnd = {
                        if (abs(dx) > abs(dy) && abs(dx) > swipeX) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (dx > 0) prev() else next()
                        }
                    },
                ) { change, drag ->
                    change.consume()
                    dx += drag.x
                    dy += drag.y
                    if (abs(dy) > abs(dx)) {
                        val target = (-dy / stepY).toInt()
                        if (target != steps) {
                            wpmDelta((target - steps) * ReaderSettings.WPM_STEP)
                            steps = target
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            speedHint = (speedHint ?: 0) + 1
                        }
                    }
                }
            },
    ) {
        val image = text.imageAt(index)
        if (image != null) Column(Modifier.fillMaxSize()) {
            // Immagine del libro: resta 3 secondi; un tocco la tiene sullo schermo (pausa).
            BookImage(image, playing, loadImage, Modifier.weight(if (playing) 1f else 1.4f).fillMaxWidth().padding(top = 8.dp))
            if (!playing) {
                Box(Modifier.weight(0.6f).fillMaxWidth().padding(top = 12.dp, start = 4.dp, end = 4.dp)) {
                    ContextText(text, index, onJump)
                }
            }
        } else Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            val shown = (index until min(frameEnd, text.size)).joinToString(" ") { text.words[it] }
            // Nella modalità con le parole vicine: fino a N parole per lato, senza attraversare
            // i paragrafi né le immagini.
            val neighbors = if (mode == ReadingMode.CONTEXT) settings.contextWords.coerceIn(1, 2) else 0
            val leading = remember(text, index, neighbors) { text.neighbors(index, -neighbors) }
            val trailing = remember(text, index, neighbors) { text.neighbors(index, neighbors) }
            WordDisplay(
                text = shown,
                fontSizeSp = settings.fontSizeSp,
                fontFamily = readerFontFamily(settings.font),
                highlight = settings.highlightOrp,
                playing = playing,
                centered = mode == ReadingMode.CHUNK,
                leading = leading,
                trailing = trailing,
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 20.dp, start = 4.dp, end = 4.dp)) {
                androidx.compose.animation.AnimatedVisibility(visible = !playing, enter = fadeIn(), exit = fadeOut()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ContextText(text, index, onJump)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.gesture_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        speedHint?.let {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Text(
                    stringResource(R.string.wpm_value, settings.wpm),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** Testo intorno alla parola corrente, mostrato in pausa: tocca una parola per saltarci. */
@Composable
private fun ContextText(text: BookText, index: Int, onJump: (Int) -> Unit) {
    val start = max(0, index - 18)
    val end = min(text.size, index + 28)
    val highlight = SpanStyle(
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        background = MaterialTheme.colorScheme.primaryContainer,
        fontWeight = FontWeight.Bold,
    )
    val jump by rememberUpdatedState(onJump)
    val imageLabel = stringResource(R.string.image_token)
    val annotated = remember(text, index, highlight, imageLabel) {
        buildAnnotatedString {
            if (start > 0) append("… ")
            for (i in start until end) {
                if (i > start) append(if (text.isParagraphEnd(i - 1)) "\n" else " ")
                withLink(LinkAnnotation.Clickable("w$i") { jump(i) }) {
                    val w = if (text.imageAt(i) != null) imageLabel else text.words[i]
                    if (i == index) withStyle(highlight) { append(w) } else append(w)
                }
            }
            if (end < text.size) append(" …")
        }
    }
    Text(
        annotated,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 7,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Un'immagine del libro, con il conto alla rovescia dei 3 secondi durante la lettura. */
@Composable
private fun BookImage(
    n: Int,
    playing: Boolean,
    load: suspend (Int, Int) -> android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
) {
    val maxSide = with(LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.roundToPx() }
    val bitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, n) {
        value = load(n, maxSide)?.asImageBitmap()
    }
    val progress = remember(n) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(n, playing) {
        if (playing) {
            progress.snapTo(0f)
            progress.animateTo(1f, androidx.compose.animation.core.tween(app.lampo.reader.Rsvp.IMAGE_MS.toInt(), easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val b = bitmap
            if (b != null) {
                androidx.compose.foundation.Image(
                    b,
                    contentDescription = stringResource(R.string.image_desc),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Icon(Icons.Rounded.Image, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.outline)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (playing) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { progress.value },
                modifier = Modifier.width(120.dp).height(4.dp),
                color = LampoTheme.colors.pivot,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            stringResource(if (playing) R.string.image_hold_hint else R.string.image_paused_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Barra di avanzamento, comandi e velocità. */
@Composable
fun FlashControls(
    text: BookText,
    index: Int,
    playing: Boolean,
    settings: ReaderSettings,
    effectiveWpm: Int,
    maxWpm: Int,
    onSeek: (Int) -> Unit,
    onScrubStart: () -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onWpm: (Int) -> Unit,
    onWpmDelta: (Int) -> Unit,
    onPrevChapter: () -> Unit = {},
    onNextChapter: () -> Unit = {},
    onChapters: () -> Unit = {},
    onChapterScope: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val pivot = LampoTheme.colors.pivot
    val hasChapters = text.chapters.size > 1
    val chapter = text.chapterAt(index)
    // La barra scorre nel capitolo corrente oppure in tutto il libro.
    val chapterScope = hasChapters && settings.chapterScope
    val range = if (chapterScope) text.chapterRange(chapter) else 0 until text.size
    val first = range.first
    val last = max(first + 1, range.last)
    val shown = dragging?.roundToInt() ?: index
    Column(modifier) {
        if (hasChapters) {
            ChapterBar(text, chapter, chapterScope, onPrevChapter, onNextChapter, onChapters, onChapterScope)
        }
        Slider(
            value = (dragging ?: index.toFloat()).coerceIn(first.toFloat(), last.toFloat()),
            onValueChange = { onScrubStart(); dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeek(it.roundToInt()) }
                dragging = null
            },
            valueRange = first.toFloat()..last.toFloat(),
            colors = SliderDefaults.colors(thumbColor = pivot, activeTrackColor = pivot),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(
                "${((shown - first) * 100f / (last - first)).roundToInt().coerceIn(0, 100)}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val remaining = ((last - shown).coerceAtLeast(0) / effectiveWpm.coerceAtLeast(1).toDouble()).roundToInt()
            Text(
                stringResource(
                    when {
                        !chapterScope -> R.string.time_left
                        text.chaptersArePages -> R.string.time_left_page
                        else -> R.string.time_left_chapter
                    },
                    formatDuration(remaining),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrev, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.prev_sentence), modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(20.dp))
            FilledIconButton(
                onClick = onToggle,
                modifier = Modifier.size(76.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.pause else R.string.play),
                    modifier = Modifier.size(44.dp),
                )
            }
            Spacer(Modifier.width(20.dp))
            IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.next_sentence), modifier = Modifier.size(32.dp))
            }
        }
        SpeedRow(settings, effectiveWpm, playing, maxWpm, onWpm, onWpmDelta)
    }
}

/** Capitolo corrente con i salti al precedente/successivo, l'indice e la scelta di cosa scorrere. */
@Composable
private fun ChapterBar(
    text: BookText,
    chapter: Int,
    chapterScope: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onChapters: () -> Unit,
    onScope: (Boolean) -> Unit,
) {
    val pages = text.chaptersArePages
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) {
            Icon(Icons.Rounded.KeyboardDoubleArrowLeft, contentDescription = stringResource(if (pages) R.string.prev_page else R.string.prev_chapter))
        }
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = stringResource(R.string.contents), onClick = onChapters)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(if (pages) R.string.page_x_of_y else R.string.chapter_x_of_y, chapter + 1, text.chapters.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                app.lampo.ui.components.chapterLabel(text.chapters[chapter].title, chapter),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        IconButton(onClick = onNext, enabled = chapter < text.chapters.size - 1) {
            Icon(Icons.Rounded.KeyboardDoubleArrowRight, contentDescription = stringResource(if (pages) R.string.next_page else R.string.next_chapter))
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.scrub_in),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.FilterChip(
            selected = chapterScope,
            onClick = { onScope(true) },
            label = { Text(stringResource(if (pages) R.string.scrub_page else R.string.scrub_chapter)) },
        )
        Spacer(Modifier.width(6.dp))
        androidx.compose.material3.FilterChip(
            selected = !chapterScope,
            onClick = { onScope(false) },
            label = { Text(stringResource(R.string.scrub_book)) },
        )
    }
}

@Composable
private fun SpeedRow(settings: ReaderSettings, effectiveWpm: Int, playing: Boolean, maxWpm: Int, onWpm: (Int) -> Unit, onWpmDelta: (Int) -> Unit) {
    var local by remember { mutableFloatStateOf(settings.wpm.toFloat()) }
    LaunchedEffect(settings.wpm) { local = settings.wpm.toFloat() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.wpm_value, if (playing) effectiveWpm else settings.wpm),
                style = MaterialTheme.typography.titleMedium,
            )
            if (settings.trainingMode) {
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.TrendingUp, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.training_badge, settings.trainingTargetWpm),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onWpmDelta(-ReaderSettings.WPM_STEP) }) {
                Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.slower))
            }
            Slider(
                value = local,
                onValueChange = {
                    local = it
                    onWpm((it / ReaderSettings.WPM_STEP).roundToInt() * ReaderSettings.WPM_STEP)
                },
                valueRange = ReaderSettings.MIN_WPM.toFloat()..ReaderSettings.MAX_WPM.toFloat(),
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    activeTrackColor = MaterialTheme.colorScheme.onSurface,
                    thumbColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
            IconButton(onClick = { onWpmDelta(ReaderSettings.WPM_STEP) }) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.faster))
            }
        }
        if (maxWpm < ReaderSettings.MAX_WPM) {
            Text(
                stringResource(R.string.free_speed_limit, maxWpm),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
