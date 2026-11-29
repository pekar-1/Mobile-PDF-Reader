package com.example.pdf_reader.pdfium

import android.content.Context
import android.net.Uri
import java.io.FileNotFoundException

data class MergeInput(val displayName: String, val uri: Uri)

class MergeSourceException(val displayName: String, cause: Throwable) : Exception(cause)

class MergeDestinationException : Exception()

class MergeEmptyException : Exception()

// New document. Sources stay open until saveTo. Original files are not written.
object PdfMerger {
    fun mergeInto(context: Context, sources: List<MergeInput>, output: Uri): Int {
        require(sources.size >= 2) { "Need at least two PDFs" }
        if (sources.any { it.uri == output }) throw MergeDestinationException()
        val resolver = context.contentResolver
        val opened = mutableListOf<PdfDocument>()
        PdfDocument.createNew().use { dest ->
            try {
                for (source in sources) {
                    val doc = try {
                        val input = resolver.openFileDescriptor(source.uri, "r")
                            ?: throw FileNotFoundException(source.uri.toString())
                        input.use { PdfDocument.open(it) }
                    } catch (e: MergeSourceException) {
                        throw e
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
                val out = resolver.openFileDescriptor(output, "wt")
                    ?: throw FileNotFoundException(output.toString())
                out.use { dest.saveTo(it, SaveFlags.NO_INCREMENTAL) }
                return dest.pageCount
            } finally {
                opened.forEach { runCatching { it.close() } }
            }
        }
    }
}
