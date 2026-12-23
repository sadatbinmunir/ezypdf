package com.perfectpdf.app.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.perfectpdf.app.core.data.db.entity.OcrPageTextEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OcrDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPages(pages: List<OcrPageTextEntity>)

    @Query("SELECT * FROM ocr_page_text WHERE documentId = :documentId ORDER BY pageIndex ASC")
    suspend fun getPagesForDocument(documentId: Long): List<OcrPageTextEntity>

    @Query(
        """
        SELECT DISTINCT ocr_page_text.documentId
        FROM ocr_page_text
        JOIN ocr_page_text_fts ON ocr_page_text.id = ocr_page_text_fts.rowid
        WHERE ocr_page_text_fts MATCH :ftsQuery
        """
    )
    fun observeMatchingDocumentIds(ftsQuery: String): Flow<List<Long>>

    @Query("DELETE FROM ocr_page_text WHERE documentId = :documentId")
    suspend fun deleteForDocument(documentId: Long)
}
