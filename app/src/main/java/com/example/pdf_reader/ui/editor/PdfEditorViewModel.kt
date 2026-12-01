package com.example.pdf_reader.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pdf_reader.R
import com.example.pdf_reader.data.DocumentFiles
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.ThumbnailStore
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.pdfium.PageEdits
import com.example.pdf_reader.pdfium.PageOrder
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.pdfium.PdfDocumentManager
import com.example.pdf_reader.pdfium.PdfRenderCancelToken
import com.example.pdf_reader.pdfium.PdfRenderResult
import com.example.pdf_reader.pdfium.PdfiumException
import com.example.pdf_reader.pdfium.SaveFlags
import com.example.pdf_reader.ui.UiText
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class PdfEditorUi(
    val isReady: Boolean = false,
    val failed: UiText? = null,
    val pageCount: Int = 0,
    val selected: Set<Int> = emptySet(),
    val thumbs: Map<Int, ImageBitmap> = emptyMap(),
    val generation: Int = 0,
    val isBusy: Boolean = false,
    // Unsaved edits, Back asks before dropping them.
    val isDirty: Boolean = false,
    // URIs already appended, so the picker can mark them.
    val appended: Set<String> = emptySet(),
)

// Thrown when a PDF picked for appending cannot be read.
class AppendSourceException(val displayName: String, cause: Throwable) : Exception(cause)

// One editor for a document: page edits and appending other PDFs.
// The source file is never written, saving always makes a new file.
@HiltViewModel(assistedFactory = PdfEditorViewModel.Factory::class)
class PdfEditorViewModel @AssistedInject constructor(
    @Assisted private val source: Uri,
    @Assisted val displayName: String,
    private val repo: LibraryRepository,
    private val files: DocumentFiles,
    private val thumbnails: ThumbnailStore,
) : ViewModel() {
    private val closed = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pdfium-editor").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private var document: PdfDocument? = null
    private val thumbJobs = HashSet<Pair<Int, Int>>()

    private val _state = MutableStateFlow(PdfEditorUi())
    val state = _state.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved = _saved.asSharedFlow()

    // Library documents that can be appended, without the one being edited.
    val library: StateFlow<List<DocumentWithTags>> = repo.observeDocuments()
        .map { all -> all.filter { it.document.uri != source.toString() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        viewModelScope.launch {
            try {
                val count = withContext(dispatcher + NonCancellable) { openDocument() }
                if (closed.get()) return@launch
                _state.value = if (count <= 0) {
                    PdfEditorUi(failed = UiText.Res(R.string.pages_error))
                } else {
                    PdfEditorUi(isReady = true, pageCount = count)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!closed.get()) _state.value = PdfEditorUi(failed = errorText(e, R.string.pages_cannot_open))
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
                withContext(dispatcher + NonCancellable) { renderPage(index, THUMB_WIDTH) }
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

    // Empty selection rotates every page.
    fun rotate() {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy) return
        val selected = ui.selected
        val positions = (0 until ui.pageCount).associateWith { it }
        val rotated = selected.ifEmpty { positions.keys }
        edit(positions, keepThumb = { it !in rotated }) { PageEdits.rotateQuarter(it, selected) }
    }

    fun extract() {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy) return
        if (ui.selected.isEmpty()) {
            viewModelScope.launch { _messages.emit(UiText.Res(R.string.pages_extract_need)) }
            return
        }
        val selected = ui.selected
        val positions = PageOrder.positions(selected.sorted())
        edit(positions, replaceDocument = { PageEdits.extract(it, selected) }, selectAll = false)
    }

    fun deleteSelected() {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy || ui.selected.isEmpty()) return
        if (ui.selected.size >= ui.pageCount) {
            viewModelScope.launch { _messages.emit(UiText.Res(R.string.pages_delete_all)) }
            return
        }
        val selected = ui.selected
        edit(PageOrder.afterDelete(ui.pageCount, selected), keepSelection = false) {
            PageEdits.deletePages(it, selected)
        }
    }

    fun moveSelected(delta: Int) {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy || ui.selected.isEmpty()) return
        val order = PageOrder.moved(ui.pageCount, ui.selected, delta)
        if (order == order.sorted()) return
        edit(PageOrder.positions(order)) { PageEdits.reorder(it, order) }
    }

    // Adds all pages of another PDF after the selection, or at the end.
    // The new pages end up selected, so they can be moved right away.
    fun append(uri: Uri, name: String) {
        val ui = _state.value
        if (!ui.isReady || ui.isBusy) return
        val insertAt = ui.selected.maxOrNull()?.plus(1) ?: ui.pageCount
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                val added = withContext(dispatcher + NonCancellable) {
                    val extra = try {
                        files.openDocument(uri)
                    } catch (e: Exception) {
                        throw AppendSourceException(name, e)
                    }
                    extra.use { PageEdits.append(requireDocument(), it, insertAt) }
                }
                // Pages from insertAt on shift right by `added`.
                val positions = (0 until ui.pageCount).associateWith { if (it < insertAt) it else it + added }
                _state.update { current ->
                    current.copy(
                        isBusy = false,
                        isDirty = true,
                        pageCount = current.pageCount + added,
                        selected = (insertAt until insertAt + added).toSet(),
                        thumbs = PageOrder.remap(current.thumbs, positions),
                        generation = current.generation + 1,
                        appended = current.appended + uri.toString(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false) }
                _messages.emit(errorText(e, R.string.pages_error))
            }
        }
    }

    fun appendFromLibrary(item: DocumentWithTags) =
        append(item.document.uri.toUri(), item.document.displayName)

    fun appendFromFile(uri: Uri) {
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { runCatching { repo.fileName(uri) }.getOrDefault("PDF") }
            append(uri, name)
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
            // NonCancellable: the file is created already, finish or clean it up.
            withContext(NonCancellable) {
                try {
                    val (pages, cover) = withContext(dispatcher) {
                        val doc = requireDocument()
                        files.openForWrite(output).use { doc.saveTo(it, SaveFlags.NO_INCREMENTAL) }
                        doc.pageCount to renderPage(0, thumbnails.widthPx)
                    }
                    val stored = repo.rememberPicked(output)
                    if (cover != null) {
                        saveCover(stored.hash, cover)
                        repo.updatePreview(stored.hash, pages)
                    } else {
                        repo.updatePageCount(stored.hash, pages)
                    }
                    _state.update { it.copy(isBusy = false, isDirty = false) }
                    _messages.emit(UiText.Res(R.string.pages_saved))
                    _saved.emit(Unit)
                } catch (e: Exception) {
                    withContext(Dispatchers.IO) { files.delete(output) }
                    _state.update { it.copy(isBusy = false) }
                    _messages.emit(errorText(e, R.string.pages_save_failed))
                }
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

    // Runs an edit on the document thread. Thumbs and selection follow their pages via positions.
    private fun edit(
        positions: Map<Int, Int>,
        keepSelection: Boolean = true,
        selectAll: Boolean = false,
        keepThumb: (Int) -> Boolean = { true },
        replaceDocument: ((PdfDocument) -> PdfDocument)? = null,
        block: (PdfDocument) -> Unit = {},
    ) {
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                val count = withContext(dispatcher + NonCancellable) {
                    val current = requireDocument()
                    if (replaceDocument != null) {
                        val next = replaceDocument(current)
                        document = next
                        current.close()
                    } else {
                        block(current)
                    }
                    requireDocument().pageCount
                }
                _state.update { current ->
                    val selected = when {
                        selectAll -> (0 until count).toSet()
                        keepSelection && replaceDocument == null -> current.selected.mapNotNull(positions::get).toSet()
                        else -> emptySet()
                    }
                    current.copy(
                        isBusy = false,
                        isDirty = true,
                        pageCount = count,
                        selected = selected,
                        thumbs = PageOrder.remap(current.thumbs.filterKeys(keepThumb), positions),
                        generation = current.generation + 1,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The document may be half edited, so redraw everything.
                _state.update { it.copy(isBusy = false, thumbs = emptyMap(), generation = it.generation + 1) }
                _messages.emit(errorText(e, R.string.pages_error))
            }
        }
    }

    private suspend fun saveCover(hash: String, cover: Bitmap) {
        try {
            thumbnails.save(hash, cover)
        } catch (e: IOException) {
            Log.w(TAG, "Thumbnail failed", e)
        }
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

    private fun renderPage(index: Int, widthPx: Int): Bitmap? {
        val doc = document ?: return null
        if (index !in 0 until doc.pageCount) return null
        return doc.openPage(index).use { page ->
            val (width, height) = PdfDocumentManager.bitmapSize(widthPx, page.size)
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
        fun create(source: Uri, displayName: String): PdfEditorViewModel
    }

    private companion object {
        const val TAG = "PdfEditorViewModel"
        const val THUMB_WIDTH = 180
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

// User-facing text for an editor failure, never the raw exception message.
internal fun errorText(error: Throwable, fallback: Int): UiText = when (error) {
    is AppendSourceException -> UiText.Res(R.string.pages_append_read, listOf(error.displayName))
    is PdfiumException -> when (error.errorCode) {
        PdfiumException.ERR_PASSWORD -> UiText.Res(R.string.pages_password)
        PdfiumException.ERR_FORMAT, PdfiumException.ERR_FILE -> UiText.Res(R.string.pages_cannot_open)
        else -> UiText.Res(fallback)
    }
    else -> UiText.Res(fallback)
}

fun suggestedEditedFileName(displayName: String): String {
    val base = displayName.substringBeforeLast('.', displayName).trim().ifEmpty { "document" }
    val safe = base.replace(Regex("""[\\/:*?"<>|]"""), " ").trim().ifEmpty { "document" }
    return "$safe-edited.pdf"
}
