package com.example.pdf_reader.ui.editor

import com.example.pdf_reader.R
import com.example.pdf_reader.pdfium.PdfiumException
import com.example.pdf_reader.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorTextTest {
    @Test
    fun shouldNameSourceWhenAppendFails() {
        val error = AppendSourceException("Notes.pdf", RuntimeException())
        assertEquals(UiText.Res(R.string.pages_append_read, listOf("Notes.pdf")), errorText(error, R.string.pages_error))
    }

    @Test
    fun shouldAskForPasswordWhenPdfIsEncrypted() {
        val error = PdfiumException("open", PdfiumException.ERR_PASSWORD)
        assertEquals(UiText.Res(R.string.pages_password), errorText(error, R.string.pages_error))
    }

    @Test
    fun shouldUseFallbackInsteadOfRawMessageWhenErrorIsUnknown() {
        val error = IllegalStateException("Document is closed")
        assertEquals(UiText.Res(R.string.pages_save_failed), errorText(error, R.string.pages_save_failed))
    }

    @Test
    fun shouldReplaceUnsafeCharsWhenSuggestingFileName() {
        assertEquals("a b-edited.pdf", suggestedEditedFileName("a/b.pdf"))
        assertEquals("document-edited.pdf", suggestedEditedFileName(".pdf"))
    }
}
