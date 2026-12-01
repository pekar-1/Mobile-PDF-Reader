package com.example.pdf_reader.data

import android.net.Uri
import com.example.pdf_reader.data.db.DocumentEntity
import com.example.pdf_reader.data.db.DocumentWithTags
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeDocuments(): Flow<List<DocumentWithTags>>

    suspend fun get(hash: String): DocumentEntity?

    suspend fun rememberPicked(uri: Uri): DocumentEntity

    suspend fun rememberDocument(hash: String, uri: String, name: String): DocumentEntity

    suspend fun touchOpened(hash: String)

    suspend fun updateLastPage(hash: String, pageIndex: Int)

    // Fire and forget, survives the screen.
    fun saveLastPageAsync(hash: String, pageIndex: Int)

    suspend fun updatePreview(hash: String, pageCount: Int)

    suspend fun updatePageCount(hash: String, pageCount: Int)

    suspend fun setPinned(hash: String, isPinned: Boolean)

    suspend fun addTag(hash: String, raw: String, colorArgb: Int)

    suspend fun removeTag(hash: String, tag: String)

    suspend fun removeDocument(hash: String)

    suspend fun canRead(uri: Uri): Boolean

    fun fileName(uri: Uri): String
}
