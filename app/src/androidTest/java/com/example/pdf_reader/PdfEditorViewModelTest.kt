package com.example.pdf_reader

import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.pdf_reader.data.ContentDocumentFiles
import com.example.pdf_reader.data.DocumentFiles
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.ThumbnailStore
import com.example.pdf_reader.data.db.DocumentEntity
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.ui.UiText
import com.example.pdf_reader.ui.editor.PdfEditorUi
import com.example.pdf_reader.ui.editor.PdfEditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
class PdfEditorViewModelTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = ViewModelStore()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val messages = CopyOnWriteArrayList<UiText>()
    private val repo = RememberingRepository()
    private lateinit var source: File

    @Before
    fun setUp() {
        source = pdf("editor-source.pdf", "Page A", "Page B", "Page C", "Page D")
    }

    @After
    fun tearDown() {
        store.clear()
        scope.cancel()
    }

    private fun pdf(name: String, vararg pages: String): File =
        File(context.cacheDir, name).apply { writeBytes(TestPdfs.build(pages.toList())) }

    private fun editor(files: DocumentFiles = ContentDocumentFiles(context)): PdfEditorViewModel {
        val factory = viewModelFactory {
            initializer { PdfEditorViewModel(Uri.fromFile(source), "Source", repo, files, NoThumbnails) }
        }
        val model = ViewModelProvider.create(store, factory)[PdfEditorViewModel::class]
        scope.launch { model.messages.collect { messages += it } }
        awaitState(model) { it.isReady }
        return model
    }

    private fun awaitState(model: PdfEditorViewModel, condition: (PdfEditorUi) -> Boolean): PdfEditorUi {
        repeat(200) {
            val state = model.state.value
            if (condition(state)) return state
            Thread.sleep(25)
        }
        throw AssertionError("State not reached: ${model.state.value}")
    }

    private fun awaitMessage(): UiText {
        repeat(200) {
            messages.firstOrNull()?.let { return it }
            Thread.sleep(25)
        }
        throw AssertionError("No message")
    }

    private fun texts(file: File): List<String> = PdfDocument.open(file).use { doc ->
        (0 until doc.pageCount).map { index ->
            doc.openPage(index).use { page -> page.openTextPage().use { it.text().trim() } }
        }
    }

    @Test
    fun shouldInsertPagesAfterSelectionWhenAppending() {
        val extra = pdf("editor-extra.pdf", "Page X", "Page Y")
        val output = File(context.cacheDir, "editor-out.pdf").apply { delete() }
        val model = editor()

        model.toggle(1)
        model.append(Uri.fromFile(extra), "Extra")
        val appended = awaitState(model) { it.pageCount == 6 && !it.isBusy }
        assertEquals(setOf(2, 3), appended.selected)

        model.save(Uri.fromFile(output))
        awaitState(model) { !it.isDirty && !it.isBusy }

        assertEquals(listOf("Page A", "Page B", "Page X", "Page Y", "Page C", "Page D"), texts(output))
        assertEquals(listOf(Uri.fromFile(output)), repo.remembered)
    }

    @Test
    fun shouldDeleteOutputWhenSaveFails() {
        val output = File(context.cacheDir, "editor-broken.pdf").apply { writeText("") }
        val model = editor(ReadOnlyOutput(ContentDocumentFiles(context)))

        model.save(Uri.fromFile(output))
        awaitMessage()

        assertFalse(output.exists())
        assertTrue(repo.remembered.isEmpty())
    }

    @Test
    fun shouldReportFileNameWhenAppendedFileCannotBeRead() {
        val model = editor()

        model.append(Uri.fromFile(File(context.cacheDir, "missing.pdf")), "Missing.pdf")

        assertEquals(UiText.Res(R.string.pages_append_read, listOf("Missing.pdf")), awaitMessage())
        assertEquals(4, model.state.value.pageCount)
    }
}

// Write fails: the descriptor is read-only.
private class ReadOnlyOutput(private val real: DocumentFiles) : DocumentFiles by real {
    override fun openForWrite(uri: Uri): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(requireNotNull(uri.path)), ParcelFileDescriptor.MODE_READ_ONLY)
}

private object NoThumbnails : ThumbnailStore {
    override val widthPx = 64
    override fun file(hash: String) = File("/dev/null")
    override suspend fun save(hash: String, image: Bitmap) = Unit
    override fun delete(hash: String) = Unit
}

private class RememberingRepository : LibraryRepository {
    val remembered = CopyOnWriteArrayList<Uri>()

    override fun observeDocuments(): Flow<List<DocumentWithTags>> = flowOf(emptyList())
    override suspend fun get(hash: String): DocumentEntity? = null
    override suspend fun rememberPicked(uri: Uri): DocumentEntity {
        remembered += uri
        return DocumentEntity("hash", uri.toString(), "Out", 0, 0, 0, null, false)
    }
    override suspend fun rememberDocument(hash: String, uri: String, name: String) = error("unused")
    override suspend fun touchOpened(hash: String) = Unit
    override suspend fun updateLastPage(hash: String, pageIndex: Int) = Unit
    override fun saveLastPageAsync(hash: String, pageIndex: Int) = Unit
    override suspend fun updatePreview(hash: String, pageCount: Int) = Unit
    override suspend fun updatePageCount(hash: String, pageCount: Int) = Unit
    override suspend fun setPinned(hash: String, isPinned: Boolean) = Unit
    override suspend fun addTag(hash: String, raw: String, colorArgb: Int) = Unit
    override suspend fun removeTag(hash: String, tag: String) = Unit
    override suspend fun removeDocument(hash: String) = Unit
    override suspend fun canRead(uri: Uri) = true
    override fun fileName(uri: Uri) = "PDF"
}
