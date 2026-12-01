package com.example.pdf_reader.ui.library

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pdf_reader.R
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.data.MergeDestinationException
import com.example.pdf_reader.data.MergeEmptyException
import com.example.pdf_reader.data.MergeInput
import com.example.pdf_reader.data.MergeSourceException
import com.example.pdf_reader.data.PdfMerger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class MergeViewModel @Inject constructor(
    application: Application,
    private val repo: LibraryRepository,
    private val merger: PdfMerger,
) : AndroidViewModel(application) {
    private val _session = MutableStateFlow<MergeSession?>(null)
    val session: StateFlow<MergeSession?> = _session.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    val documents: StateFlow<List<DocumentWithTags>> = repo.observeDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun start(item: DocumentWithTags) {
        if (_session.value?.saving == true) return
        val hash = item.document.hash
        _session.value = MergeSession(
            step = MergeStep.Pick,
            anchorKey = hash,
            anchorName = item.document.displayName,
            selected = setOf(hash),
            extras = emptyList(),
            order = listOf(hash),
            saving = false,
        )
    }

    fun back() {
        val session = _session.value ?: return
        if (session.saving) return
        _session.value = when (session.step) {
            MergeStep.Order -> session.copy(step = MergeStep.Pick)
            MergeStep.Pick -> null
        }
    }

    fun toggle(key: String) {
        val session = _session.value ?: return
        if (session.saving || session.step != MergeStep.Pick) return
        _session.value = session.copy(
            selected = toggleMergeSelection(session.selected, session.anchorKey, key),
        )
    }

    fun addFromFile(uri: Uri) {
        val current = _session.value ?: return
        if (current.saving || current.step != MergeStep.Pick) return
        viewModelScope.launch {
            val session = _session.value ?: return@launch
            if (session.saving || session.step != MergeStep.Pick) return@launch
            val uriString = uri.toString()
            val libraryHit = documents.value.firstOrNull { it.document.uri == uriString }
            if (libraryHit != null) {
                _session.value = session.copy(selected = session.selected + libraryHit.document.hash)
                return@launch
            }
            val existing = session.extras.firstOrNull { it.uri == uriString }
            if (existing != null) {
                _session.value = session.copy(selected = session.selected + existing.key)
                return@launch
            }
            val name = withContext(Dispatchers.IO) { repo.fileName(uri) }
            val extra = MergeExtra(key = "file:$uriString", uri = uriString, displayName = name)
            val latest = _session.value ?: return@launch
            _session.value = latest.copy(
                extras = latest.extras + extra,
                selected = latest.selected + extra.key,
            )
        }
    }

    fun continueToOrder() {
        val session = _session.value ?: return
        if (session.saving || session.selected.size < 2) return
        val docs = documents.value
        val visual = visualMergeKeys(
            pinnedHashes = docs.filter { it.document.pinned }.map { it.document.hash },
            recentHashes = docs.filter { !it.document.pinned }.map { it.document.hash },
            extraKeys = session.extras.map { it.key },
        )
        _session.value = session.copy(
            step = MergeStep.Order,
            order = initialMergeOrder(session.anchorKey, session.selected, visual),
        )
    }

    fun move(key: String, delta: Int) {
        val session = _session.value ?: return
        if (session.saving || session.step != MergeStep.Order) return
        _session.value = session.copy(order = moveMergeItem(session.order, key, delta))
    }

    fun save(output: Uri) {
        val session = _session.value ?: return
        if (session.saving || session.step != MergeStep.Order || session.order.size < 2) return
        val outputString = output.toString()
        val inputs = resolve(session)
        if (inputs == null) {
            viewModelScope.launch { _messages.emit(text(R.string.merge_error)) }
            return
        }
        if (inputs.any { it.uri.toString() == outputString }) {
            viewModelScope.launch { _messages.emit(text(R.string.merge_same_file)) }
            return
        }
        _session.value = session.copy(saving = true)
        viewModelScope.launch {
            try {
                val pages = withContext(Dispatchers.IO) {
                    merger.mergeInto(inputs, output)
                }
                val document = repo.rememberPicked(output)
                repo.updatePageCount(document.hash, pages)
                _session.value = null
                _messages.emit(text(R.string.merge_saved))
            } catch (e: CancellationException) {
                throw e
            } catch (_: MergeDestinationException) {
                _messages.emit(text(R.string.merge_same_file))
            } catch (e: MergeSourceException) {
                _messages.emit(text(R.string.merge_error_read, e.displayName))
            } catch (_: MergeEmptyException) {
                _messages.emit(text(R.string.merge_empty_result))
            } catch (e: Exception) {
                _messages.emit(e.message?.takeIf { it.isNotBlank() } ?: text(R.string.merge_error))
            } finally {
                _session.value = _session.value?.copy(saving = false)
            }
        }
    }

    private fun resolve(session: MergeSession): List<MergeInput>? {
        val byKey = buildMap {
            documents.value.forEach { item ->
                put(item.document.hash, item.document.displayName to item.document.uri)
            }
            session.extras.forEach { put(it.key, it.displayName to it.uri) }
        }
        return session.order.map { key ->
            val (name, uri) = byKey[key] ?: return null
            MergeInput(name, uri.toUri())
        }
    }

    private fun text(id: Int, vararg args: Any): String =
        getApplication<Application>().getString(id, *args)
}
