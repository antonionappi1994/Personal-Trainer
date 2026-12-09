package app.lampo.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lampo.R
import app.lampo.data.Bookmark
import app.lampo.data.ReaderFont
import app.lampo.data.ReaderSettings
import app.lampo.data.ReaderTheme
import app.lampo.reader.BookText
import app.lampo.ui.components.ProBadge
import app.lampo.ui.components.chapterLabel
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavigatorSheet(
    text: BookText,
    index: Int,
    bookmarks: List<Bookmark>,
    searchResults: List<Int>?,
    onSearch: (String) -> Unit,
    onJump: (Int) -> Unit,
    onRemoveBookmark: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.contents)) })
            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.bookmarks)) })
            Tab(tab == 2, { tab = 2 }, text = { Text(stringResource(R.string.search)) })
        }
        Box(Modifier.heightIn(min = 300.dp, max = 560.dp)) {
            when (tab) {
                0 -> {
                    val current = text.chapterAt(index)
                    val state = rememberLazyListState(initialFirstVisibleItemIndex = max(0, current - 2))
                    LazyColumn(state = state) {
                        itemsIndexed(text.chapters) { i, chapter ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        chapterLabel(chapter.title, i),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (i == current) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                trailingContent = {
                                    Text("${(chapter.startIndex * 100f / max(1, text.size - 1)).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                                },
                                colors = ListItemDefaults.colors(
                                    containerColor = if (i == current) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                ),
                                modifier = Modifier.clickable { onJump(chapter.startIndex) },
                            )
                        }
                    }
                }
                1 -> if (bookmarks.isEmpty()) {
                    EmptyHint(Icons.Rounded.Bookmark, stringResource(R.string.no_bookmarks))
                } else {
                    LazyColumn {
                        items(bookmarks, key = { it.index }) { b ->
                            ListItem(
                                headlineContent = { Text(b.snippet, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    Text(
                                        "${chapterLabel(text.chapters[text.chapterAt(b.index)].title, text.chapterAt(b.index))} · ${(b.index * 100f / max(1, text.size - 1)).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                leadingContent = { Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.secondary) },
                                trailingContent = {
                                    IconButton(onClick = { onRemoveBookmark(b.index) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.remove_bookmark))
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable { onJump(b.index) },
                            )
                        }
                    }
                }
                else -> SearchTab(text, searchResults, onSearch, onJump)
            }
        }
    }
}

@Composable
private fun SearchTab(text: BookText, results: List<Int>?, onSearch: (String) -> Unit, onJump: (Int) -> Unit) {
    var query by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        delay(250)
        onSearch(query)
    }
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text(stringResource(R.string.search_in_book)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        when {
            results == null -> Unit
            results.isEmpty() -> Text(stringResource(R.string.no_results), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> LazyColumn {
                item {
                    Text(
                        stringResource(R.string.results_count, results.size),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
                items(results) { i ->
                    ListItem(
                        headlineContent = { Text("…" + text.snippet(max(0, i - 4), 14), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(chapterLabel(text.chapters[text.chapterAt(i)].title, text.chapterAt(i)), style = MaterialTheme.typography.labelMedium) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { onJump(i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Impostazioni rapide del lettore. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickSettingsSheet(
    settings: ReaderSettings,
    isPro: Boolean,
    onChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onPro: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text(stringResource(R.string.reading_settings), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))

            SectionLabel(stringResource(R.string.text_size, settings.fontSizeSp))
            Slider(
                value = settings.fontSizeSp.toFloat(),
                onValueChange = { v -> onChange { it.copy(fontSizeSp = v.roundToInt()) } },
                valueRange = 24f..84f,
            )

            SectionLabel(stringResource(R.string.font))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderFont.entries.forEach { f ->
                    LockableChip(
                        label = fontName(f),
                        selected = settings.font == f,
                        locked = f.pro && !isPro,
                        onClick = { if (f.pro && !isPro) onPro() else onChange { it.copy(font = f) } },
                    )
                }
            }

            SectionLabel(stringResource(R.string.theme))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderTheme.entries.forEach { t ->
                    LockableChip(
                        label = themeName(t),
                        selected = settings.theme == t,
                        locked = t.pro && !isPro,
                        onClick = { if (t.pro && !isPro) onPro() else onChange { it.copy(theme = t) } },
                    )
                }
            }

            SectionLabel(stringResource(R.string.words_per_flash))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..ReaderSettings.MAX_CHUNK).forEach { n ->
                    LockableChip(
                        label = n.toString(),
                        selected = settings.chunkSize == n,
                        locked = n > 1 && !isPro,
                        onClick = { if (n > 1 && !isPro) onPro() else onChange { it.copy(chunkSize = n) } },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            ToggleRow(
                title = stringResource(R.string.training_mode),
                subtitle = stringResource(R.string.training_mode_desc, settings.trainingTargetWpm),
                checked = settings.trainingMode,
                pro = !isPro,
                onChange = { v -> if (!isPro) onPro() else onChange { it.copy(trainingMode = v) } },
            )
            if (settings.trainingMode && isPro) {
                SectionLabel(stringResource(R.string.training_target, settings.trainingTargetWpm))
                Slider(
                    value = settings.trainingTargetWpm.toFloat(),
                    onValueChange = { v -> onChange { it.copy(trainingTargetWpm = (v / 25).roundToInt() * 25) } },
                    valueRange = 200f..ReaderSettings.MAX_WPM.toFloat(),
                )
            }
            ToggleRow(stringResource(R.string.punctuation_pause), stringResource(R.string.punctuation_pause_desc), settings.punctuationPause) { v ->
                onChange { it.copy(punctuationPause = v) }
            }
            ToggleRow(stringResource(R.string.length_weighting), stringResource(R.string.length_weighting_desc), settings.lengthWeighting) { v ->
                onChange { it.copy(lengthWeighting = v) }
            }
            ToggleRow(stringResource(R.string.highlight_orp), stringResource(R.string.highlight_orp_desc), settings.highlightOrp) { v ->
                onChange { it.copy(highlightOrp = v) }
            }
            ToggleRow(stringResource(R.string.ramp_up), stringResource(R.string.ramp_up_desc), settings.rampUp) { v ->
                onChange { it.copy(rampUp = v) }
            }
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
fun LockableChip(label: String, selected: Boolean, locked: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        trailingIcon = if (locked) ({ Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.pro_only), modifier = Modifier.size(16.dp)) }) else null,
    )
}

@Composable
fun ToggleRow(title: String, subtitle: String, checked: Boolean, pro: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (pro) {
                    Spacer(Modifier.width(8.dp))
                    ProBadge()
                }
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun fontName(f: ReaderFont): String = stringResource(
    when (f) {
        ReaderFont.LITERATA -> R.string.font_literata
        ReaderFont.HYPERLEGIBLE -> R.string.font_hyperlegible
        ReaderFont.DYSLEXIC -> R.string.font_dyslexic
        ReaderFont.GROTESK -> R.string.font_grotesk
        ReaderFont.MONO -> R.string.font_mono
    }
)

@Composable
fun themeName(t: ReaderTheme): String = stringResource(
    when (t) {
        ReaderTheme.AUTO -> R.string.theme_auto
        ReaderTheme.PAPER -> R.string.theme_paper
        ReaderTheme.SEPIA -> R.string.theme_sepia
        ReaderTheme.NIGHT -> R.string.theme_night
        ReaderTheme.ABYSS -> R.string.theme_abyss
    }
)
