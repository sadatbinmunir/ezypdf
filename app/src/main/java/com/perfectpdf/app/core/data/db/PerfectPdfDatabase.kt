package com.perfectpdf.app.core.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.perfectpdf.app.core.data.db.dao.AnnotationDao
import com.perfectpdf.app.core.data.db.dao.BookmarkDao
import com.perfectpdf.app.core.data.db.dao.DocumentDao
import com.perfectpdf.app.core.data.db.dao.FolderDao
import com.perfectpdf.app.core.data.db.dao.OcrDao
import com.perfectpdf.app.core.data.db.dao.SignatureDao
import com.perfectpdf.app.core.data.db.entity.AnnotationEntity
import com.perfectpdf.app.core.data.db.entity.BookmarkEntity
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.db.entity.DocumentTagCrossRef
import com.perfectpdf.app.core.data.db.entity.FolderEntity
import com.perfectpdf.app.core.data.db.entity.OcrPageTextEntity
import com.perfectpdf.app.core.data.db.entity.OcrPageTextFtsEntity
import com.perfectpdf.app.core.data.db.entity.SignatureEntity
import com.perfectpdf.app.core.data.db.entity.TagEntity

@Database(
    entities = [
        FolderEntity::class,
        DocumentEntity::class,
        TagEntity::class,
        DocumentTagCrossRef::class,
        BookmarkEntity::class,
        SignatureEntity::class,
        OcrPageTextEntity::class,
        OcrPageTextFtsEntity::class,
        AnnotationEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class PerfectPdfDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun documentDao(): DocumentDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun signatureDao(): SignatureDao
    abstract fun ocrDao(): OcrDao
    abstract fun annotationDao(): AnnotationDao

    companion object {
        const val DATABASE_NAME = "perfect_pdf.db"

        fun create(context: Context): PerfectPdfDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PerfectPdfDatabase::class.java,
                DATABASE_NAME
            ).build()
        }
    }
}
