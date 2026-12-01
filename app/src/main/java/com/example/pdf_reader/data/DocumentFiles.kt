package com.example.pdf_reader.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.pdfium.PdfDocumentManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject

// Opens PDFs behind content:// or file:// URIs.
interface DocumentFiles {
    suspend fun openManager(uri: Uri): PdfDocumentManager

    fun openDocument(uri: Uri): PdfDocument

    // Truncates the file.
    fun openForWrite(uri: Uri): ParcelFileDescriptor

    // Removes a file this app created, e.g. after a failed save.
    fun delete(uri: Uri): Boolean
}

class ContentDocumentFiles @Inject constructor(
    @ApplicationContext context: Context,
) : DocumentFiles {
    private val resolver = context.applicationContext.contentResolver

    override suspend fun openManager(uri: Uri): PdfDocumentManager =
        PdfDocumentManager.open { openForRead(uri) }

    override fun openDocument(uri: Uri): PdfDocument =
        openForRead(uri).use { PdfDocument.open(it) } // fd is dup'ed natively.

    override fun openForWrite(uri: Uri): ParcelFileDescriptor {
        // Some providers reject "wt"; "rwt" also truncates.
        val pfd = try {
            resolver.openFileDescriptor(uri, "wt")
        } catch (_: IllegalArgumentException) {
            resolver.openFileDescriptor(uri, "rwt")
        } catch (_: FileNotFoundException) {
            resolver.openFileDescriptor(uri, "rwt")
        }
        return pfd ?: throw FileNotFoundException("Cannot write $uri")
    }

    override fun delete(uri: Uri): Boolean = runCatching {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            File(requireNotNull(uri.path)).delete()
        } else {
            DocumentsContract.deleteDocument(resolver, uri)
        }
    }.getOrDefault(false)

    private fun openForRead(uri: Uri): ParcelFileDescriptor =
        resolver.openFileDescriptor(uri, "r") ?: throw FileNotFoundException("Cannot open $uri")
}
