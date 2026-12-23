package com.perfectpdf.app.core.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val imagePath: String,
    val sourceType: String, // DRAWN | TYPED | SCANNED
    val aspectRatio: Float = 2.5f,
    val createdAt: Long = System.currentTimeMillis()
)
