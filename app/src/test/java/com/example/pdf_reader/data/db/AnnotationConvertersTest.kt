package com.example.pdf_reader.data.db

import com.example.pdf_reader.pdfium.NormRect
import org.junit.Assert.assertEquals
import org.junit.Test

class AnnotationConvertersTest {
    private val converters = AnnotationConverters()

    @Test
    fun shouldReadBackSameRectsWhenSavedOnManyPages() {
        val rects = listOf(
            PageRect(0, NormRect(0.1f, 0.2f, 0.9f, 0.25f)),
            PageRect(1, NormRect(0f, 0.0001f, 1f, 0.123456f)),
        )

        val restored = converters.stringToRects(converters.rectsToString(rects))

        assertEquals(rects, restored)
    }

    @Test
    fun shouldGiveEmptyListWhenNoteHasNoRects() {
        assertEquals("", converters.rectsToString(emptyList()))
        assertEquals(emptyList<PageRect>(), converters.stringToRects(""))
    }
}
