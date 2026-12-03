package app.lampo.ui.library

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lampo.LampoApplication
import app.lampo.R
import app.lampo.data.Book
import app.lampo.data.FreeTier
import app.lampo.data.ImportProgress
import app.lampo.data.LibrarySort
import app.lampo.ui.components.BoltMark
import app.lampo.ui.components.BookCover
import app.lampo.ui.components.ProBadge
import app.lampo.ui.components.Wordmark
import app.lampo.ui.theme.LampoTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Tipi di file accettati dal selettore di sistema. */
val OPEN_MIME_TYPES = arrayOf(
    "application/epub+zip",
    "application/pdf",
    "text/plain",
    "text/html",
    "application/x-mobipocket-ebook",
    "application/vnd.amazon.ebook",
    "application/x-fictionbook+xml",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/octet-stream",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    snackbar: SnackbarHostState,
    onOpen: (String) -> Unit,
    onPro: () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val app = LocalContext.current.applicationContext as LampoApplication
    val books by viewModel.books.collectAsStateWithLifecycle()
    val continueBook by viewModel.continueBook.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val isPro by app.pro.isPro.collectAsStateWithLifecycle()
    val settings by app.settings.settings.collectAsStateWithLifecycle()
    val stats by app.stats.stats.collectAsStateWithLifecycle()

    var searching by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var showLink by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Book?>(null) }
    var sortMenu by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importUri)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val emptyClipboard = stringResource(R.string.clipboard_empty)

    fun guardLimit(action: () -> Unit) {
        if (!isPro && viewModel.totalBooks >= FreeTier.MAX_BOOKS) onPro() else action()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = bottomBar,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_book)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(132.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Wordmark(Modifier.weight(1f))
                    if (!isPro) {
                        TextButton(onClick = onPro) { ProBadge() }
                    }
                    IconButton(onClick = { searching = !searching; if (!searching) viewModel.query.value = "" }) {
                        Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = stringResource(R.string.search))
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.sort))
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            LibrarySort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                when (s) {
                                                    LibrarySort.RECENT -> R.string.sort_recent
                                                    LibrarySort.TITLE -> R.string.sort_title
                                                    LibrarySort.AUTHOR -> R.string.sort_author
                                                    LibrarySort.PROGRESS -> R.string.sort_progress
                                                }
                                            ),
                                            color = if (settings.librarySort == s) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = { viewModel.setSort(s); sortMenu = false },
                                )
                            }
                        }
                    }
                }
            }
            if (searching) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    TextField(
                        value = query,
                        onValueChange = { viewModel.query.value = it },
                        placeholder = { Text(stringResource(R.string.search_library)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (query.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    TodayStrip(
                        minutesToday = stats.day(app.stats.today()).minutes,
                        goal = settings.dailyGoalMinutes,
                        streak = stats.streak(app.stats.today()),
                    )
                }
                continueBook?.let { book ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ContinueCard(book, settings.wpm, onClick = { onOpen(book.id) })
                    }
                }
            }
            if (books.isEmpty() && query.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyShelf(onOpenFile = { guardLimit { picker.launch(OPEN_MIME_TYPES) } }, onLink = { guardLimit { showLink = true } })
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(stringResource(R.string.shelf), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        Text(
                            if (isPro) pluralStringResource(R.plurals.books_count, books.size, books.size)
                            else stringResource(R.string.books_free_count, viewModel.totalBooks, FreeTier.MAX_BOOKS),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(books, key = { it.id }) { book ->
                    ShelfItem(book, onClick = { onOpen(book.id) }, onLongClick = { toDelete = book })
                }
            }
        }
    }

    if (showAdd) {
        ModalBottomSheet(onDismissRequest = { showAdd = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(
                    stringResource(R.string.add_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                AddOption(Icons.Rounded.FolderOpen, stringResource(R.string.add_file), stringResource(R.string.add_file_desc)) {
                    showAdd = false
                    guardLimit { picker.launch(OPEN_MIME_TYPES) }
                }
                AddOption(Icons.Rounded.Link, stringResource(R.string.add_link), stringResource(R.string.add_link_desc)) {
                    showAdd = false
                    guardLimit { showLink = true }
                }
                AddOption(Icons.Rounded.ContentPaste, stringResource(R.string.add_clipboard), stringResource(R.string.add_clipboard_desc)) {
                    showAdd = false
                    guardLimit {
                        val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
                        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                        if (text.isNullOrBlank()) scope.launch { snackbar.showSnackbar(emptyClipboard) }
                        else viewModel.importText(text, null)
                    }
                }
            }
        }
    }

    if (showLink) LinkDialog(onDismiss = { showLink = false }, onConfirm = { showLink = false; viewModel.importUrl(it) })

    toDelete?.let { book ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text, book.title)) },
            confirmButton = { TextButton(onClick = { viewModel.delete(book); toDelete = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AddOption(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(subtitle) },
        leadingContent = {
            Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickableRow(onClick),
    )
}

private fun Modifier.clickableRow(onClick: () -> Unit) =
    this.padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)

@Composable
private fun TodayStrip(minutesToday: Double, goal: Int, streak: Int) {
    val progress = (minutesToday / goal.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(54.dp),
                    strokeWidth = 6.dp,
                    color = LampoTheme.colors.pivot,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                )
                Text("${minutesToday.toInt()}", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.today_minutes, minutesToday.toInt(), goal), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (progress >= 1f) stringResource(R.string.goal_reached) else stringResource(R.string.goal_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = LampoTheme.colors.pivot, modifier = Modifier.size(18.dp))
                Text(
                    pluralStringResource(R.plurals.streak_days, streak, streak),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ContinueCard(book: Book, wpm: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            BookCover(book, Modifier.width(86.dp).aspectRatio(2f / 3f), titleSize = 11)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.continue_reading).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                Text(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.background)
                book.author?.let { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.background.copy(alpha = 0.7f)) }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { book.progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.onPrimary,
                    trackColor = MaterialTheme.colorScheme.background.copy(alpha = 0.2f),
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(6.dp))
                val minutes = ((book.wordCount - book.position).coerceAtLeast(0) / wpm.toDouble()).roundToInt()
                Text(
                    stringResource(R.string.continue_meta, (book.progress * 100).roundToInt(), formatDuration(minutes)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.75f),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.onPrimary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.resume), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            }
        }
    }
}

@Composable
fun formatDuration(minutes: Int): String = when {
    minutes < 1 -> stringResource(R.string.less_than_minute)
    minutes < 60 -> stringResource(R.string.minutes_short, minutes)
    else -> stringResource(R.string.hours_minutes_short, minutes / 60, minutes % 60)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfItem(book: Book, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = stringResource(R.string.delete))) {
        Box {
            BookCover(book, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
            if (book.progress > 0f) {
                LinearProgressIndicator(
                    progress = { book.progress },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(5.dp),
                    color = Color(0xFFFFD23F),
                    trackColor = Color.Black.copy(alpha = 0.35f),
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
            ) {
                Text(book.format.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            if (book.finishedAt != null) stringResource(R.string.finished) else "${(book.progress * 100).roundToInt()}% · ${book.author ?: ""}".trimEnd(' ', '·'),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyShelf(onOpenFile: () -> Unit, onLink: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoltMark(size = 120.dp, bolt = LampoTheme.colors.pivot)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onOpenFile, colors = ButtonDefaults.buttonColors()) {
            Icon(Icons.Rounded.FolderOpen, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_file))
        }
        TextButton(onClick = onLink) {
            Icon(Icons.Rounded.Link, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_link))
        }
    }
}

@Composable
private fun LinkDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Link, null) },
        title = { Text(stringResource(R.string.add_link)) },
        text = {
            Column {
                Text(stringResource(R.string.link_hint), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = url.contains('.'), onClick = {
                val u = url.trim()
                onConfirm(if (u.startsWith("http")) u else "https://$u")
            }) { Text(stringResource(R.string.read_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ImportDialog(progress: ImportProgress, onCancel: () -> Unit) {
    val message = when (progress.stage) {
        ImportProgress.Stage.READING -> stringResource(R.string.import_reading)
        ImportProgress.Stage.DOWNLOADING -> stringResource(R.string.import_downloading)
        ImportProgress.Stage.EXTRACTING -> if (progress.total > 0) stringResource(R.string.import_extracting_pages, progress.current, progress.total) else stringResource(R.string.import_extracting)
        ImportProgress.Stage.OCR -> stringResource(R.string.import_ocr, progress.current, progress.total)
        ImportProgress.Stage.PREPARING -> stringResource(R.string.import_preparing)
    }
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
        icon = { BoltMark(size = 48.dp, bolt = LampoTheme.colors.pivot) },
        title = { Text(stringResource(R.string.import_title)) },
        text = {
            Column {
                Text(message)
                Spacer(Modifier.height(16.dp))
                if (progress.total > 0) {
                    LinearProgressIndicator(progress = { progress.current.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    )
}
