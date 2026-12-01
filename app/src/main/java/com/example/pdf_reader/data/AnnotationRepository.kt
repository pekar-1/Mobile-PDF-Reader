package com.example.pdf_reader.data

import com.example.pdf_reader.data.db.AnnotationEntity
import kotlinx.coroutines.flow.Flow

interface AnnotationRepository {
    fun observe(hash: String): Flow<List<AnnotationEntity>>

    // Fire and forget, so a note saved right before leaving the reader is not lost.
    fun save(annotation: AnnotationEntity)

    fun delete(id: Long)
}
