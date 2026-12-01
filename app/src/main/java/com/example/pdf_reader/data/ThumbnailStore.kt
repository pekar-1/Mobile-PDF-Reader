package com.example.pdf_reader.data

import android.content.Context
import android.graphics.Bitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

interface ThumbnailStore {
    val widthPx: Int

    fun file(hash: String): File

    suspend fun save(hash: String, image: Bitmap)

    fun delete(hash: String)
}

class FileThumbnailStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : ThumbnailStore {
    override val widthPx: Int = WIDTH_PX

    override fun file(hash: String): File =
        File(File(context.filesDir, DIR).apply { mkdirs() }, "$hash.jpg")

    override suspend fun save(hash: String, image: Bitmap) = withContext(Dispatchers.IO) {
        FileOutputStream(file(hash)).use { image.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        Unit
    }

    override fun delete(hash: String) {
        file(hash).delete()
    }

    private companion object {
        const val WIDTH_PX = 288
        const val JPEG_QUALITY = 82
        const val DIR = "thumbs"
    }
}
