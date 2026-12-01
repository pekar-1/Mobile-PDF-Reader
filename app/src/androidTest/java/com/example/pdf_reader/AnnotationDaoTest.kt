package com.example.pdf_reader

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.pdf_reader.data.db.AnnotationEntity
import com.example.pdf_reader.data.db.AppDatabase
import com.example.pdf_reader.data.db.DocumentEntity
import com.example.pdf_reader.data.db.PageRect
import com.example.pdf_reader.pdfium.NormRect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnnotationDaoTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            db.documentDao().insert(DocumentEntity("a", "content://a", "A.pdf", 0, 0, 3, null, false))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun highlight(page: Int, y: Float) = AnnotationEntity(
        hash = "a", pageIndex = page, x = 0.1f, y = y,
        rects = listOf(PageRect(page, NormRect(0.1f, y, 0.9f, y + 0.05f))),
        startChar = 0, endPageIndex = page, endChar = 4,
        text = "Hello", note = "", colorArgb = 1, createdAt = 0,
    )

    @Test
    fun shouldListByPositionAndUpdateInPlaceWhenSavedAgain() = runBlocking {
        val dao = db.annotationDao()
        dao.upsert(highlight(page = 2, y = 0.1f))
        dao.upsert(highlight(page = 0, y = 0.5f))
        dao.upsert(highlight(page = 0, y = 0.2f))

        val saved = dao.observe("a").first()
        assertEquals(listOf(0 to 0.2f, 0 to 0.5f, 2 to 0.1f), saved.map { it.pageIndex to it.y })

        dao.upsert(saved.first().copy(note = "Important"))
        val updated = dao.observe("a").first()
        assertEquals(3, updated.size)
        assertEquals("Important", updated.first().note)
        assertEquals(saved.first().rects, updated.first().rects)
    }

    @Test
    fun shouldDeleteAnnotationsWhenDocumentIsRemoved() = runBlocking {
        db.annotationDao().upsert(highlight(page = 0, y = 0.1f))

        db.documentDao().deleteDocument("a")

        assertTrue(db.annotationDao().observe("a").first().isEmpty())
    }
}
