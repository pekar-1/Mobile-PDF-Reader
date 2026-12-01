package com.example.pdf_reader

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.pdf_reader.data.AnnotationExport
import com.example.pdf_reader.data.db.AnnotationEntity
import com.example.pdf_reader.data.db.PageRect
import com.example.pdf_reader.pdfium.NormRect
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// On the device: org.json is part of Android, on the plain JVM it is only a stub.
@RunWith(AndroidJUnit4::class)
class AnnotationJsonExportTest {
    @Test
    fun shouldKeepTextNoteRectsAndColorWhenExportingJson() {
        val highlight = AnnotationEntity(
            hash = "abc", pageIndex = 1, x = 0.1f, y = 0.2f,
            rects = listOf(PageRect(1, NormRect(0.1f, 0.2f, 0.9f, 0.25f))),
            startChar = 3, endPageIndex = 1, endChar = 9,
            text = "Quote \"with\" marks", note = "Line 1\nLine 2", colorArgb = 0xFFFFD54F.toInt(), createdAt = 42,
        )
        val pin = highlight.copy(rects = emptyList(), startChar = null, endPageIndex = null, endChar = null, text = "")

        val root = JSONObject(AnnotationExport.json("Book.pdf", listOf(highlight, pin)))

        assertEquals("Book.pdf", root.getString("document"))
        assertEquals("abc", root.getString("hash"))
        val items = root.getJSONArray("annotations")
        assertEquals(2, items.length())
        val first = items.getJSONObject(0)
        assertEquals("highlight", first.getString("type"))
        assertEquals(1, first.getInt("page"))
        assertEquals("Quote \"with\" marks", first.getString("text"))
        assertEquals("Line 1\nLine 2", first.getString("note"))
        assertEquals("#FFD54F", first.getString("color"))
        assertEquals(3, first.getInt("startChar"))
        assertEquals(0.9, first.getJSONArray("rects").getJSONObject(0).getDouble("right"), 1e-6)
        val second = items.getJSONObject(1)
        assertEquals("note", second.getString("type"))
        assertTrue(second.isNull("startChar"))
    }
}
