package com.perfectpdf.app.core.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "annotations",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["documentId"]),
        Index(value = ["documentId", "pageIndex"])
    ]
)
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val pageIndex: Int,
    val type: String, // HIGHLIGHT | UNDERLINE | STRIKEOUT | INK | SHAPE | NOTE | TEXT_BOX | WHITEOUT | IMAGE | SIGNATURE
    val payloadJson: String,
    val isFlattened: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
