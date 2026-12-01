package com.example.pdf_reader.ui.library

import android.net.Uri
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.db.DocumentEntity
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.data.db.TagEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val repo = FakeLibraryRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun shouldFilterDocumentsWhenQueryMatchesNameOrTag() = runTest(UnconfinedTestDispatcher()) {
        repo.documents.value = listOf(
            item("a", "Algebra.pdf"),
            item("b", "Notes.pdf", tags = listOf("algebra")),
            item("c", "Physics.pdf"),
        )
        val viewModel = LibraryViewModel(repo)
        val job = launch { viewModel.documents.collect {} }

        viewModel.query.value = " ALGEBRA "

        assertEquals(listOf("a", "b"), viewModel.documents.value.map { it.document.hash })
        job.cancel()
    }

    @Test
    fun shouldRemoveDocumentWhenRemovalConfirmed() {
        val viewModel = LibraryViewModel(repo)
        viewModel.requestRemove(item("a", "A.pdf"))

        viewModel.confirmRemove()

        assertEquals(listOf("a"), repo.removed)
        assertNull(viewModel.removal.value)
    }

    @Test
    fun shouldKeepDocumentWhenRemovalDismissed() {
        val viewModel = LibraryViewModel(repo)
        viewModel.requestRemove(item("a", "A.pdf"))

        viewModel.dismissRemove()
        viewModel.confirmRemove()

        assertEquals(emptyList<String>(), repo.removed)
    }

    @Test
    fun shouldPinDocumentWhenToggled() {
        val viewModel = LibraryViewModel(repo)

        viewModel.togglePinned("a", true)

        assertEquals(mapOf("a" to true), repo.pinned)
    }

    private fun item(hash: String, name: String, tags: List<String> = emptyList()) = DocumentWithTags(
        document = DocumentEntity(
            hash = hash,
            uri = "content://$hash",
            displayName = name,
            lastOpenedAt = 0,
            lastPageIndex = 0,
            pageCount = 1,
            thumbnailUpdatedAt = null,
            isPinned = false,
        ),
        tags = tags.map { TagEntity(it, 0) },
    )
}

private class FakeLibraryRepository : LibraryRepository {
    val documents = MutableStateFlow<List<DocumentWithTags>>(emptyList())
    val removed = mutableListOf<String>()
    val pinned = mutableMapOf<String, Boolean>()

    override fun observeDocuments(): Flow<List<DocumentWithTags>> = documents
    override suspend fun get(hash: String): DocumentEntity? = null
    override suspend fun rememberPicked(uri: Uri): DocumentEntity = error("unused")
    override suspend fun rememberDocument(hash: String, uri: String, name: String): DocumentEntity = error("unused")
    override suspend fun touchOpened(hash: String) = Unit
    override suspend fun updateLastPage(hash: String, pageIndex: Int) = Unit
    override fun saveLastPageAsync(hash: String, pageIndex: Int) = Unit
    override suspend fun updatePreview(hash: String, pageCount: Int) = Unit
    override suspend fun updatePageCount(hash: String, pageCount: Int) = Unit
    override suspend fun setPinned(hash: String, isPinned: Boolean) {
        pinned[hash] = isPinned
    }
    override suspend fun addTag(hash: String, raw: String, colorArgb: Int) = Unit
    override suspend fun removeTag(hash: String, tag: String) = Unit
    override suspend fun removeDocument(hash: String) {
        removed += hash
    }
    override suspend fun canRead(uri: Uri): Boolean = true
    override fun fileName(uri: Uri): String = ""
}
