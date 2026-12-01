package com.example.pdf_reader.ui.reader

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pdf_reader.R
import com.example.pdf_reader.data.AnnotationExport
import com.example.pdf_reader.data.AnnotationRepository
import com.example.pdf_reader.data.DocumentFiles
import com.example.pdf_reader.data.ExportFormat
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.ThumbnailStore
import com.example.pdf_reader.data.db.AnnotationEntity
import com.example.pdf_reader.data.db.PageRect
import com.example.pdf_reader.pdfium.NormRect
import com.example.pdf_reader.pdfium.PdfDocumentManager
import com.example.pdf_reader.pdfium.TextPosition
import com.example.pdf_reader.ui.UiText
import com.example.pdf_reader.ui.pdf.search.SearchState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private val annotationRepository: AnnotationRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val _pageIndex = MutableStateFlow(0)
    val pageIndex: StateFlow<Int> = _pageIndex.asStateFlow()

    val annotations: StateFlow<List<AnnotationEntity>> = annotationRepository.observe(hash)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // Annotation open in the note dialog. Here, not in the screen, so it survives rotation.
    private val _editing = MutableStateFlow<AnnotationEntity?>(null)
    val editing: StateFlow<AnnotationEntity?> = _editing.asStateFlow()

    // One-off texts for a Toast.
    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch { open() }
    }

    fun edit(annotation: AnnotationEntity?) {
        _editing.value = annotation
    }

    // Not saved yet. Null when the selection has no rects (e.g. only spaces).
    fun highlightDraft(
        start: TextPosition,
        end: TextPosition,
        rectsByPage: Map<Int, List<NormRect>>,
        text: String,
        colorArgb: Int,
    ): AnnotationEntity? {
        val rects = rectsByPage.toSortedMap().flatMap { (page, list) -> list.map { PageRect(page, it) } }
        val first = rects.firstOrNull() ?: return null
        return AnnotationEntity(
            hash = hash,
            pageIndex = first.pageIndex,
            x = first.rect.left,
            y = first.rect.top,
            rects = rects,
            startChar = start.charIndex,
            endPageIndex = end.pageIndex,
            endChar = end.charIndex,
            text = text,
            note = "",
            colorArgb = colorArgb,
            createdAt = System.currentTimeMillis(),
        )
    }

    fun noteDraft(pageIndex: Int, x: Float, y: Float, colorArgb: Int) = AnnotationEntity(
        hash = hash,
        pageIndex = pageIndex,
        x = x,
        y = y,
        rects = emptyList(),
        startChar = null,
        endPageIndex = null,
        endChar = null,
        text = "",
        note = "",
        colorArgb = colorArgb,
        createdAt = System.currentTimeMillis(),
    )

    fun saveAnnotation(annotation: AnnotationEntity) {
        annotationRepository.save(annotation)
        _editing.value = null
    }

    fun deleteAnnotation(annotation: AnnotationEntity) {
        annotationRepository.delete(annotation.id)
        _editing.value = null
    }

    // output comes from the system "save as" screen and is empty.
    fun exportAnnotations(output: Uri, format: ExportFormat, documentName: String) {
        viewModelScope.launch {
            // NonCancellable: the file exists already, finish it or clean it up.
            val message = withContext(NonCancellable + Dispatchers.IO) {
                try {
                    val annotations = annotationRepository.observe(hash).first()
                    val text = AnnotationExport.format(format, documentName, annotations)
                    ParcelFileDescriptor.AutoCloseOutputStream(files.openForWrite(output)).use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    }
                    UiText.Res(R.string.export_done)
                } catch (e: Exception) {
                    Log.w(TAG, "Export failed", e)
                    files.delete(output)
                    UiText.Res(R.string.export_failed)
                }
            }
            _messages.emit(message)
        }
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
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
