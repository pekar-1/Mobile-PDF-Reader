package com.example.pdf_reader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.example.pdf_reader.data.db.AppDatabase
import com.example.pdf_reader.data.db.DocumentEntity
import com.example.pdf_reader.data.db.DocumentTagCrossRef
import com.example.pdf_reader.data.db.DocumentWithTags
import com.example.pdf_reader.data.db.TagEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.security.MessageDigest
import javax.inject.Inject

class LibraryRepositoryImpl @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val db: AppDatabase,
    private val thumbnails: ThumbnailStore,
) : LibraryRepository {
    private val dao = db.documentDao()

    // Not tied to a screen, so saving in onPause still finishes.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun observeDocuments(): Flow<List<DocumentWithTags>> = dao.observeAll()

    override suspend fun get(hash: String): DocumentEntity? = dao.get(hash)

    override suspend fun rememberPicked(uri: Uri): DocumentEntity {
        val (hash, name) = withContext(Dispatchers.IO) { sha256(uri) to displayName(uri) }
        return rememberDocument(hash, uri.toString(), name)
    }

    override suspend fun rememberDocument(hash: String, uri: String, name: String): DocumentEntity {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val existing = dao.get(hash)
            if (existing == null) {
                DocumentEntity(
                    hash = hash,
                    uri = uri,
                    displayName = name,
                    lastOpenedAt = now,
                    lastPageIndex = 0,
                    pageCount = 0,
                    thumbnailUpdatedAt = null,
                    isPinned = false,
                ).also { dao.insert(it) }
            } else {
                existing.copy(uri = uri, displayName = name, lastOpenedAt = now)
                    .also { dao.update(it) }
            }
        }
    }

    override suspend fun touchOpened(hash: String) = dao.touchOpened(hash, System.currentTimeMillis())

    override suspend fun updateLastPage(hash: String, pageIndex: Int) = dao.updateLastPage(hash, pageIndex)

    override fun saveLastPageAsync(hash: String, pageIndex: Int) {
        appScope.launch { dao.updateLastPage(hash, pageIndex) }
    }

    override suspend fun updatePreview(hash: String, pageCount: Int) {
        dao.updatePreview(hash, pageCount, System.currentTimeMillis())
    }

    override suspend fun updatePageCount(hash: String, pageCount: Int) {
        dao.updatePageCount(hash, pageCount)
    }

    override suspend fun setPinned(hash: String, isPinned: Boolean) = dao.setPinned(hash, isPinned)

    // Tags are shared by all documents and case-insensitive. Last chosen color wins.
    override suspend fun addTag(hash: String, raw: String, colorArgb: Int) {
        val tag = raw.trim()
        if (tag.isEmpty()) return
        db.withTransaction {
            dao.insertTagIfAbsent(TagEntity(tag, colorArgb))
            dao.updateTagColor(tag, colorArgb)
            dao.insertCrossRef(DocumentTagCrossRef(hash, tag))
        }
    }

    override suspend fun removeTag(hash: String, tag: String) {
        db.withTransaction {
            dao.deleteCrossRef(hash, tag)
            dao.deleteOrphanTags()
        }
    }

    // Only removes it from the library, the PDF file stays.
    override suspend fun removeDocument(hash: String) {
        val (document, isUriStillUsed) = db.withTransaction {
            val document = dao.get(hash)
            dao.deleteDocument(hash)
            dao.deleteOrphanTags()
            // The file changed under the same URI: the older row still needs the grant.
            document to (document != null && dao.countWithUri(document.uri) > 0)
        }
        if (document == null) return
        withContext(Dispatchers.IO) {
            thumbnails.delete(hash)
            if (isUriStillUsed) return@withContext
            // Saved copies also hold a write grant.
            val uri = document.uri.toUri()
            val resolver = appContext.contentResolver
            runCatching { resolver.releasePersistableUriPermission(uri, READ_WRITE) }
                .onFailure { runCatching { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        }
    }

    override suspend fun canRead(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            appContext.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun sha256(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw FileNotFoundException("Cannot read $uri")
        input.use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    override fun fileName(uri: Uri): String = displayName(uri)

    private fun displayName(uri: Uri): String {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    cursor.getString(index)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "PDF"
    }

    private companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
