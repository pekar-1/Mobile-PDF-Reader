package com.example.pdf_reader.ui.pages

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pdf_reader.R
import com.example.pdf_reader.data.DocumentFiles
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.pdfium.PageEdits
import com.example.pdf_reader.pdfium.PageOrder
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.pdfium.PdfDocumentManager
import com.example.pdf_reader.pdfium.PdfRenderCancelToken
import com.example.pdf_reader.pdfium.PdfRenderResult
import com.example.pdf_reader.pdfium.SaveFlags
import com.example.pdf_reader.ui.UiText
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class PageEditorUi(
    val isReady: Boolean = false,
    val failed: UiText? = null,
    val pageCount: Int = 0,
    val selected: Set<Int> = emptySet(),
    val thumbs: Map<Int, ImageBitmap> = emptyMap(),
    val generation: Int = 0,
    val isBusy: Boolean = false,
    // Unsaved edits, Back asks before dropping them.
    val isDirty: Boolean = false,
)

@HiltViewModel(assistedFactory = PageEditorViewModel.Factory::class)
class PageEditorViewModel @AssistedInject constructor(
    @Assisted private val source: Uri,
    @Assisted val displayName: String,
    private val repo: LibraryRepository,
    private val files: DocumentFiles,
) : ViewModel() {
    private val closed = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pdfium-pages").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private var document: PdfDocument? = null
    private val thumbJobs = HashSet<Pair<Int, Int>>()

    private val _state = MutableStateFlow(PageEditorUi())
    val state = _state.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved = _saved.asSharedFlow()

    init {
        viewModelScope.launch {
            try {
                val count = withContext(dispatcher + NonCancellable) { openDocument() }
                if (closed.get()) return@launch
                if (count <= 0) {
                    _state.value = PageEditorUi(failed = UiText.Res(R.string.pages_error))
                } else {
                    _state.value = PageEditorUi(isReady = true, pageCount = count)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!closed.get()) {
                    _state.value = PageEditorUi(
                        failed = UiText.of(e, R.string.pages_cannot_open),
                    )
                }
            }
        }
    }

    fun toggle(index: Int) {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy || index !in 0 until ui.pageCount) return
        _state.update { current ->
            val next = current.selected.toMutableSet()
            if (!next.add(index)) next.remove(index)
            current.copy(selected = next)
        }
    }

    fun ensureThumb(index: Int) {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy || index !in 0 until ui.pageCount || ui.thumbs.containsKey(index)) return
        val key = ui.generation to index
        if (!thumbJobs.add(key)) return
        viewModelScope.launch {
            val bitmap = try {
                withContext(dispatcher + NonCancellable) { renderThumb(index) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            thumbJobs.remove(key)
            if (bitmap == null || closed.get()) return@launch
            _state.update { current ->
                if (current.generation != key.first || current.thumbs.containsKey(index)) current
                else current.copy(thumbs = current.thumbs + (index to bitmap.asImageBitmap()))
            }
        }
    }

    fun rotate() {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy) return
        val selected = ui.selected
        _state.update { it.copy(isBusy = true, thumbs = emptyMap(), generation = it.generation + 1) }
        viewModelScope.launch {
            try {
                withContext(dispatcher + NonCancellable) {
                    PageEdits.rotateQuarter(requireDocument(), selected)
                }
                _state.update { it.copy(isDirty = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.emit(UiText.of(e, R.string.pages_error))
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    fun extract() {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy) return
        if (ui.selected.isEmpty()) {
            viewModelScope.launch { _messages.emit(UiText.Res(R.string.pages_extract_need)) }
            return
        }
        val selected = ui.selected
        _state.update { it.copy(isBusy = true, thumbs = emptyMap(), generation = it.generation + 1) }
        viewModelScope.launch {
            try {
                val count = withContext(dispatcher + NonCancellable) {
                    val current = requireDocument()
                    val next = PageEdits.extract(current, selected)
                    document = next
                    current.close()
                    next.pageCount
                }
                _state.update {
                    it.copy(
                        isBusy = false,
                        pageCount = count,
                        selected = emptySet(),
                        thumbs = emptyMap(),
                        isDirty = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                _messages.emit(UiText.of(e, R.string.pages_error))
            }
        }
    }

    fun deleteSelected() {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy || ui.selected.isEmpty()) return
        if (ui.selected.size >= ui.pageCount) {
            viewModelScope.launch { _messages.emit(UiText.Res(R.string.pages_delete_all)) }
            return
        }
        val selected = ui.selected
        edit(PageOrder.afterDelete(ui.pageCount, selected), clearSelection = true) {
            PageEdits.deletePages(it, selected)
        }
    }

    fun moveSelected(delta: Int) {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy || ui.selected.isEmpty()) return
        val order = PageOrder.moved(ui.pageCount, ui.selected, delta)
        if (order == order.sorted()) return
        edit(PageOrder.positions(order), clearSelection = false) { PageEdits.reorder(it, order) }
    }

    // Runs a structural edit. Thumbs and selection follow their pages via positions.
    private fun edit(positions: Map<Int, Int>, clearSelection: Boolean, block: (PdfDocument) -> Unit) {
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                val count = withContext(dispatcher + NonCancellable) {
                    val doc = requireDocument()
                    block(doc)
                    doc.pageCount
                }
                _state.update { current ->
                    current.copy(
                        isBusy = false,
                        isDirty = true,
                        pageCount = count,
                        selected = if (clearSelection) emptySet() else current.selected.mapNotNull(positions::get).toSet(),
                        thumbs = PageOrder.remap(current.thumbs, positions),
                        generation = current.generation + 1,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The document may be half edited, so redraw everything.
                _state.update { it.copy(isBusy = false, thumbs = emptyMap(), generation = it.generation + 1) }
                _messages.emit(UiText.of(e, R.string.pages_error))
            }
        }
    }

    fun save(output: Uri) {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy) return
        if (output == source) {
            viewModelScope.launch { _messages.emit(UiText.Res(R.string.pages_same_file)) }
            return
        }
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                val pages = withContext(dispatcher + NonCancellable) {
                    val doc = requireDocument()
                    files.openForWrite(output).use { doc.saveTo(it, SaveFlags.NO_INCREMENTAL) }
                    doc.pageCount
                }
                val stored = repo.rememberPicked(output)
                repo.updatePageCount(stored.hash, pages)
                _messages.emit(UiText.Res(R.string.pages_saved))
                _saved.emit(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.emit(UiText.of(e, R.string.pages_error))
            } finally {
                _state.update { it.copy(isBusy = false) }
            }
        }
    }

    override fun onCleared() {
        closed.set(true)
        executor.execute {
            runCatching { document?.close() }
            document = null
        }
        executor.shutdown()
    }

    private fun openDocument(): Int {
        if (closed.get()) return 0
        val opened = files.openDocument(source)
        if (closed.get()) {
            opened.close()
            return 0
        }
        document = opened
        return opened.pageCount
    }

    private fun requireDocument(): PdfDocument =
        document ?: error("Document is closed")

    private fun renderThumb(index: Int): Bitmap? {
        val doc = document ?: return null
        if (index !in 0 until doc.pageCount) return null
        return doc.openPage(index).use { page ->
            val (width, height) = PdfDocumentManager.bitmapSize(THUMB_WIDTH, page.size)
            val bitmap = createBitmap(width, height)
            val token = PdfRenderCancelToken()
            try {
                when (page.renderInto(bitmap, token)) {
                    PdfRenderResult.DONE -> bitmap
                    else -> {
                        bitmap.recycle()
                        null
                    }
                }
            } finally {
                token.close()
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(source: Uri, displayName: String): PageEditorViewModel
    }

    private companion object {
        const val THUMB_WIDTH = 180
    }
}

fun suggestedEditedFileName(displayName: String): String {
    val base = displayName.substringBeforeLast('.', displayName).trim().ifEmpty { "document" }
    val safe = base.replace(Regex("""[\\/:*?"<>|]"""), " ").trim().ifEmpty { "document" }
    return "$safe-edited.pdf"
}
