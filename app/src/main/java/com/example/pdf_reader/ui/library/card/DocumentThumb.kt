package com.example.pdf_reader.ui.library.card

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val ThumbWidth = 72.dp
private val ThumbHeight = 96.dp

@Composable
internal fun DocumentThumb(file: File, version: Long?, displayName: String) {
    val bitmap by produceState(initialValue = null as Bitmap?, file, version) {
        value = withContext(Dispatchers.IO) {
            version
                ?.takeIf { file.isFile }
                ?.let { BitmapFactory.decodeFile(file.path) }
        }
    }
    val thumbShape = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
    Box(
        Modifier
            .size(ThumbWidth, ThumbHeight)
            .clip(thumbShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            val letter =
                displayName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "P"
            Text(
                letter,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
