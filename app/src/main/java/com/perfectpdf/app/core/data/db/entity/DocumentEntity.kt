package com.perfectpdf.app.core.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["displayName"]),
        Index(value = ["folderId"]),
        Index(value = ["isFavorite"]),
        Index(value = ["lastOpenedAt"]),
        Index(value = ["updatedAt"])
    ]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val localPath: String,
    val sourceUri: String? = null,
    val thumbnailPath: String? = null,
    val folderId: Long? = null,
    val fileSizeBytes: Long = 0L,
    val pageCount: Int = 0,
    val isFavorite: Boolean = false,
    val isEncrypted: Boolean = false,
    val isOcrIndexed: Boolean = false,
    val lastReadPage: Int = 0,
    val lastOpenedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
