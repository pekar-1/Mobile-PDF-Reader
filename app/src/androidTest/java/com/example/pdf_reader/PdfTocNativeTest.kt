package com.example.pdf_reader

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.pdf_reader.TestPdfs.Outline
import com.example.pdf_reader.pdfium.PdfDocumentManager
import com.example.pdf_reader.pdfium.TocEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

// Table of contents read through TocNative (PDF outline / bookmarks).
@RunWith(AndroidJUnit4::class)
class PdfTocNativeTest {

    private val cacheDir: File = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    private fun pdf(name: String, outlines: List<Outline>) = File(cacheDir, name).apply {
        writeBytes(TestPdfs.build(outlines = outlines))
    }

    @Test
    fun shouldListEntriesInReadingOrderWithDepthWhenOutlineIsNested() = runBlocking {
        val file = pdf(
            "toc.pdf",
            listOf(
                Outline("Intro", page = 0),
                Outline(
                    "Chapter: one", page = 1,
                    children = listOf(Outline("Part A", page = 1), Outline("Part B", page = 2)),
                ),
                Outline("No target", page = null),
            ),
        )

        val toc = PdfDocumentManager.open(file).use { it.tableOfContents() }

        assertEquals(
            listOf(
                TocEntry("Intro", 0, 0),
                TocEntry("Chapter: one", 1, 0),
                TocEntry("Part A", 1, 1),
                TocEntry("Part B", 2, 1),
                TocEntry("No target", -1, 0),
            ),
            toc,
        )
    }

    @Test
    fun shouldReturnEmptyListWhenDocumentHasNoOutline() = runBlocking {
        val toc = PdfDocumentManager.open(pdf("no_toc.pdf", emptyList())).use { it.tableOfContents() }

        assertTrue(toc.isEmpty())
    }
}
