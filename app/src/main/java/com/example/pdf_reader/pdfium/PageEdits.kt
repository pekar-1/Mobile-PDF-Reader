package com.example.pdf_reader.pdfium

// In-memory page edits. Nothing here writes the source file.
// Next edits (delete, reorder, …) belong as another function in this object.
object PageEdits {
    // Empty selection rotates every page. Rotation is 0..3 quarter-turns.
    fun rotateQuarter(document: PdfDocument, selected: Set<Int>) {
        val count = document.pageCount
        val targets = if (selected.isEmpty()) {
            0 until count
        } else {
            selected.filter { it in 0 until count }.sorted()
        }
        for (index in targets) {
            document.openPage(index).use { page ->
                page.rotation = (page.rotation + 1) and 3
            }
        }
    }

    // Selected pages, in document order, copied into a new document.
    // [source] stays open. Caller closes it when the new document replaces it.
    fun extract(source: PdfDocument, selected: Set<Int>): PdfDocument {
        val count = source.pageCount
        val indices = selected.filter { it in 0 until count }.sorted()
        require(indices.isNotEmpty()) { "Select pages to extract" }
        val dest = PdfDocument.createNew()
        try {
            dest.importPages(source, indices.joinToString(",") { (it + 1).toString() })
            if (dest.pageCount == 0) error("Extract produced no pages")
            return dest
        } catch (e: Exception) {
            dest.close()
            throw e
        }
    }
}
