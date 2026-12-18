package app.lampo.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lampo.R
import app.lampo.data.ReaderSettings
import app.lampo.data.ReadingMode
import app.lampo.reader.ReaderViewModel
import app.lampo.ui.components.ProBadge
import app.lampo.ui.theme.LampoTheme

fun modeIcon(mode: ReadingMode): ImageVector = when (mode) {
    ReadingMode.WORD -> Icons.Rounded.Bolt
    ReadingMode.CHUNK -> Icons.Rounded.ViewWeek
    ReadingMode.CONTEXT -> Icons.Rounded.LinearScale
    ReadingMode.PAGE -> Icons.AutoMirrored.Rounded.MenuBook
    ReadingMode.GUIDED -> Icons.Rounded.AutoStories
}

fun modeName(mode: ReadingMode): Int = when (mode) {
    ReadingMode.WORD -> R.string.mode_word
    ReadingMode.CHUNK -> R.string.mode_chunk
    ReadingMode.CONTEXT -> R.string.mode_context
    ReadingMode.PAGE -> R.string.mode_page
    ReadingMode.GUIDED -> R.string.mode_guided
}

private fun modeDesc(mode: ReadingMode): Int = when (mode) {
    ReadingMode.WORD -> R.string.mode_word_desc
    ReadingMode.CHUNK -> R.string.mode_chunk_desc
    ReadingMode.CONTEXT -> R.string.mode_context_desc
    ReadingMode.PAGE -> R.string.mode_page_desc
    ReadingMode.GUIDED -> R.string.mode_guided_desc
}

/** Scelta della modalità di lettura, divisa per famiglie, con le opzioni di ognuna. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeSheet(
    current: ReadingMode,
    settings: ReaderSettings,
    isPro: Boolean,
    onSelect: (ReadingMode) -> Unit,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onPro: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(stringResource(R.string.reading_mode_choose), style = MaterialTheme.typography.headlineSmall)
            Group(R.string.mode_group_flash, R.string.mode_group_flash_desc)
            listOf(ReadingMode.WORD, ReadingMode.CONTEXT, ReadingMode.CHUNK).forEach { m ->
                ModeRow(m, m == current, m.pro && !isPro, onClick = { if (m.pro && !isPro) onPro() else onSelect(m) }) {
                    when (m) {
                        ReadingMode.CHUNK -> OptionChips(R.string.words_per_flash, listOf(2, 3), settings.chunkSize) { n -> onChange { it.copy(chunkSize = n) } }
                        ReadingMode.CONTEXT -> OptionChips(R.string.context_words, listOf(1, 2), settings.contextWords) { n -> onChange { it.copy(contextWords = n) } }
                        else -> Unit
                    }
                }
            }
            Group(R.string.mode_group_text, R.string.mode_group_text_desc)
            listOf(ReadingMode.PAGE, ReadingMode.GUIDED).forEach { m ->
                ModeRow(m, m == current, m.pro && !isPro, onClick = { if (m.pro && !isPro) onPro() else onSelect(m) }) {}
            }
            if (!isPro) {
                Text(
                    stringResource(R.string.mode_pro_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Group(title: Int, desc: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 18.dp),
    )
    Text(
        stringResource(desc),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun ModeRow(
    mode: ReadingMode,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    options: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val accent = LampoTheme.colors.pivot
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant, shape)
            .semantics { role = Role.RadioButton; this.selected = selected }
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(accent.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(modeIcon(mode), null, tint = if (selected) accent else MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(modeName(mode)), style = MaterialTheme.typography.titleMedium)
                    if (locked) {
                        Spacer(Modifier.width(8.dp))
                        ProBadge()
                    }
                }
                Text(
                    stringResource(modeDesc(mode)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = accent)
        }
        if (selected && !locked) options()
    }
}

@Composable
private fun OptionChips(label: Int, values: List<Int>, current: Int, onPick: (Int) -> Unit) {
    Row(Modifier.padding(top = 10.dp, start = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        values.forEach { n ->
            androidx.compose.material3.FilterChip(
                selected = current == n,
                onClick = { onPick(n) },
                label = { Text(n.toString()) },
                modifier = Modifier.padding(end = 6.dp),
            )
        }
    }
}

/** Modalità Pagina: testo tradizionale con scorrimento automatico regolabile. */
@Composable
fun PageLayout(
    vm: ReaderViewModel,
    model: PageModel,
    index: Int,
    settings: ReaderSettings,
    autoScroll: Boolean,
) {
    val text = model.text
    val listState = rememberPageState(model, index)
    val currentIndex by rememberUpdatedState(index)
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    val maxWpm = if (isPro) ReaderSettings.MAX_WPM else ReaderSettings.FREE_MAX_WPM

    /** Prima parola visibile, se la posizione salvata non è più sullo schermo. */
    fun syncPosition() {
        val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
        val currentItem = model.itemOfParagraph(text.paragraphAt(currentIndex))
        if (currentItem !in visible) vm.setPagePosition(model.wordAtItem(listState.firstVisibleItemIndex))
    }

    // Statistiche: le parole passate durante lo scorrimento automatico.
    DisposableEffect(autoScroll) {
        val startWord = model.wordAtItem(listState.firstVisibleItemIndex)
        val startTime = System.currentTimeMillis()
        onDispose {
            if (autoScroll) {
                vm.recordPageReading(model.wordAtItem(listState.firstVisibleItemIndex) - startWord, System.currentTimeMillis() - startTime)
                syncPosition()
            }
        }
    }
    DisposableEffect(Unit) { onDispose { syncPosition() } }

    Column(Modifier.fillMaxSize()) {
        PageArea(
            model = model,
            index = index,
            settings = settings,
            listState = listState,
            onWordTap = vm::seekTo,
            loadImage = vm::loadImage,
            modifier = Modifier.weight(1f),
            autoScroll = autoScroll,
            scrollWpm = settings.scrollWpm.coerceAtMost(maxWpm),
            onScrollEnd = { vm.setAutoScroll(false) },
        )
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.changeScrollWpm(-ReaderSettings.SCROLL_STEP) }) {
                        Icon(Icons.Rounded.Remove, stringResource(R.string.scroll_slower))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.wpm_value, settings.scrollWpm.coerceAtMost(maxWpm)), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.auto_scroll), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.changeScrollWpm(ReaderSettings.SCROLL_STEP) }) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.scroll_faster))
                    }
                }
                FilledIconButton(
                    onClick = { vm.setAutoScroll(!autoScroll) },
                    modifier = Modifier.size(56.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = LampoTheme.colors.pivot, contentColor = MaterialTheme.colorScheme.background),
                ) {
                    Icon(
                        if (autoScroll) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (autoScroll) R.string.auto_scroll_stop else R.string.auto_scroll_start),
                        modifier = Modifier.size(30.dp),
                    )
                }
                TextButton(onClick = {
                    vm.setAutoScroll(false)
                    syncPosition()
                    vm.setMode(ReadingMode.WORD)
                }) {
                    Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.flash_from_here), style = MaterialTheme.typography.labelLarge, maxLines = 2)
                }
            }
        }
    }
}
