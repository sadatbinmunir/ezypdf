package com.perfectpdf.app.feature.reader

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perfectpdf.app.core.data.datastore.DefaultViewMode
import com.perfectpdf.app.core.data.datastore.PreferencesRepository
import com.perfectpdf.app.core.data.datastore.ReadingTintMode
import com.perfectpdf.app.core.data.db.entity.BookmarkEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.pdf.PdfBitmapCache
import com.perfectpdf.app.core.pdf.PdfFormHelper
import com.perfectpdf.app.core.pdf.PdfRendererHelper
import com.perfectpdf.app.core.pdf.PdfTextExtractor
import com.perfectpdf.app.core.pdf.ReaderTtsController
import com.perfectpdf.app.core.pdf.TtsUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class ReaderViewModel(
    private val documentId: Long,
    appContext: Context,
    private val documentRepository: DocumentRepository,
    private val preferencesRepository: PreferencesRepository,
    private val bitmapCache: PdfBitmapCache
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _jumpToPageEvent = MutableStateFlow<Int?>(null)
    val jumpToPageEvent: StateFlow<Int?> = _jumpToPageEvent.asStateFlow()

    private var rendererHelper: PdfRendererHelper? = null
    private var documentFile: File? = null
    private var cachedPageTexts: List<String>? = null
    private var searchJob: Job? = null
    private var progressSaveJob: Job? = null

    val ttsController: ReaderTtsController = ReaderTtsController(
        context = appContext,
        onPageFinished = { finishedPage ->
            val next = finishedPage + 1
            if (next < _uiState.value.pageCount) {
                viewModelScope.launch {
                    goToPage(next)
                    val text = getOrExtractPageText(next)
                    ttsController.speakPage(next, text)
                }
            }
        }
    )

    val ttsState: StateFlow<TtsUiState> = ttsController.state

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            _uiState.update {
                it.copy(
                    viewMode = prefs.defaultViewMode,
                    tintMode = prefs.defaultReadingTint,
                    keepScreenOn = prefs.keepScreenOn
                )
            }
            loadDocument()
        }
        viewModelScope.launch {
            documentRepository.observeBookmarks(documentId).collect { list ->
                _uiState.update { it.copy(bookmarks = list) }
            }
        }
    }

    private suspend fun loadDocument() {
        val doc = documentRepository.getById(documentId)
        if (doc == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Document no longer exists.") }
            return
        }
        val file = File(doc.localPath)
        documentFile = file
        _uiState.update { it.copy(document = doc, isLoading = true, errorMessage = null) }

        val helper = PdfRendererHelper(file, bitmapCache)
        when (val result = helper.open()) {
            is PdfRendererHelper.OpenResult.Success -> {
                rendererHelper?.close()
                rendererHelper = helper
                val resumePage = doc.lastReadPage.coerceIn(0, (result.pageCount - 1).coerceAtLeast(0))
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isEncrypted = false,
                        pageCount = result.pageCount,
                        currentPage = resumePage,
                        rendererRevision = helper.revision
                    )
                }
                if (resumePage > 0) {
                    _jumpToPageEvent.value = resumePage
                }
                if (_uiState.value.viewMode == DefaultViewMode.REFLOW) {
                    loadReflowTextForPage(resumePage)
                }
                // Load outline and form field presence asynchronously
                viewModelScope.launch {
                    val outline = PdfTextExtractor.extractOutline(file)
                    val forms = PdfFormHelper.loadFields(file)
                    _uiState.update { it.copy(outline = outline, formFields = forms) }
                }
            }
            PdfRendererHelper.OpenResult.PasswordRequired -> {
                helper.close()
                _uiState.update { it.copy(isLoading = false, isEncrypted = true) }
            }
            is PdfRendererHelper.OpenResult.Failure -> {
                helper.close()
                _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
            }
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int, isThumbnail: Boolean = false): Bitmap? {
        return rendererHelper?.renderPage(pageIndex, targetWidthPx, isThumbnail)
    }

    fun getAspectRatio(pageIndex: Int): Float {
        return rendererHelper?.getCachedAspectRatio(pageIndex) ?: 1.414f
    }

    fun onPageVisible(pageIndex: Int) {
        val count = _uiState.value.pageCount
        if (count <= 0) return
        val clamped = pageIndex.coerceIn(0, count - 1)
        if (_uiState.value.currentPage == clamped) return
        _uiState.update { it.copy(currentPage = clamped) }
        if (_uiState.value.viewMode == DefaultViewMode.REFLOW) {
            loadReflowTextForPage(clamped)
        }
        progressSaveJob?.cancel()
        progressSaveJob = viewModelScope.launch {
            documentRepository.recordOpened(documentId, clamped)
        }
    }

    fun goToPage(pageIndex: Int) {
        val count = _uiState.value.pageCount
        if (count <= 0) return
        val clamped = pageIndex.coerceIn(0, count - 1)
        _uiState.update { it.copy(currentPage = clamped) }
        _jumpToPageEvent.value = clamped
        if (_uiState.value.viewMode == DefaultViewMode.REFLOW) {
            loadReflowTextForPage(clamped)
        }
        viewModelScope.launch {
            documentRepository.recordOpened(documentId, clamped)
        }
    }

    fun consumeJumpEvent() {
        _jumpToPageEvent.value = null
    }

    fun toggleChrome() {
        _uiState.update { it.copy(chromeVisible = !it.chromeVisible) }
    }

    fun openSheet(sheet: ReaderSheet) {
        _uiState.update { it.copy(activeSheet = sheet) }
        if (sheet == ReaderSheet.FORMS) {
            reloadFormFields()
        }
    }

    fun closeSheet() {
        _uiState.update { it.copy(activeSheet = ReaderSheet.NONE) }
    }

    fun setViewMode(mode: DefaultViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
        viewModelScope.launch { preferencesRepository.setDefaultViewMode(mode) }
        if (mode == DefaultViewMode.REFLOW) {
            loadReflowTextForPage(_uiState.value.currentPage)
        }
    }

    fun setTintMode(tint: ReadingTintMode) {
        _uiState.update { it.copy(tintMode = tint) }
        viewModelScope.launch { preferencesRepository.setDefaultReadingTint(tint) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        _uiState.update { it.copy(keepScreenOn = enabled) }
        viewModelScope.launch { preferencesRepository.setKeepScreenOn(enabled) }
    }

    fun setBrightnessOverride(value: Float?) {
        _uiState.update { it.copy(brightnessOverride = value?.coerceIn(0.05f, 1.0f)) }
    }

    fun adjustReflowFontSize(deltaSp: Float) {
        _uiState.update {
            it.copy(reflowFontSizeSp = (it.reflowFontSizeSp + deltaSp).coerceIn(12f, 28f))
        }
    }

    fun toggleBookmarkCurrentPage() {
        val page = _uiState.value.currentPage
        val already = _uiState.value.isCurrentPageBookmarked
        viewModelScope.launch {
            if (already) {
                documentRepository.removeBookmarkByPage(documentId, page)
                _uiState.update { it.copy(userMessage = "Bookmark removed") }
            } else {
                documentRepository.addBookmark(documentId, page, "Page ${page + 1}")
                _uiState.update { it.copy(userMessage = "Bookmarked page ${page + 1}") }
            }
        }
    }

    fun addBookmarkWithLabel(label: String) {
        val page = _uiState.value.currentPage
        viewModelScope.launch {
            documentRepository.addBookmark(documentId, page, label)
            _uiState.update { it.copy(userMessage = "Bookmark saved") }
        }
    }

    fun deleteBookmark(bookmark: BookmarkEntity) {
        viewModelScope.launch { documentRepository.removeBookmarkById(bookmark.id) }
    }

    fun toggleFavorite() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            documentRepository.toggleFavorite(doc)
            _uiState.update { it.copy(document = doc.copy(isFavorite = !doc.isFavorite)) }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun executeSearch() {
        val query = _uiState.value.searchQuery.trim()
        val file = documentFile ?: return
        if (query.isEmpty()) {
            _uiState.update { it.copy(searchMatches = emptyList(), activeMatchIndex = -1) }
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            val pages = cachedPageTexts ?: PdfTextExtractor.extractAllPages(file).also {
                cachedPageTexts = it
            }
            val matches = PdfTextExtractor.searchInPages(pages, query)
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchMatches = matches,
                    activeMatchIndex = if (matches.isNotEmpty()) 0 else -1
                )
            }
            if (matches.isNotEmpty()) {
                goToPage(matches.first().pageIndex)
            }
        }
    }

    fun jumpToNextMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val next = (_uiState.value.activeMatchIndex + 1) % matches.size
        _uiState.update { it.copy(activeMatchIndex = next) }
        goToPage(matches[next].pageIndex)
    }

    fun jumpToPreviousMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val prev = if (_uiState.value.activeMatchIndex <= 0) matches.lastIndex else _uiState.value.activeMatchIndex - 1
        _uiState.update { it.copy(activeMatchIndex = prev) }
        goToPage(matches[prev].pageIndex)
    }

    fun jumpToMatch(index: Int) {
        val matches = _uiState.value.searchMatches
        if (index !in matches.indices) return
        _uiState.update { it.copy(activeMatchIndex = index) }
        goToPage(matches[index].pageIndex)
    }

    fun startOrToggleTts() {
        if (ttsController.state.value.isSpeaking) {
            ttsController.pauseOrStop()
            return
        }
        val page = _uiState.value.currentPage
        ttsController.showBar(page)
        viewModelScope.launch {
            val text = getOrExtractPageText(page)
            ttsController.speakPage(page, text)
        }
    }

    fun ttsSkipPage(delta: Int) {
        val target = (_uiState.value.currentPage + delta).coerceIn(0, (_uiState.value.pageCount - 1).coerceAtLeast(0))
        goToPage(target)
        viewModelScope.launch {
            val text = getOrExtractPageText(target)
            ttsController.speakPage(target, text)
        }
    }

    fun saveFormFields(updates: Map<String, String>) {
        val file = documentFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isFormsLoading = true) }
            PdfFormHelper.saveFields(file, updates)
                .onSuccess {
                    val helper = rendererHelper
                    helper?.reload()
                    val reloadedFields = PdfFormHelper.loadFields(file)
                    _uiState.update {
                        it.copy(
                            isFormsLoading = false,
                            formFields = reloadedFields,
                            rendererRevision = helper?.revision ?: (it.rendererRevision + 1),
                            activeSheet = ReaderSheet.NONE,
                            userMessage = "Form fields saved"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isFormsLoading = false,
                            userMessage = err.message ?: "Failed to save form fields."
                        )
                    }
                }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun loadReflowTextForPage(pageIndex: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isReflowLoading = true) }
            val text = getOrExtractPageText(pageIndex)
            _uiState.update { it.copy(isReflowLoading = false, reflowPageText = text) }
        }
    }

    private suspend fun getOrExtractPageText(pageIndex: Int): String {
        val cached = cachedPageTexts?.getOrNull(pageIndex)
        if (cached != null) return cached
        val file = documentFile ?: return ""
        return PdfTextExtractor.extractPageText(file, pageIndex)
    }

    private fun reloadFormFields() {
        val file = documentFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isFormsLoading = true) }
            val fields = PdfFormHelper.loadFields(file)
            _uiState.update { it.copy(isFormsLoading = false, formFields = fields) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsController.shutdown()
        rendererHelper?.close()
    }
}
