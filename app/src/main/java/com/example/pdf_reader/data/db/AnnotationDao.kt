package com.example.pdf_reader.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE hash = :hash ORDER BY pageIndex, y, createdAt")
    fun observe(hash: String): Flow<List<AnnotationEntity>>

    // id = 0 inserts a new row, any other id updates it.
    @Upsert
    suspend fun upsert(annotation: AnnotationEntity)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun delete(id: Long)
}
