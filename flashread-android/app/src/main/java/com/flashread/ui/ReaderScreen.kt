package com.flashread.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.flashread.data.BookFormat
import com.flashread.data.ReaderSettings
import com.flashread.data.ThemeMode
import com.flashread.reader.BookText
import com.flashread.reader.ReaderViewModel
import com.flashread.reader.Rsvp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Posizione orizzontale (frazione della larghezza) della lettera di fissazione. */
private const val PIVOT_ANCHOR = 0.4f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(onBack: () -> Unit, vm: ReaderViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val index by vm.index.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    // Pausa automatica quando l'app va in background.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.pause() }

    // Schermo sempre acceso durante la lettura.
    val view = LocalView.current
    DisposableEffect(playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }

    val text = state.text
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { vm.pause(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                    }
                },
                actions = {
                    if (text != null) {
                        IconButton(onClick = { vm.pause(); showToc = true }) {
                            Icon(AppIcons.Toc, contentDescription = "Indice")
                        }
                    }
                    IconButton(onClick = { vm.pause(); showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Impostazioni")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null -> Text(
                    state.error!!,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    textAlign = TextAlign.Center,
                )
                text != null -> ReaderContent(text, index, playing, settings, vm)
            }
        }
    }

    if (showToc && text != null) {
        TocDialog(
            text = text,
            current = text.chapterAt(index),
            isPdf = state.format == BookFormat.PDF,
            onSelect = { vm.seekTo(it); showToc = false },
            onDismiss = { showToc = false },
        )
    }
    if (showSettings) {
        SettingsDialog(settings, onChange = vm::updateSettings, onDismiss = { showSettings = false })
    }
}

@Composable
private fun ReaderContent(
    text: BookText,
    index: Int,
    playing: Boolean,
    settings: ReaderSettings,
    vm: ReaderViewModel,
) {
    val chapterTitle = remember(text, index) { text.chapters.getOrNull(text.chapterAt(index))?.title.orEmpty() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            chapterTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )

        // Area di lettura: un tocco avvia o mette in pausa.
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = vm::togglePlay,
                ),
        ) {
            Spacer(Modifier.weight(1f))
            WordDisplay(text.words[index], settings.fontSizeSp, settings.highlightOrp)
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 24.dp)) {
                PausedContext(visible = !playing, text = text, index = index, onJump = vm::seekTo)
            }
        }

        ProgressSection(text, index, settings.wpm, vm)
        Controls(playing, vm)
        WpmControl(settings.wpm, vm)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PausedContext(visible: Boolean, text: BookText, index: Int, onJump: (Int) -> Unit) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ContextText(text, index, onJump)
            Spacer(Modifier.height(12.dp))
            Text(
                "Tocca lo schermo per leggere · tocca una parola per saltarci",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Mostra la parola con la lettera di fissazione sempre nella stessa posizione
 * orizzontale, così l'occhio non deve muoversi.
 */
@Composable
fun WordDisplay(word: String, fontSizeSp: Int, highlight: Boolean) {
    val pivot = Rsvp.orpIndex(word).coerceIn(0, max(0, word.length - 1))
    val before = word.substring(0, min(pivot, word.length))
    val center = if (word.isEmpty()) "" else word.substring(pivot, pivot + 1)
    val after = if (word.isEmpty()) "" else word.substring(pivot + 1)
    // Rimpicciolisce le parole molto lunghe per farle stare nello schermo.
    val scale = if (word.length > 11) 11f / word.length else 1f
    val style = TextStyle(fontSize = (fontSizeSp * scale).sp, fontWeight = FontWeight.Medium)
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    val tickColor = if (highlight) PivotColor else MaterialTheme.colorScheme.outline
    val textColor = MaterialTheme.colorScheme.onBackground

    Column(Modifier.fillMaxWidth()) {
        Guide(guideColor, tickColor, top = true)
        Layout(
            content = {
                Text(before, style = style, color = textColor, maxLines = 1, softWrap = false)
                Text(center, style = style, color = if (highlight) PivotColor else textColor, maxLines = 1, softWrap = false)
                Text(after, style = style, color = textColor, maxLines = 1, softWrap = false)
            },
            modifier = Modifier.fillMaxWidth().clipToBounds().padding(vertical = 6.dp),
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(Constraints()) }
            val width = constraints.maxWidth
            val height = placeables.maxOf { it.height }
            val anchor = (width * PIVOT_ANCHOR).roundToInt()
            val centerX = anchor - placeables[1].width / 2
            layout(width, height) {
                placeables[0].place(centerX - placeables[0].width, 0)
                placeables[1].place(centerX, 0)
                placeables[2].place(centerX + placeables[1].width, 0)
            }
        }
        Guide(guideColor, tickColor, top = false)
    }
}

@Composable
private fun Guide(lineColor: androidx.compose.ui.graphics.Color, tickColor: androidx.compose.ui.graphics.Color, top: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val y = if (top) 2.dp.toPx() else size.height - 2.dp.toPx()
        val stroke = 1.5.dp.toPx()
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), stroke)
        val x = size.width * PIVOT_ANCHOR
        val tickEnd = if (top) size.height else 0f
        drawLine(tickColor, Offset(x, y), Offset(x, tickEnd), 2.dp.toPx())
    }
}

/** Il testo intorno alla parola corrente, mostrato in pausa. */
@Composable
private fun ContextText(text: BookText, index: Int, onJump: (Int) -> Unit) {
    val start = max(0, index - 20)
    val end = min(text.size, index + 30)
    val highlight = SpanStyle(
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        background = MaterialTheme.colorScheme.primaryContainer,
        fontWeight = FontWeight.Bold,
    )
    val annotated = remember(text, index, highlight) {
        buildAnnotatedString {
            if (start > 0) append("… ")
            for (i in start until end) {
                if (i > start) append(if (text.isParagraphEnd(i - 1)) "\n" else " ")
                withLink(LinkAnnotation.Clickable("w$i") { onJump(i) }) {
                    if (i == index) withStyle(highlight) { append(text.words[i]) } else append(text.words[i])
                }
            }
            if (end < text.size) append(" …")
        }
    }
    Text(
        annotated,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 7,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ProgressSection(text: BookText, index: Int, wpm: Int, vm: ReaderViewModel) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging?.roundToInt() ?: index
    val last = max(1, text.size - 1)
    Column {
        Slider(
            value = (dragging ?: index.toFloat()).coerceIn(0f, last.toFloat()),
            onValueChange = { vm.pause(); dragging = it },
            onValueChangeFinished = {
                dragging?.let { vm.seekTo(it.roundToInt()) }
                dragging = null
            },
            valueRange = 0f..last.toFloat(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "${(shown * 100f / last).roundToInt()}% · parola ${formatCount(shown + 1)} di ${formatCount(text.size)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatRemaining(text.size - 1 - shown, wpm),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatRemaining(words: Int, wpm: Int): String {
    val minutes = (words.toDouble() / wpm).roundToInt()
    return when {
        words <= 0 -> "Fine"
        minutes < 1 -> "< 1 min rimasto"
        minutes < 60 -> "$minutes min rimasti"
        else -> "${minutes / 60} h ${minutes % 60} min rimasti"
    }
}

@Composable
private fun Controls(playing: Boolean, vm: ReaderViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = vm::previousSentence, modifier = Modifier.size(56.dp)) {
            Icon(AppIcons.SkipPrevious, contentDescription = "Frase precedente", modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.width(24.dp))
        FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(72.dp)) {
            Icon(
                if (playing) AppIcons.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playing) "Pausa" else "Leggi",
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.width(24.dp))
        IconButton(onClick = vm::nextSentence, modifier = Modifier.size(56.dp)) {
            Icon(AppIcons.SkipNext, contentDescription = "Frase successiva", modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun WpmControl(wpm: Int, vm: ReaderViewModel) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            "$wpm parole al minuto",
            style = MaterialTheme.typography.titleSmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.changeWpm(-ReaderSettings.WPM_STEP) }) {
                Icon(AppIcons.Remove, contentDescription = "Più lento")
            }
            Slider(
                value = wpm.toFloat(),
                onValueChange = { vm.setWpm((it / ReaderSettings.WPM_STEP).roundToInt() * ReaderSettings.WPM_STEP) },
                valueRange = ReaderSettings.MIN_WPM.toFloat()..ReaderSettings.MAX_WPM.toFloat(),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.changeWpm(ReaderSettings.WPM_STEP) }) {
                Icon(Icons.Filled.Add, contentDescription = "Più veloce")
            }
        }
    }
}

@Composable
private fun TocDialog(
    text: BookText,
    current: Int,
    isPdf: Boolean,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = max(0, current - 2))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isPdf) "Pagine" else "Indice") },
        text = {
            LazyColumn(state = listState, modifier = Modifier.heightIn(max = 460.dp)) {
                itemsIndexed(text.chapters) { i, chapter ->
                    val selected = i == current
                    ListItem(
                        headlineContent = {
                            Text(
                                chapter.title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        supportingContent = {
                            Text("${(chapter.startIndex * 100f / max(1, text.size - 1)).roundToInt()}%")
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        modifier = Modifier.clickable { onSelect(chapter.startIndex) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } },
    )
}

@Composable
private fun SettingsDialog(
    settings: ReaderSettings,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impostazioni") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Dimensione del testo: ${settings.fontSizeSp}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.fontSizeSp.toFloat(),
                    onValueChange = { v -> onChange { it.copy(fontSizeSp = v.roundToInt()) } },
                    valueRange = 24f..80f,
                )
                SettingSwitch(
                    "Pausa sulla punteggiatura",
                    "Si ferma un po' di più a fine frase e paragrafo",
                    settings.punctuationPause,
                ) { v -> onChange { it.copy(punctuationPause = v) } }
                SettingSwitch(
                    "Evidenzia la lettera centrale",
                    "Colora il punto su cui fissare lo sguardo",
                    settings.highlightOrp,
                ) { v -> onChange { it.copy(highlightOrp = v) } }
                SettingSwitch(
                    "Avvio graduale",
                    "Le prime parole dopo l'avvio sono più lente",
                    settings.rampUp,
                ) { v -> onChange { it.copy(rampUp = v) } }
                Spacer(Modifier.height(8.dp))
                Text("Tema", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.theme == mode,
                            onClick = { onChange { it.copy(theme = mode) } },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fatto") } },
    )
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
