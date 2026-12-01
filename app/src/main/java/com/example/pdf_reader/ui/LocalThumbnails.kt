package com.example.pdf_reader.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.pdf_reader.data.ThumbnailStore

val LocalThumbnailStore = staticCompositionLocalOf<ThumbnailStore> { error("No ThumbnailStore provided") }
