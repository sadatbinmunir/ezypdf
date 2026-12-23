package com.perfectpdf.app.feature.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perfectpdf.app.core.data.datastore.LibrarySortOrder
import com.perfectpdf.app.core.data.datastore.PreferencesRepository
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.db.entity.FolderEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.monetization.AdManager
import com.perfectpdf.app.core.monetization.AdTriggerAction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val documentRepository: DocumentRepository,
    private val preferencesRepository: PreferencesRepository,
    private val adManager: AdManager
) : ViewModel() {

    private data class LocalFilterState(
        val selectedTab: LibraryTab = LibraryTab.ALL,
        val selectedFolderId: Long? = null,
        val searchQuery: String = "",
        val isSearchActive: Boolean = false,
        val selectedDocIds: Set<Long> = emptySet(),
        val isBusy: Boolean = false,
        val userMessage: String? = null
    )

    private val localState = MutableStateFlow(LocalFilterState())

    private val ocrMatchIdsFlow = localState
        .flatMapLatest { state ->
            documentRepository.observeOcrMatchingDocumentIds(state.searchQuery)
        }

    val uiState: StateFlow<HomeUiState> = combine(
        localState,
        documentRepository.observeAllDocuments(),
        documentRepository.observeFolders(),
        preferencesRepository.preferencesFlow,
        ocrMatchIdsFlow
    ) { local, allDocs, folders, prefs, ocrMatchIds ->
        val ocrMatchSet = ocrMatchIds.toSet()
        val selectedFolder = local.selectedFolderId?.let { id -> folders.firstOrNull { it.id == id } }
        val folderCounts = allDocs
            .mapNotNull { it.folderId }
            .groupingBy { it }
            .eachCount()

        val baseDocs = when {
            local.searchQuery.isNotBlank() -> {
                val query = local.searchQuery.trim().lowercase()
                allDocs.filter { doc ->
                    doc.displayName.lowercase().contains(query) || doc.id in ocrMatchSet
                }
            }
            local.selectedTab == LibraryTab.ALL -> allDocs
            local.selectedTab == LibraryTab.RECENT -> allDocs.filter { it.lastOpenedAt != null }
            local.selectedTab == LibraryTab.FAVORITES -> allDocs.filter { it.isFavorite }
            local.selectedTab == LibraryTab.FOLDERS && selectedFolder != null -> {
                allDocs.filter { it.folderId == selectedFolder.id }
            }
            else -> emptyList()
        }

        val sortedDocs = if (local.selectedTab == LibraryTab.RECENT && local.searchQuery.isBlank()) {
            baseDocs.sortedByDescending { it.lastOpenedAt ?: 0L }
        } else {
            sortDocuments(baseDocs, prefs.librarySortOrder)
        }

        val validSelection = local.selectedDocIds.intersect(allDocs.map { it.id }.toSet())

        HomeUiState(
            selectedTab = local.selectedTab,
            selectedFolder = selectedFolder,
            searchQuery = local.searchQuery,
            isSearchActive = local.isSearchActive,
            sortOrder = prefs.librarySortOrder,
            isGridView = prefs.libraryIsGrid,
            documents = sortedDocs,
            folders = folders,
            folderDocCounts = folderCounts,
            selectedDocIds = validSelection,
            isBusy = local.isBusy,
            userMessage = local.userMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun selectTab(tab: LibraryTab) {
        localState.update {
            it.copy(
                selectedTab = tab,
                selectedFolderId = if (tab == LibraryTab.FOLDERS) it.selectedFolderId else null,
                selectedDocIds = emptySet()
            )
        }
    }

    fun openFolder(folder: FolderEntity) {
        localState.update {
            it.copy(selectedTab = LibraryTab.FOLDERS, selectedFolderId = folder.id, selectedDocIds = emptySet())
        }
    }

    fun closeFolder() {
        localState.update { it.copy(selectedFolderId = null, selectedDocIds = emptySet()) }
    }

    fun setSearchActive(active: Boolean) {
        localState.update {
            it.copy(isSearchActive = active, searchQuery = if (active) it.searchQuery else "")
        }
    }

    fun updateSearchQuery(query: String) {
        localState.update { it.copy(searchQuery = query) }
    }

    fun setSortOrder(order: LibrarySortOrder) {
        viewModelScope.launch { preferencesRepository.setLibrarySortOrder(order) }
    }

    fun toggleGridView() {
        val current = uiState.value.isGridView
        viewModelScope.launch { preferencesRepository.setLibraryIsGrid(!current) }
    }

    fun toggleSelectDocument(documentId: Long) {
        localState.update { state ->
            val updated = if (documentId in state.selectedDocIds) {
                state.selectedDocIds - documentId
            } else {
                state.selectedDocIds + documentId
            }
            state.copy(selectedDocIds = updated)
        }
    }

    fun selectAllVisible() {
        val visibleIds = uiState.value.documents.map { it.id }.toSet()
        localState.update { it.copy(selectedDocIds = visibleIds) }
    }

    fun clearSelection() {
        localState.update { it.copy(selectedDocIds = emptySet()) }
    }

    fun importPdf(uri: Uri, onImported: ((Long) -> Unit)? = null) {
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            val folderId = localState.value.selectedFolderId
            documentRepository.importPdf(uri, folderId)
                .onSuccess { doc ->
                    localState.update { it.copy(isBusy = false, userMessage = "Imported \"${doc.displayName}\"") }
                    onImported?.invoke(doc.id)
                }
                .onFailure { err ->
                    localState.update {
                        it.copy(isBusy = false, userMessage = err.message ?: "Failed to import PDF.")
                    }
                }
        }
    }

    fun createPdfFromImages(imageUris: List<Uri>, title: String? = null) {
        if (imageUris.isEmpty()) return
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            val folderId = localState.value.selectedFolderId
            val docTitle = title ?: "Scan_${System.currentTimeMillis() / 1000}.pdf"
            documentRepository.createPdfFromImages(imageUris, docTitle, folderId)
                .onSuccess { doc ->
                    localState.update {
                        it.copy(isBusy = false, userMessage = "Created \"${doc.displayName}\"")
                    }
                    adManager.maybeShowInterstitial(AdTriggerAction.SCAN_EXPORT)
                }
                .onFailure { err ->
                    localState.update {
                        it.copy(isBusy = false, userMessage = err.message ?: "Failed to create PDF from images.")
                    }
                }
        }
    }

    fun toggleFavorite(document: DocumentEntity) {
        viewModelScope.launch { documentRepository.toggleFavorite(document) }
    }

    fun renameDocument(documentId: Long, newName: String) {
        viewModelScope.launch {
            documentRepository.renameDocument(documentId, newName)
            localState.update { it.copy(selectedDocIds = emptySet(), userMessage = "Document renamed") }
        }
    }

    fun deleteDocuments(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            documentRepository.deleteDocuments(ids)
            val msg = if (ids.size == 1) "Document deleted" else "${ids.size} documents deleted"
            localState.update { it.copy(selectedDocIds = emptySet(), userMessage = msg) }
        }
    }

    fun moveDocumentsToFolder(ids: List<Long>, folderId: Long?) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            documentRepository.moveDocumentsToFolder(ids, folderId)
            localState.update {
                it.copy(selectedDocIds = emptySet(), userMessage = "Moved ${ids.size} document(s)")
            }
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            documentRepository.createFolder(name)
                .onSuccess {
                    localState.update { it.copy(userMessage = "Folder \"$name\" created") }
                }
                .onFailure { err ->
                    localState.update {
                        it.copy(userMessage = err.message ?: "Could not create folder.")
                    }
                }
        }
    }

    fun deleteFolder(folder: FolderEntity) {
        viewModelScope.launch {
            documentRepository.deleteFolder(folder)
            localState.update {
                it.copy(
                    selectedFolderId = if (it.selectedFolderId == folder.id) null else it.selectedFolderId,
                    userMessage = "Folder \"${folder.name}\" deleted"
                )
            }
        }
    }

    fun recordDocumentOpened(document: DocumentEntity) {
        viewModelScope.launch {
            documentRepository.recordOpened(document.id, document.lastReadPage)
        }
    }

    fun consumeMessage() {
        localState.update { it.copy(userMessage = null) }
    }

    private fun sortDocuments(docs: List<DocumentEntity>, order: LibrarySortOrder): List<DocumentEntity> {
        return when (order) {
            LibrarySortOrder.DATE_DESC -> docs.sortedByDescending { it.updatedAt }
            LibrarySortOrder.DATE_ASC -> docs.sortedBy { it.updatedAt }
            LibrarySortOrder.NAME_ASC -> docs.sortedBy { it.displayName.lowercase() }
            LibrarySortOrder.NAME_DESC -> docs.sortedByDescending { it.displayName.lowercase() }
            LibrarySortOrder.SIZE_DESC -> docs.sortedByDescending { it.fileSizeBytes }
        }
    }
}
