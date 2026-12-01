package com.example.pdf_reader

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.pdf_reader.pdfium.PageEdits
import com.example.pdf_reader.pdfium.PageOrder
import com.example.pdf_reader.pdfium.PdfDocument
import com.example.pdf_reader.pdfium.SaveFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PageEditsTest {
    private val pages = listOf("Page A", "Page B", "Page C", "Page D")
    private lateinit var cacheDir: File
    private lateinit var source: File

    @Before
    fun setUp() {
        cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        source = File(cacheDir, "edits.pdf").apply { writeBytes(TestPdfs.build(pages)) }
    }

    private fun PdfDocument.texts(): List<String> = (0 until pageCount).map { index ->
        openPage(index).use { page -> page.openTextPage().use { it.text().trim() } }
    }

    private fun saveAndReopen(doc: PdfDocument, name: String): List<String> {
        val output = File(cacheDir, name)
        doc.saveTo(output, SaveFlags.NO_INCREMENTAL)
        return PdfDocument.open(output).use { it.texts() }
    }

    @Test
    fun shouldDeletePagesWhenSelected() {
        PdfDocument.open(source).use { doc ->
            PageEdits.deletePages(doc, setOf(0, 2))
            assertEquals(listOf("Page B", "Page D"), saveAndReopen(doc, "deleted.pdf"))
        }
    }

    @Test
    fun shouldRefuseWhenDeletingEveryPage() {
        PdfDocument.open(source).use { doc ->
            assertThrows(IllegalArgumentException::class.java) {
                PageEdits.deletePages(doc, setOf(0, 1, 2, 3))
            }
            assertEquals(4, doc.pageCount)
        }
    }

    @Test
    fun shouldMovePagesWhenReordered() {
        PdfDocument.open(source).use { doc ->
            PageEdits.reorder(doc, PageOrder.moved(doc.pageCount, setOf(2, 3), -1))
            assertEquals(listOf("Page A", "Page C", "Page D", "Page B"), saveAndReopen(doc, "moved.pdf"))
        }
    }

    @Test
    fun shouldKeepImportedPagesWhenSourceIsClosedBeforeSave() {
        val output = PdfDocument.createNew().use { dest ->
            PdfDocument.open(source).use { dest.importPages(it, "2,4") }
            saveAndReopen(dest, "imported.pdf")
        }
        assertEquals(listOf("Page B", "Page D"), output)
    }
}
