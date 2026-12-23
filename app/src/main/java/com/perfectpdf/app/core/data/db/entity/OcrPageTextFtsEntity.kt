package com.perfectpdf.app.core.data.db.entity

import androidx.room.Entity
import androidx.room.Fts4

@Fts4(contentEntity = OcrPageTextEntity::class)
@Entity(tableName = "ocr_page_text_fts")
data class OcrPageTextFtsEntity(
    val text: String
)
