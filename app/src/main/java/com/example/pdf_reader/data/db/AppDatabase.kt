package com.example.pdf_reader.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [DocumentEntity::class, TagEntity::class, DocumentTagCrossRef::class, AnnotationEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 3, to = 4)],
)
@TypeConverters(AnnotationConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao

    abstract fun annotationDao(): AnnotationDao

    companion object {
        const val NAME = "pdf_reader.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                // Pre-release dev builds shipped incompatible schemas as versions 1 and 2 without
                // migrations, so wipe those. From 3 on, upgrades must ship a Migration/AutoMigration.
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()
    }
}
