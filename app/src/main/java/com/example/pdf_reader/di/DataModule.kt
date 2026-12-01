package com.example.pdf_reader.di

import android.content.Context
import com.example.pdf_reader.data.AnnotationRepository
import com.example.pdf_reader.data.AnnotationRepositoryImpl
import com.example.pdf_reader.data.ContentDocumentFiles
import com.example.pdf_reader.data.DocumentFiles
import com.example.pdf_reader.data.FileThumbnailStore
import com.example.pdf_reader.data.LibraryRepository
import com.example.pdf_reader.data.LibraryRepositoryImpl
import com.example.pdf_reader.data.ThumbnailStore
import com.example.pdf_reader.data.db.AppDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun libraryRepository(impl: LibraryRepositoryImpl): LibraryRepository

    @Binds
    @Singleton
    abstract fun annotationRepository(impl: AnnotationRepositoryImpl): AnnotationRepository

    @Binds
    @Singleton
    abstract fun documentFiles(impl: ContentDocumentFiles): DocumentFiles

    @Binds
    @Singleton
    abstract fun thumbnailStore(impl: FileThumbnailStore): ThumbnailStore

    companion object {
        @Provides
        @Singleton
        fun database(@ApplicationContext context: Context): AppDatabase = AppDatabase.build(context)
    }
}
