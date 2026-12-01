package com.example.pdf_reader.pdfium

import org.junit.Assert.assertEquals
import org.junit.Test

class PageOrderTest {
    @Test
    fun shouldMovePageBackWhenDeltaIsNegative() {
        assertEquals(listOf(0, 2, 1, 3), PageOrder.moved(4, setOf(2), -1))
    }

    @Test
    fun shouldMovePagesTogetherWhenTheyAreAdjacent() {
        assertEquals(listOf(0, 3, 1, 2), PageOrder.moved(4, setOf(1, 2), 1))
    }

    @Test
    fun shouldKeepOrderWhenSelectionIsAtEdge() {
        assertEquals(listOf(0, 1, 2), PageOrder.moved(3, setOf(0), -1))
        assertEquals(listOf(0, 1, 2), PageOrder.moved(3, setOf(1, 2), 1))
    }

    @Test
    fun shouldMoveOnlyFreePagesWhenOneIsBlocked() {
        // Page 0 is at the edge, page 2 can still step back.
        assertEquals(listOf(0, 2, 1, 3), PageOrder.moved(4, setOf(0, 2), -1))
    }

    @Test
    fun shouldMapOldIndicesToNewWhenReordered() {
        assertEquals(mapOf(0 to 0, 2 to 1, 1 to 2, 3 to 3), PageOrder.positions(listOf(0, 2, 1, 3)))
    }

    @Test
    fun shouldShiftLaterPagesWhenPagesAreDeleted() {
        assertEquals(mapOf(1 to 0, 3 to 1), PageOrder.afterDelete(4, setOf(0, 2)))
    }

    @Test
    fun shouldDropValuesWhenTheirPageIsDeleted() {
        val thumbs = mapOf(0 to "a", 1 to "b", 2 to "c")
        assertEquals(mapOf(0 to "b", 1 to "c"), PageOrder.remap(thumbs, PageOrder.afterDelete(3, setOf(0))))
    }
}
