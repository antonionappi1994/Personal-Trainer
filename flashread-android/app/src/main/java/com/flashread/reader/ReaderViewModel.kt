package com.flashread.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.flashread.FlashReadApplication
import com.flashread.data.BookFormat
import com.flashread.data.ReaderSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ReaderState(
    val loading: Boolean = true,
    val error: String? = null,
    val title: String = "",
    val format: BookFormat? = null,
    val text: BookText? = null,
)

class ReaderViewModel(app: Application, savedState: SavedStateHandle) : AndroidViewModel(app) {
    private val repository = (app as FlashReadApplication).repository
    private val bookId: String = checkNotNull(savedState["bookId"])

    val settings: StateFlow<ReaderSettings> = repository.settings

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val _index = MutableStateFlow(0)
    val index: StateFlow<Int> = _index.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private var playJob: Job? = null

    init {
        viewModelScope.launch {
            val book = repository.get(bookId)
            if (book == null) {
                _state.value = ReaderState(loading = false, error = "Libro non trovato.")
                return@launch
            }
            try {
                val text = repository.loadText(bookId)
                if (text.size == 0) {
                    _state.value = ReaderState(loading = false, error = "Il libro non contiene testo.")
                    return@launch
                }
                _index.value = book.position.coerceIn(0, text.size - 1)
                _state.value = ReaderState(loading = false, title = book.title, format = book.format, text = text)
                repository.markOpened(bookId)
            } catch (e: Exception) {
                _state.value = ReaderState(loading = false, error = "Impossibile aprire il libro: ${e.message}")
            }
        }
    }

    fun togglePlay() = if (_playing.value) pause() else play()

    fun play() {
        val text = _state.value.text ?: return
        if (_playing.value) return
        if (_index.value >= text.size - 1) _index.value = 0
        _playing.value = true
        playJob = viewModelScope.launch {
            var step = 0
            var sinceSave = 0
            while (isActive) {
                val i = _index.value
                val s = settings.value
                delay(
                    Rsvp.durationMs(
                        word = text.words[i],
                        paragraphEnd = text.isParagraphEnd(i),
                        wpm = s.wpm,
                        punctuationPause = s.punctuationPause,
                        rampStep = if (s.rampUp) step else null,
                    )
                )
                if (i >= text.size - 1) break
                _index.value = i + 1
                step++
                if (++sinceSave >= 100) {
                    sinceSave = 0
                    savePosition()
                }
            }
            _playing.value = false
            savePosition()
        }
    }

    fun pause() {
        if (!_playing.value) return
        playJob?.cancel()
        playJob = null
        _playing.value = false
        savePosition()
    }

    fun seekTo(index: Int) {
        val text = _state.value.text ?: return
        val wasPlaying = _playing.value
        if (wasPlaying) pause()
        _index.value = index.coerceIn(0, text.size - 1)
        savePosition()
        if (wasPlaying) play()
    }

    fun previousSentence() {
        val text = _state.value.text ?: return
        seekTo(text.previousSentence(_index.value))
    }

    fun nextSentence() {
        val text = _state.value.text ?: return
        seekTo(text.nextSentence(_index.value))
    }

    fun changeWpm(delta: Int) = setWpm(settings.value.wpm + delta)

    fun setWpm(wpm: Int) = repository.updateSettings {
        it.copy(wpm = wpm.coerceIn(ReaderSettings.MIN_WPM, ReaderSettings.MAX_WPM))
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) = repository.updateSettings(transform)

    private fun savePosition() {
        if (_state.value.text != null) repository.updatePosition(bookId, _index.value)
    }

    override fun onCleared() {
        savePosition()
    }
}
