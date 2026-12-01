package com.example.pdf_reader.data

import android.util.Log
import com.example.pdf_reader.data.db.AnnotationEntity
import com.example.pdf_reader.data.db.AppDatabase
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject

class AnnotationRepositoryImpl @Inject constructor(db: AppDatabase) : AnnotationRepository {
    private val dao = db.annotationDao()

    // E.g. the document was removed from the library meanwhile (foreign key fails).
    private val onError = CoroutineExceptionHandler { _, e -> Log.w(TAG, "Annotation write failed", e) }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + onError)

    override fun observe(hash: String): Flow<List<AnnotationEntity>> = dao.observe(hash)

    override fun save(annotation: AnnotationEntity) {
        appScope.launch { dao.upsert(annotation) }
    }

    override fun delete(id: Long) {
        appScope.launch { dao.delete(id) }
    }

    private companion object {
        const val TAG = "AnnotationRepository"
    }
}
