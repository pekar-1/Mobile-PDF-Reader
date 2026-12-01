package com.example.pdf_reader.data

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.pdfium.PdfDocumentManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import javax.inject.Inject

// Opens PDFs behind content:// or file:// URIs.
interface DocumentFiles {
    suspend fun openManager(uri: Uri): PdfDocumentManager

    fun openDocument(uri: Uri): PdfDocument

    fun openForWrite(uri: Uri): ParcelFileDescriptor
}

class ContentDocumentFiles @Inject constructor(
    @ApplicationContext context: Context,
) : DocumentFiles {
    private val resolver = context.applicationContext.contentResolver

    override suspend fun openManager(uri: Uri): PdfDocumentManager =
        PdfDocumentManager.open { openForRead(uri) }

    override fun openDocument(uri: Uri): PdfDocument =
        openForRead(uri).use { PdfDocument.open(it) } // fd is dup'ed natively.

    override fun openForWrite(uri: Uri): ParcelFileDescriptor =
        resolver.openFileDescriptor(uri, "wt") ?: throw FileNotFoundException("Cannot write $uri")

    private fun openForRead(uri: Uri): ParcelFileDescriptor =
        resolver.openFileDescriptor(uri, "r") ?: throw FileNotFoundException("Cannot open $uri")
}
