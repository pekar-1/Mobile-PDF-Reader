package com.example.pdf_reader.pdfium

// In-memory page edits. Nothing here writes the source file.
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

    // Deletes from the end, so earlier indices stay valid. At least one page must stay.
    fun deletePages(document: PdfDocument, selected: Set<Int>) {
        val count = document.pageCount
        val indices = selected.filter { it in 0 until count }.sortedDescending()
        require(indices.size < count) { "Cannot delete every page" }
        indices.forEach(document::deletePage)
    }

    // order: old indices in their new positions, see PageOrder.
    fun reorder(document: PdfDocument, order: List<Int>) {
        require(order.sorted() == (0 until document.pageCount).toList()) { "Order must list every page once" }
        document.movePages(order.toIntArray(), 0)
    }

    // Copies every page of [source] in at insertAt. [source] can be closed afterwards.
    fun append(document: PdfDocument, source: PdfDocument, insertAt: Int): Int {
        val before = document.pageCount
        document.importPages(source, null, insertAt)
        return document.pageCount - before
    }
}
