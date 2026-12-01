package com.example.pdf_reader.ui.reader.annotations

import com.example.pdf_reader.data.db.AnnotationEntity
import com.example.pdf_reader.data.db.PageRect
import com.example.pdf_reader.pdfium.NormRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnotationHitTest {
    private fun annotation(id: Long, page: Int, x: Float, y: Float, rects: List<PageRect> = emptyList()) =
        AnnotationEntity(
            id = id, hash = "h", pageIndex = page, x = x, y = y, rects = rects,
            startChar = null, endPageIndex = null, endChar = null,
            text = "", note = "n", colorArgb = 0, createdAt = 0,
        )

    private val highlight = annotation(
        id = 1, page = 0, x = 0.1f, y = 0.1f,
        rects = listOf(PageRect(0, NormRect(0.1f, 0.1f, 0.9f, 0.15f)), PageRect(1, NormRect(0.1f, 0f, 0.5f, 0.05f))),
    )
    private val pin = annotation(id = 2, page = 0, x = 0.5f, y = 0.12f)

    @Test
    fun shouldFindHighlightWhenTapIsInsideAnyOfItsRects() {
        val list = listOf(highlight)

        assertEquals(highlight, list.hitTest(0, 0.2f, 0.12f, pageAspect = 1.4f))
        assertEquals(highlight, list.hitTest(1, 0.3f, 0.02f, pageAspect = 1.4f))
    }

    @Test
    fun shouldPreferPinWhenPinLiesOnHighlight() {
        assertEquals(pin, listOf(highlight, pin).hitTest(0, 0.52f, 0.12f, pageAspect = 1.4f))
    }

    @Test
    fun shouldFindNothingWhenTapIsOnOtherPageOrFarAway() {
        val list = listOf(highlight, pin)

        assertNull(list.hitTest(2, 0.5f, 0.12f, pageAspect = 1.4f))
        assertNull(list.hitTest(0, 0.5f, 0.5f, pageAspect = 1.4f))
    }
}
