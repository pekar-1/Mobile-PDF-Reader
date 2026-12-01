package com.example.pdf_reader.ui.reader

import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pdf_reader.data.DocumentFiles
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.ThumbnailStore
import com.example.pdf_reader.pdfium.PdfDocumentManager
import com.example.pdf_reader.ui.pdf.search.SearchState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

internal sealed interface ReaderState {
    data object Loading : ReaderState
    data class Open(val manager: PdfDocumentManager, val search: SearchState) : ReaderState
    data class Failed(val error: Throwable) : ReaderState
}

// Keeps the open document across rotation.
@HiltViewModel(assistedFactory = ReaderViewModel.Factory::class)
internal class ReaderViewModel @AssistedInject constructor(
    @Assisted private val uri: Uri,
    @Assisted private val hash: String,
    private val repository: LibraryRepository,
    private val files: DocumentFiles,
    private val thumbnails: ThumbnailStore,
) : ViewModel() {

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val _pageIndex = MutableStateFlow(0)
    val pageIndex: StateFlow<Int> = _pageIndex.asStateFlow()

    init {
        viewModelScope.launch { open() }
    }

    fun onPageChanged(page: Int) {
        _pageIndex.value = page
    }

    fun saveProgress() {
        if (_state.value is ReaderState.Open) repository.saveLastPageAsync(hash, _pageIndex.value)
    }

    @OptIn(FlowPreview::class)
    private suspend fun open() {
        val manager = try {
            files.openManager(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = ReaderState.Failed(e)
            return
        }
        val count = manager.pageCount.value
        val stored = try {
            repository.get(hash)
        } catch (e: CancellationException) {
            manager.close() // Cleared before the state held it.
            throw e
        }
        _pageIndex.value = stored?.lastPageIndex?.coerceIn(0, (count - 1).coerceAtLeast(0)) ?: 0

        val search = SearchState(manager, viewModelScope)
        viewModelScope.launch { search.followDocumentChanges() }
        _state.value = ReaderState.Open(manager, search)

        viewModelScope.launch {
            _pageIndex.drop(1).debounce(SAVE_DEBOUNCE_MS).collect { repository.updateLastPage(hash, it) }
        }
        repository.updatePageCount(hash, count)
        if (count > 0) saveThumbnail(manager, count)
    }

    private suspend fun saveThumbnail(manager: PdfDocumentManager, count: Int) {
        try {
            val image = manager.renderPage(0, thumbnails.widthPx)
            thumbnails.save(hash, image.asAndroidBitmap())
            repository.updatePreview(hash, count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail failed", e)
        }
    }

    override fun onCleared() {
        saveProgress()
        (_state.value as? ReaderState.Open)?.manager?.close()
    }

    @AssistedFactory
    interface Factory {
        fun create(uri: Uri, hash: String): ReaderViewModel
    }

    private companion object {
        const val TAG = "ReaderViewModel"
        const val SAVE_DEBOUNCE_MS = 400L
    }
}
