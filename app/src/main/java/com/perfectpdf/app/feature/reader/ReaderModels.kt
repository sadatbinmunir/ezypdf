package com.perfectpdf.app.feature.reader

import com.perfectpdf.app.core.data.datastore.DefaultViewMode
import com.perfectpdf.app.core.data.datastore.ReadingTintMode
import com.perfectpdf.app.core.data.db.entity.BookmarkEntity
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.pdf.PdfFormField
import com.perfectpdf.app.core.pdf.PdfOutlineEntry
import com.perfectpdf.app.core.pdf.PdfSearchMatch

enum class ReaderSheet {
    NONE,
    THUMBNAILS,
    OUTLINE,
    BOOKMARKS,
    SEARCH,
    DISPLAY,
    FORMS
}

data class ReaderUiState(
    val document: DocumentEntity? = null,
    val isLoading: Boolean = true,
    val isEncrypted: Boolean = false,
    val errorMessage: String? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val viewMode: DefaultViewMode = DefaultViewMode.VERTICAL,
    val tintMode: ReadingTintMode = ReadingTintMode.ORIGINAL,
    val keepScreenOn: Boolean = false,
    val brightnessOverride: Float? = null, // null = system brightness, 0.05f..1f
    val reflowFontSizeSp: Float = 16f,
    val reflowPageText: String = "",
    val isReflowLoading: Boolean = false,
    val chromeVisible: Boolean = true,
    val activeSheet: ReaderSheet = ReaderSheet.NONE,
    val outline: List<PdfOutlineEntry> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchMatches: List<PdfSearchMatch> = emptyList(),
    val activeMatchIndex: Int = -1,
    val formFields: List<PdfFormField> = emptyList(),
    val isFormsLoading: Boolean = false,
    val userMessage: String? = null,
    val rendererRevision: Int = 0
) {
    val isCurrentPageBookmarked: Boolean
        get() = bookmarks.any { it.pageIndex == currentPage }
}
