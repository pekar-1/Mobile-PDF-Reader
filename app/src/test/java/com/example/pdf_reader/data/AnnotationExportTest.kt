package com.example.pdf_reader.data

import com.example.pdf_reader.data.db.AnnotationEntity
import com.example.pdf_reader.data.db.PageRect
import com.example.pdf_reader.pdfium.NormRect
import org.junit.Assert.assertEquals
import org.junit.Test

class AnnotationExportTest {
    private fun annotation(page: Int, text: String, note: String) = AnnotationEntity(
        hash = "h", pageIndex = page, x = 0f, y = 0f,
        rects = if (text.isEmpty()) emptyList() else listOf(PageRect(page, NormRect(0f, 0f, 1f, 0.1f))),
        startChar = null, endPageIndex = null, endChar = null,
        text = text, note = note, colorArgb = 0, createdAt = 0,
    )

    @Test
    fun shouldGroupByPageAndQuoteTextWhenExportingMarkdown() {
        val markdown = AnnotationExport.markdown(
            "Book.pdf",
            listOf(
                annotation(0, "First line\nSecond line", "My note\nsecond line"),
                annotation(0, "Only text", ""),
                annotation(2, "", "Page note"),
            ),
        )

        assertEquals(
            "# Book.pdf\n" +
                "\n## Page 1\n" +
                "\n> First line\n> Second line\n" +
                "\n**Note:** My note  \nsecond line\n" +
                "\n---\n" +
                "\n> Only text\n" +
                "\n## Page 3\n" +
                "\n**Note:** Page note\n",
            markdown,
        )
    }

    @Test
    fun shouldWriteOnlyTitleWhenThereAreNoAnnotations() {
        assertEquals("# Book.pdf\n", AnnotationExport.markdown("Book.pdf", emptyList()))
    }
}
