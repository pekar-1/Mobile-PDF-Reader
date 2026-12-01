package com.example.pdf_reader.pdfium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TocEntryTest {
    @Test
    fun shouldKeepColonsInTitleWhenParsing() {
        assertEquals(TocEntry("Chapter 1: Intro", 4, 2), TocEntry.parse("2:4:Chapter 1: Intro"))
    }

    @Test
    fun shouldKeepEntryWithoutTargetWhenPageIsMinusOne() {
        assertEquals(TocEntry("Web", -1, 0), TocEntry.parse("0:-1:Web"))
    }

    @Test
    fun shouldRejectEntryWhenFormatIsBroken() {
        assertNull(TocEntry.parse("garbage"))
        assertNull(TocEntry.parse("x:1:Title"))
    }
}
