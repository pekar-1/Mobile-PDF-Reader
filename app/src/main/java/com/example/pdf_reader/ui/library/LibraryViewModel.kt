package com.example.pdf_reader.ui.library

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pdf_reader.R
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RemovalRequest(
    val hash: String,
    val displayName: String,
    // false = the file can't be opened anymore.
    val isAvailable: Boolean,
)

data class OpenDocument(
    val uri: Uri,
    val hash: String,
    val displayName: String,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repo: LibraryRepository,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _isOpening = MutableStateFlow(false)
    val isOpening: StateFlow<Boolean> = _isOpening.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private val _openEvents = MutableSharedFlow<OpenDocument>(extraBufferCapacity = 1)
    val openEvents = _openEvents.asSharedFlow()

    private val _editEvents = MutableSharedFlow<OpenDocument>(extraBufferCapacity = 1)
    val editEvents = _editEvents.asSharedFlow()

    private val _removal = MutableStateFlow<RemovalRequest?>(null)

    val removal: StateFlow<RemovalRequest?> = _removal.asStateFlow()

    val documents: StateFlow<List<DocumentWithTags>> = combine(
        repo.observeDocuments(),
        query,
    ) { all, rawQuery ->
        val needle = rawQuery.trim()
        if (needle.isEmpty()) all
        else all.filter { item ->
            item.document.displayName.contains(needle, ignoreCase = true) ||
                item.tags.any { it.name.contains(needle, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    fun onPicked(uri: Uri) {
        viewModelScope.launch {
            _isOpening.value = true
            try {
                val document = repo.rememberPicked(uri)
                emitOpen(document.uri, document.hash, document.displayName)
            } catch (e: Exception) {
                _messages.emit(UiText.of(e, R.string.library_error_cannot_open_file))
            } finally {
                _isOpening.value = false
            }
        }
    }

    fun openExisting(item: DocumentWithTags) {
        viewModelScope.launch {
            if (!repo.canRead(item.document.uri.toUri())) {
                reportUnavailable(item)
                return@launch
            }
            repo.touchOpened(item.document.hash)
            emitOpen(item.document.uri, item.document.hash, item.document.displayName)
        }
    }

    fun editPages(item: DocumentWithTags) {
        viewModelScope.launch {
            if (repo.canRead(item.document.uri.toUri())) {
                _editEvents.emit(OpenDocument(item.document.uri.toUri(), item.document.hash, item.document.displayName))
            } else {
                reportUnavailable(item)
            }
        }
    }

    fun togglePinned(hash: String, isPinned: Boolean) {
        viewModelScope.launch { repo.setPinned(hash, isPinned) }
    }

    fun addTag(hash: String, tag: String, colorArgb: Int) {
        viewModelScope.launch { repo.addTag(hash, tag, colorArgb) }
    }

    fun removeTag(hash: String, tag: String) {
        viewModelScope.launch { repo.removeTag(hash, tag) }
    }

    fun requestRemove(item: DocumentWithTags) {
        _removal.value = RemovalRequest(item.document.hash, item.document.displayName, isAvailable = true)
    }

    fun reportUnavailable(item: DocumentWithTags) {
        _removal.value = RemovalRequest(item.document.hash, item.document.displayName, isAvailable = false)
    }

    fun dismissRemove() {
        _removal.value = null
    }

    fun confirmRemove() {
        val request = _removal.value ?: return
        _removal.value = null
        viewModelScope.launch { repo.removeDocument(request.hash) }
    }

    private suspend fun emitOpen(uriString: String, hash: String, displayName: String) {
        _openEvents.emit(OpenDocument(uriString.toUri(), hash, displayName))
    }
}

// Keeps the flow alive across configuration changes.
private const val STOP_TIMEOUT_MS = 5_000L
