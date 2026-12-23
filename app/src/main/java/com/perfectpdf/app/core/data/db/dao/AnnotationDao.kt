package com.perfectpdf.app.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.perfectpdf.app.core.data.db.entity.AnnotationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE documentId = :documentId AND isFlattened = 0 ORDER BY id ASC")
    fun observeUnflattenedForDocument(documentId: Long): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE documentId = :documentId AND pageIndex = :pageIndex AND isFlattened = 0 ORDER BY id ASC")
    suspend fun getForPage(documentId: Long, pageIndex: Int): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(annotation: AnnotationEntity): Long

    @Update
    suspend fun update(annotation: AnnotationEntity)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE annotations SET isFlattened = 1 WHERE documentId = :documentId")
    suspend fun markAllFlattened(documentId: Long)

    @Query("DELETE FROM annotations WHERE documentId = :documentId AND isFlattened = 0")
    suspend fun deleteUnflattenedForDocument(documentId: Long)
}
