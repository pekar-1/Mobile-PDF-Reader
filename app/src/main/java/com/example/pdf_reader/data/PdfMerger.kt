package com.example.pdf_reader.data

import android.net.Uri
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.pdfium.SaveFlags
import javax.inject.Inject

data class MergeInput(val displayName: String, val uri: Uri)

class MergeSourceException(val displayName: String, cause: Throwable) : Exception(cause)

class MergeDestinationException : Exception()

class MergeEmptyException : Exception()

// New document. Sources stay open until saveTo. Original files are not written.
class PdfMerger @Inject constructor(private val files: DocumentFiles) {
    fun mergeInto(sources: List<MergeInput>, output: Uri): Int {
        require(sources.size >= MIN_SOURCES) { "Need at least $MIN_SOURCES PDFs" }
        if (sources.any { it.uri == output }) throw MergeDestinationException()
        val opened = mutableListOf<PdfDocument>()
        PdfDocument.createNew().use { dest ->
            try {
                for (source in sources) {
                    val doc = try {
                        files.openDocument(source.uri)
                    } catch (e: Exception) {
                        throw MergeSourceException(source.displayName, e)
                    }
                    opened += doc
                    try {
                        dest.importPages(doc)
                    } catch (e: Exception) {
                        throw MergeSourceException(source.displayName, e)
                    }
                }
                if (dest.pageCount == 0) throw MergeEmptyException()
                files.openForWrite(output).use { dest.saveTo(it, SaveFlags.NO_INCREMENTAL) }
                return dest.pageCount
            } finally {
                opened.forEach { runCatching { it.close() } }
            }
        }
    }

    companion object {
        const val MIN_SOURCES = 2
    }
}
