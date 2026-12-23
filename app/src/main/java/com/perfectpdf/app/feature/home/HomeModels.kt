package com.perfectpdf.app.feature.home

import com.perfectpdf.app.core.data.datastore.LibrarySortOrder
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.db.entity.FolderEntity

enum class LibraryTab(val label: String) {
    ALL("All"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    FOLDERS("Folders")
}

data class HomeUiState(
    val selectedTab: LibraryTab = LibraryTab.ALL,
    val selectedFolder: FolderEntity? = null,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.DATE_DESC,
    val isGridView: Boolean = true,
    val documents: List<DocumentEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val folderDocCounts: Map<Long, Int> = emptyMap(),
    val selectedDocIds: Set<Long> = emptySet(),
    val isBusy: Boolean = false,
    val userMessage: String? = null
) {
    val isSelectionMode: Boolean get() = selectedDocIds.isNotEmpty()
}
