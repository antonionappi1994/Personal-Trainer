package app.lampo.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.lampo.LampoApplication
import app.lampo.data.BookFormat
import app.lampo.data.Bookmark
import app.lampo.data.ReaderSettings
import app.lampo.data.ReadingMode
import app.lampo.data.VolumeKeyAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReaderState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val title: String = "",
    val format: BookFormat? = null,
    val text: BookText? = null,
)

sealed interface ReaderEvent {
    /** La funzione richiesta è disponibile solo in Lampo Pro. */
    data object ProRequired : ReaderEvent
    data class BookmarkAdded(val added: Boolean) : ReaderEvent
    data object Finished : ReaderEvent
}

class ReaderViewModel(app: Application, savedState: SavedStateHandle) : AndroidViewModel(app) {
    private val lampo = app as LampoApplication
    private val repository = lampo.books
    private val bookId: String = checkNotNull(savedState["bookId"])

    val settings: StateFlow<ReaderSettings> = lampo.settings.settings
    val isPro: StateFlow<Boolean> = lampo.pro.isPro

    private val engine = RsvpEngine(viewModelScope, settings, maxWpm = { lampo.maxWpm() })
    val index: StateFlow<Int> = engine.index
    val frameEnd: StateFlow<Int> = engine.frameEnd
    val playing: StateFlow<Boolean> = engine.playing
    val effectiveWpm: StateFlow<Int> = engine.effectiveWpm

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    /** Modalità in uso: quelle Pro ricadono sulla parola singola senza Pro. */
    val mode: StateFlow<ReadingMode> = kotlinx.coroutines.flow.combine(settings, isPro) { s, pro ->
        if (s.readingMode.pro && !pro) ReadingMode.WORD else s.readingMode
    }.stateIn(viewModelScope, SharingStarted.Eagerly, settings.value.readingMode.let { if (it.pro && !isPro.value) ReadingMode.WORD else it })

    /** Scorrimento automatico della pagina in corso. */
    private val _autoScroll = MutableStateFlow(false)
    val autoScroll: StateFlow<Boolean> = _autoScroll.asStateFlow()

    val bookmarks: StateFlow<List<Bookmark>> = repository.bookmarks
        .map { list -> list.filter { it.bookId == bookId }.sortedBy { it.index } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _searchResults = MutableStateFlow<List<Int>?>(null)
    val searchResults: StateFlow<List<Int>?> = _searchResults.asStateFlow()
    private var searchJob: Job? = null

    private val _events = Channel<ReaderEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var sinceSave = 0

    init {
        engine.onAdvance = { i ->
            if (++sinceSave >= 50) {
                sinceSave = 0
                savePosition()
                flushStats()
            }
        }
        engine.onPaused = {
            savePosition()
            flushStats()
        }
        engine.onFinished = {
            if (repository.markFinished(bookId)) lampo.stats.recordBookFinished()
            _events.trySend(ReaderEvent.Finished)
        }
        viewModelScope.launch {
            val book = repository.get(bookId)
            if (book == null) {
                _state.value = ReaderState(loading = false, error = true)
                return@launch
            }
            try {
                val text = repository.loadText(bookId)
                if (text.size == 0) {
                    _state.value = ReaderState(loading = false, error = true)
                    return@launch
                }
                engine.load(text, book.position)
                _state.value = ReaderState(loading = false, title = book.title, format = book.format, text = text)
                repository.markOpened(bookId)
            } catch (e: Exception) {
                _state.value = ReaderState(loading = false, error = true)
            }
        }
    }

    fun togglePlay() = engine.toggle()
    fun play() = engine.play()
    fun pause() = engine.pause()

    fun seekTo(i: Int) {
        engine.seekTo(i)
        savePosition()
    }

    fun previousSentence() {
        val text = _state.value.text ?: return
        seekTo(text.previousSentence(index.value))
    }

    fun nextSentence() {
        val text = _state.value.text ?: return
        seekTo(text.nextSentence(index.value))
    }

    /** Inizio del capitolo corrente, o del precedente se siamo già all'inizio. */
    fun previousChapter() {
        val text = _state.value.text ?: return
        val c = text.chapterAt(index.value)
        val start = text.chapters[c].startIndex
        seekTo(if (index.value - start > 10 || c == 0) start else text.chapters[c - 1].startIndex)
    }

    fun nextChapter() {
        val text = _state.value.text ?: return
        val c = text.chapterAt(index.value)
        text.chapters.getOrNull(c + 1)?.let { seekTo(it.startIndex) }
    }

    fun setChapterScope(chapter: Boolean) = lampo.settings.update { it.copy(chapterScope = chapter) }

    /** Immagine del libro ridotta a [maxSide] pixel. */
    suspend fun loadImage(n: Int, maxSide: Int): android.graphics.Bitmap? =
        withContext(Dispatchers.IO) { repository.images.load(bookId, n, maxSide) }

    fun changeWpm(delta: Int) = setWpm(settings.value.wpm + delta)

    fun setWpm(wpm: Int) {
        val max = lampo.maxWpm()
        if (wpm > max && !isPro.value) _events.trySend(ReaderEvent.ProRequired)
        lampo.settings.update { it.copy(wpm = wpm.coerceIn(ReaderSettings.MIN_WPM, max)) }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        lampo.settings.update(transform)
        engine.refreshFrame()
    }

    fun requirePro() {
        _events.trySend(ReaderEvent.ProRequired)
    }

    fun setMode(mode: ReadingMode) {
        if (mode.pro && !isPro.value) {
            _events.trySend(ReaderEvent.ProRequired)
            return
        }
        pause()
        setAutoScroll(false)
        lampo.settings.update { it.copy(readingMode = mode) }
        engine.refreshFrame()
    }

    fun setAutoScroll(on: Boolean) {
        _autoScroll.value = on
    }

    fun changeScrollWpm(delta: Int) {
        val max = lampo.maxWpm()
        val wanted = settings.value.scrollWpm + delta
        if (wanted > max && !isPro.value) _events.trySend(ReaderEvent.ProRequired)
        lampo.settings.update { it.copy(scrollWpm = wanted.coerceIn(ReaderSettings.MIN_SCROLL_WPM, max)) }
    }

    /** Statistiche della lettura a scorrimento automatico. */
    fun recordPageReading(words: Int, millis: Long) {
        if (words > 0 && millis > 0) lampo.stats.recordReading(words, millis)
    }

    /** Posizione letta nella pagina: aggiorna il segno senza cambiare modalità. */
    fun setPagePosition(i: Int) {
        if (playing.value) return
        seekTo(i)
    }

    fun toggleBookmark() {
        val text = _state.value.text ?: return
        val i = index.value
        val existing = bookmarks.value.firstOrNull { it.index == i }
        if (existing != null) {
            repository.removeBookmark(bookId, i)
            _events.trySend(ReaderEvent.BookmarkAdded(false))
        } else {
            repository.addBookmark(Bookmark(bookId, i, System.currentTimeMillis(), text.snippet(i)))
            _events.trySend(ReaderEvent.BookmarkAdded(true))
        }
    }

    fun removeBookmark(index: Int) = repository.removeBookmark(bookId, index)

    fun search(query: String) {
        val text = _state.value.text ?: return
        searchJob?.cancel()
        if (query.isBlank()) {
            _searchResults.value = null
            return
        }
        searchJob = viewModelScope.launch {
            _searchResults.value = withContext(Dispatchers.Default) { TextSearch.find(text, query) }
        }
    }

    /** Tasti del volume: true se l'evento è stato gestito. */
    fun onVolumeKey(up: Boolean): Boolean = when (settings.value.volumeKeys) {
        VolumeKeyAction.OFF -> false
        VolumeKeyAction.SPEED -> {
            changeWpm(if (up) ReaderSettings.WPM_STEP else -ReaderSettings.WPM_STEP)
            true
        }
        VolumeKeyAction.NAVIGATE -> {
            if (up) previousSentence() else nextSentence()
            true
        }
    }

    private fun savePosition() {
        if (_state.value.text != null) repository.updatePosition(bookId, index.value)
    }

    private fun flushStats() {
        val (words, millis) = engine.drainReading()
        lampo.stats.recordReading(words, millis)
    }

    override fun onCleared() {
        engine.pause()
        savePosition()
        flushStats()
    }
}
