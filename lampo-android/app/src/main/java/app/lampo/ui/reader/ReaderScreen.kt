package app.lampo.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lampo.R
import app.lampo.data.ReaderSettings
import app.lampo.reader.ReaderEvent
import app.lampo.reader.ReaderViewModel
import app.lampo.reader.ReadingMode
import app.lampo.ui.components.chapterLabel
import app.lampo.ui.theme.LampoTheme
import kotlinx.coroutines.launch

/** Gestore dei tasti del volume impostato dal lettore aperto. */
object VolumeKeys {
    var handler: ((up: Boolean) -> Boolean)? = null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(onBack: () -> Unit, onPro: () -> Unit, vm: ReaderViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val index by vm.index.collectAsStateWithLifecycle()
    val frameEnd by vm.frameEnd.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    val effectiveWpm by vm.effectiveWpm.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val searchResults by vm.searchResults.collectAsStateWithLifecycle()

    var showNavigator by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val added = stringResource(R.string.bookmark_added)
    val removed = stringResource(R.string.bookmark_removed)

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.pause() }
    val view = LocalView.current
    DisposableEffect(playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(vm) {
        VolumeKeys.handler = { up -> vm.onVolumeKey(up) }
        onDispose { VolumeKeys.handler = null }
    }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                ReaderEvent.ProRequired -> onPro()
                is ReaderEvent.BookmarkAdded -> scope.launch { snackbar.showSnackbar(if (e.added) added else removed) }
                ReaderEvent.Finished -> finished = true
            }
        }
    }

    val text = state.text
    val pageModel = remember(text) { text?.let { PageModel(it) } }
    val isBookmarked = bookmarks.any { it.index == index }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column(
                            Modifier.clickable(enabled = text != null, onClickLabel = stringResource(R.string.contents)) {
                                vm.pause(); showNavigator = true
                            },
                        ) {
                            Text(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            if (text != null) {
                                val c = text.chapterAt(index)
                                Text(
                                    chapterLabel(text.chapters[c].title, c),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { vm.pause(); onBack() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    },
                    actions = {
                        if (text != null) {
                            IconButton(onClick = { vm.setMode(if (mode == ReadingMode.FLASH) ReadingMode.PAGE else ReadingMode.FLASH) }) {
                                Icon(
                                    if (mode == ReadingMode.FLASH) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Bolt,
                                    contentDescription = stringResource(if (mode == ReadingMode.FLASH) R.string.mode_page else R.string.mode_flash),
                                )
                            }
                            IconButton(onClick = vm::toggleBookmark) {
                                Icon(
                                    if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = stringResource(if (isBookmarked) R.string.remove_bookmark else R.string.add_bookmark),
                                )
                            }
                            IconButton(onClick = { vm.pause(); showNavigator = true }) {
                                Icon(Icons.Rounded.FormatListBulleted, contentDescription = stringResource(R.string.contents))
                            }
                        }
                        IconButton(onClick = { vm.pause(); showSettings = true }) {
                            Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.reading_settings))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                if (text != null) ChapterProgressLine(text, index)
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = LampoTheme.colors.pivot)
                state.error -> Text(
                    stringResource(R.string.error_open_book),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    textAlign = TextAlign.Center,
                )
                text != null && pageModel != null -> {
                    if (mode == ReadingMode.PAGE) {
                        val listState = rememberPageState(pageModel, index)
                        PageArea(pageModel, index, settings, listState, onWordTap = vm::seekTo, loadImage = vm::loadImage)
                        ExtendedFloatingActionButton(
                            onClick = {
                                // Se l'utente ha scorso lontano dalla parola corrente, riparte da ciò che vede.
                                val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
                                val currentItem = pageModel.itemOfParagraph(text.paragraphAt(index))
                                if (currentItem !in visible) vm.seekTo(pageModel.wordAtItem(listState.firstVisibleItemIndex))
                                vm.setMode(ReadingMode.FLASH)
                            },
                            icon = { Icon(Icons.Rounded.Bolt, null) },
                            text = { Text(stringResource(R.string.flash_from_here)) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                        )
                    } else {
                        FlashLayout(vm, text, index, frameEnd, playing, settings, effectiveWpm, onChapters = { showNavigator = true })
                    }
                }
            }
        }
    }

    if (showNavigator && text != null) {
        NavigatorSheet(
            text = text,
            index = index,
            bookmarks = bookmarks,
            searchResults = searchResults,
            onSearch = vm::search,
            onJump = { vm.seekTo(it); showNavigator = false },
            onRemoveBookmark = vm::removeBookmark,
            onDismiss = { showNavigator = false },
        )
    }
    if (showSettings) {
        QuickSettingsSheet(
            settings = settings,
            isPro = isPro,
            onChange = vm::updateSettings,
            onPro = { showSettings = false; onPro() },
            onDismiss = { showSettings = false },
        )
    }
    if (finished) {
        AlertDialog(
            onDismissRequest = { finished = false },
            icon = { Icon(Icons.Rounded.Celebration, null, tint = LampoTheme.colors.pivot) },
            title = { Text(stringResource(R.string.finished_title)) },
            text = { Text(stringResource(R.string.finished_text, state.title)) },
            confirmButton = { TextButton(onClick = { finished = false; onBack() }) { Text(stringResource(R.string.back_to_library)) } },
            dismissButton = { TextButton(onClick = { finished = false }) { Text(stringResource(R.string.stay)) } },
        )
    }
}

@Composable
private fun FlashLayout(
    vm: ReaderViewModel,
    text: app.lampo.reader.BookText,
    index: Int,
    frameEnd: Int,
    playing: Boolean,
    settings: ReaderSettings,
    effectiveWpm: Int,
    onChapters: () -> Unit,
) {
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    val maxWpm = if (isPro) ReaderSettings.MAX_WPM else ReaderSettings.FREE_MAX_WPM
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp && maxWidth > maxHeight
        val area: @Composable (Modifier) -> Unit = { m ->
            FlashArea(
                text = text,
                index = index,
                frameEnd = frameEnd,
                playing = playing,
                settings = settings,
                onToggle = vm::togglePlay,
                onBookmark = vm::toggleBookmark,
                onPrevSentence = vm::previousSentence,
                onNextSentence = vm::nextSentence,
                onWpmDelta = vm::changeWpm,
                onJump = vm::seekTo,
                loadImage = vm::loadImage,
                modifier = m,
            )
        }
        val controls: @Composable (Modifier) -> Unit = { m ->
            FlashControls(
                text = text,
                index = index,
                playing = playing,
                settings = settings,
                effectiveWpm = effectiveWpm,
                maxWpm = maxWpm,
                onSeek = vm::seekTo,
                onScrubStart = vm::pause,
                onToggle = vm::togglePlay,
                onPrev = vm::previousSentence,
                onNext = vm::nextSentence,
                onWpm = vm::setWpm,
                onWpmDelta = vm::changeWpm,
                onPrevChapter = vm::previousChapter,
                onNextChapter = vm::nextChapter,
                onChapters = { vm.pause(); onChapters() },
                onChapterScope = vm::setChapterScope,
                modifier = m,
            )
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                area(Modifier.weight(1f).fillMaxHeight())
                Spacer(Modifier.width(24.dp))
                Column(Modifier.width(360.dp).fillMaxHeight(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                    controls(Modifier.fillMaxWidth())
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                area(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
        }
    }
}

/** Sottile linea "voltaggio": avanzamento nel capitolo corrente. */
@Composable
private fun ChapterProgressLine(text: app.lampo.reader.BookText, index: Int) {
    val c = text.chapterAt(index)
    val start = text.chapters[c].startIndex
    val end = text.chapters.getOrNull(c + 1)?.startIndex ?: text.size
    val p = ((index - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
    val color = LampoTheme.colors.pivot
    val track = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(3.dp)) {
        drawLine(track, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height)
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width * p, size.height / 2), size.height)
    }
}
