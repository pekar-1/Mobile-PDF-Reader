package com.example.pdf_reader.ui.pages

import android.app.Application
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pdf_reader.R
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.pdfium.PageEdits
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.pdfium.PdfDocumentManager
import com.example.pdf_reader.pdfium.PdfRenderCancelToken
import com.example.pdf_reader.pdfium.PdfRenderResult
import com.example.pdf_reader.pdfium.SaveFlags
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
import java.io.FileNotFoundException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class PageEditorUi(
    val ready: Boolean = false,
    val failed: String? = null,
    val pageCount: Int = 0,
    val selected: Set<Int> = emptySet(),
    val thumbs: Map<Int, ImageBitmap> = emptyMap(),
    val generation: Int = 0,
    val busy: Boolean = false,
)

class PageEditorViewModel(
    application: Application,
    private val source: Uri,
    val displayName: String,
) : AndroidViewModel(application) {
    private val repo = LibraryRepository.get(application)
    private val closed = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pdfium-pages").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private var document: PdfDocument? = null
    private val thumbJobs = HashSet<Pair<Int, Int>>()

    private val _state = MutableStateFlow(PageEditorUi())
    val state = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved = _saved.asSharedFlow()

    init {
        viewModelScope.launch {
            try {
                val count = withContext(dispatcher + NonCancellable) { openDocument() }
                if (closed.get()) return@launch
                if (count <= 0) {
                    _state.value = PageEditorUi(failed = text(R.string.pages_error))
                } else {
                    _state.value = PageEditorUi(ready = true, pageCount = count)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!closed.get()) {
                    _state.value = PageEditorUi(
                        failed = e.message?.takeIf { it.isNotBlank() } ?: text(R.string.pages_cannot_open),
                    )
                }
            }
        }
    }

    fun toggle(index: Int) {
        val ui = _state.value
        if (!ui.ready || ui.busy || index !in 0 until ui.pageCount) return
        _state.update { current ->
            val next = current.selected.toMutableSet()
            if (!next.add(index)) next.remove(index)
            current.copy(selected = next)
        }
    }

    fun ensureThumb(index: Int) {
        val ui = _state.value
        if (!ui.ready || ui.busy || index !in 0 until ui.pageCount || ui.thumbs.containsKey(index)) return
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
        if (!ui.ready || ui.busy) return
        val selected = ui.selected
        _state.update { it.copy(busy = true, thumbs = emptyMap(), generation = it.generation + 1) }
        viewModelScope.launch {
            try {
                withContext(dispatcher + NonCancellable) {
                    PageEdits.rotateQuarter(requireDocument(), selected)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.emit(e.message?.takeIf { it.isNotBlank() } ?: text(R.string.pages_error))
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun extract() {
        val ui = _state.value
        if (!ui.ready || ui.busy) return
        if (ui.selected.isEmpty()) {
            viewModelScope.launch { _messages.emit(text(R.string.pages_extract_need)) }
            return
        }
        val selected = ui.selected
        _state.update { it.copy(busy = true, thumbs = emptyMap(), generation = it.generation + 1) }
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
                        busy = false,
                        pageCount = count,
                        selected = emptySet(),
                        thumbs = emptyMap(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false) }
                _messages.emit(e.message?.takeIf { it.isNotBlank() } ?: text(R.string.pages_error))
            }
        }
    }

    fun save(output: Uri) {
        val ui = _state.value
        if (!ui.ready || ui.busy) return
        if (output == source) {
            viewModelScope.launch { _messages.emit(text(R.string.pages_same_file)) }
            return
        }
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val pages = withContext(dispatcher + NonCancellable) {
                    val doc = requireDocument()
                    val resolver = getApplication<Application>().contentResolver
                    val out = resolver.openFileDescriptor(output, "wt")
                        ?: throw FileNotFoundException(output.toString())
                    out.use { doc.saveTo(it, SaveFlags.NO_INCREMENTAL) }
                    doc.pageCount
                }
                val stored = repo.rememberPicked(output)
                repo.updatePageCount(stored.hash, pages)
                _messages.emit(text(R.string.pages_saved))
                _saved.emit(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.emit(e.message?.takeIf { it.isNotBlank() } ?: text(R.string.pages_error))
            } finally {
                _state.update { it.copy(busy = false) }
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
        val resolver = getApplication<Application>().contentResolver
        val input = resolver.openFileDescriptor(source, "r")
            ?: throw FileNotFoundException(source.toString())
        val opened = input.use { PdfDocument.open(it) }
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

    private fun text(id: Int): String = getApplication<Application>().getString(id)

    companion object {
        private const val THUMB_WIDTH = 180

        fun factory(uri: Uri, displayName: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PageEditorViewModel(this[APPLICATION_KEY]!!, uri, displayName)
            }
        }
    }
}

fun suggestedEditedFileName(displayName: String): String {
    val base = displayName.substringBeforeLast('.', displayName).trim().ifEmpty { "document" }
    val safe = base.replace(Regex("""[\\/:*?"<>|]"""), " ").trim().ifEmpty { "document" }
    return "$safe-edited.pdf"
}
