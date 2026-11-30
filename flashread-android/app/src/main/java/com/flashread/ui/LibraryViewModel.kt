package com.flashread.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.flashread.FlashReadApplication
import com.flashread.data.Book
import com.flashread.data.BookImporter
import com.flashread.parser.BookParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface LibraryEvent {
    data class Open(val bookId: String) : LibraryEvent
    data class Error(val message: String) : LibraryEvent
}

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as FlashReadApplication).repository

    val books: StateFlow<List<Book>> = repository.books

    /** Messaggio di avanzamento dell'importazione in corso, oppure null. */
    private val _importing = MutableStateFlow<String?>(null)
    val importing: StateFlow<String?> = _importing.asStateFlow()

    private val _events = Channel<LibraryEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun import(uri: Uri) {
        if (_importing.value != null) return
        _importing.value = "Apertura…"
        viewModelScope.launch {
            try {
                val id = withContext(Dispatchers.IO) {
                    BookImporter.import(getApplication(), repository, uri) { _importing.value = it }
                }
                _events.send(LibraryEvent.Open(id))
            } catch (e: BookParseException) {
                _events.send(LibraryEvent.Error(e.message ?: "Impossibile aprire il file."))
            } catch (e: OutOfMemoryError) {
                _events.send(LibraryEvent.Error("Il file è troppo grande per essere aperto."))
            } catch (e: Exception) {
                _events.send(LibraryEvent.Error("Impossibile aprire il file: ${e.message ?: e.javaClass.simpleName}"))
            } finally {
                _importing.value = null
            }
        }
    }

    fun delete(book: Book) = repository.delete(book.id)
}
