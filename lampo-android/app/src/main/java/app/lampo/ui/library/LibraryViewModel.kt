package app.lampo.ui.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lampo.LampoApplication
import app.lampo.data.Book
import app.lampo.data.BookImporter
import app.lampo.data.ImportProgress
import app.lampo.data.ImportSource
import app.lampo.data.LibraryFullException
import app.lampo.data.LibrarySort
import app.lampo.parser.BookParseException
import app.lampo.parser.ParseError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

sealed interface LibraryEvent {
    data class Open(val bookId: String) : LibraryEvent
    data class Error(val reason: ParseError) : LibraryEvent
    data object LibraryFull : LibraryEvent
    /** PDF scansionato: il riconoscimento del testo richiede Pro. */
    data object OcrNeedsPro : LibraryEvent
}

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val lampo = app as LampoApplication

    val query = MutableStateFlow("")

    val books: StateFlow<List<Book>> = combine(lampo.books.books, query, lampo.settings.settings) { list, q, s ->
        val filtered = if (q.isBlank()) list else list.filter {
            it.title.contains(q, ignoreCase = true) || it.author?.contains(q, ignoreCase = true) == true
        }
        val collator = Collator.getInstance()
        when (s.librarySort) {
            LibrarySort.RECENT -> filtered.sortedByDescending { it.lastOpenedAt }
            LibrarySort.TITLE -> filtered.sortedWith { a, b -> collator.compare(a.title, b.title) }
            LibrarySort.AUTHOR -> filtered.sortedWith { a, b -> collator.compare(a.author ?: "￿", b.author ?: "￿") }
            LibrarySort.PROGRESS -> filtered.sortedByDescending { it.progress }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Libro da riprendere: l'ultimo aperto non ancora finito. */
    val continueBook: StateFlow<Book?> = combine(lampo.books.books, query) { list, _ ->
        list.filter { it.finishedAt == null && it.position > 0 }.maxByOrNull { it.lastOpenedAt }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val totalBooks: Int get() = lampo.books.books.value.size

    private val _importing = MutableStateFlow<ImportProgress?>(null)
    val importing: StateFlow<ImportProgress?> = _importing.asStateFlow()
    private var importJob: Job? = null

    private val _events = Channel<LibraryEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun importUri(uri: Uri) = start(ImportSource.File(uri))
    fun importUrl(url: String) = start(ImportSource.Url(url))
    fun importText(text: String, title: String?) = start(ImportSource.Text(text, title))

    private fun start(source: ImportSource) {
        if (_importing.value != null) return
        _importing.value = ImportProgress(ImportProgress.Stage.READING)
        importJob = viewModelScope.launch {
            try {
                val id = withContext(Dispatchers.IO) {
                    BookImporter.import(
                        app = lampo,
                        source = source,
                        isPro = lampo.pro.isPro.value,
                        onProgress = { _importing.value = it },
                        checkCancelled = { ensureActive() },
                    )
                }
                _events.send(LibraryEvent.Open(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: LibraryFullException) {
                _events.send(LibraryEvent.LibraryFull)
            } catch (e: BookParseException) {
                if (e.reason == ParseError.SCANNED_PDF && !lampo.pro.isPro.value) _events.send(LibraryEvent.OcrNeedsPro)
                else _events.send(LibraryEvent.Error(e.reason))
            } catch (e: OutOfMemoryError) {
                _events.send(LibraryEvent.Error(ParseError.TOO_LARGE))
            } catch (e: Exception) {
                _events.send(LibraryEvent.Error(ParseError.READ_FAILED))
            } finally {
                _importing.value = null
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
        _importing.value = null
    }

    fun delete(book: Book) = lampo.books.delete(book.id)

    fun setSort(sort: LibrarySort) = lampo.settings.update { it.copy(librarySort = sort) }
}
