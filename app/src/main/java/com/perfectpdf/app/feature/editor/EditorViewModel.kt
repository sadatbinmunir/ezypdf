package com.perfectpdf.app.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.perfectpdf.app.core.data.db.entity.AnnotationEntity
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.db.entity.SignatureEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.editor.AnnotationPayload
import com.perfectpdf.app.core.editor.AnnotationType
import com.perfectpdf.app.core.editor.EditorHistoryStack
import com.perfectpdf.app.core.editor.PageAnnotation
import com.perfectpdf.app.core.editor.PdfFlattenEngine
import com.perfectpdf.app.core.pdf.PdfBitmapCache
import com.perfectpdf.app.core.pdf.PdfRendererHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class EditorTool(val label: String) {
    SELECT("Select"),
    PEN("Pen"),
    MARKER("Marker"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKEOUT("Strike"),
    RECT("Rect"),
    CIRCLE("Circle"),
    LINE("Line"),
    ARROW("Arrow"),
    TEXT_BOX("Text"),
    WHITEOUT("Whiteout"),
    NOTE("Note"),
    IMAGE("Image"),
    SIGNATURE("Sign"),
    ERASER("Erase")
}

data class EditorUiState(
    val document: DocumentEntity? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val activeTool: EditorTool = EditorTool.PEN,
    val activeColorArgb: Long = 0xFF2171E5L,
    val strokeWidthNorm: Float = 0.006f,
    val allAnnotations: List<PageAnnotation> = emptyList(),
    val selectedAnnotationId: Long? = null,
    val savedSignatures: List<SignatureEntity> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isBusy: Boolean = false,
    val rendererRevision: Int = 0,
    val userMessage: String? = null
) {
    val pageAnnotations: List<PageAnnotation>
        get() = allAnnotations.filter { it.pageIndex == currentPage }
}

class EditorViewModel(
    private val documentId: Long,
    initialPage: Int,
    private val documentRepository: DocumentRepository,
    private val bitmapCache: PdfBitmapCache
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState(currentPage = initialPage.coerceAtLeast(0)))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val history = EditorHistoryStack<List<PageAnnotation>>()
    private var rendererHelper: PdfRendererHelper? = null
    private var documentFile: File? = null
    private var tempIdCounter = -1L

    init {
        viewModelScope.launch {
            val doc = documentRepository.getById(documentId) ?: return@launch
            val file = File(doc.localPath)
            documentFile = file
            val helper = PdfRendererHelper(file, bitmapCache)
            val result = helper.open()
            if (result is PdfRendererHelper.OpenResult.Success) {
                rendererHelper = helper
                val safePage = initialPage.coerceIn(0, (result.pageCount - 1).coerceAtLeast(0))
                val stored = documentRepository.observeUnflattenedAnnotations(documentId).first()
                    .map { entity ->
                        PageAnnotation(
                            id = entity.id,
                            documentId = entity.documentId,
                            pageIndex = entity.pageIndex,
                            type = runCatching { AnnotationType.valueOf(entity.type) }.getOrDefault(AnnotationType.INK),
                            payload = AnnotationPayload.fromJson(entity.payloadJson)
                        )
                    }
                _uiState.update {
                    it.copy(
                        document = doc,
                        pageCount = result.pageCount,
                        currentPage = safePage,
                        allAnnotations = stored,
                        rendererRevision = helper.revision
                    )
                }
            }
        }
        viewModelScope.launch {
            documentRepository.observeSignatures().collect { list ->
                _uiState.update { it.copy(savedSignatures = list) }
            }
        }
    }

    suspend fun renderPage(pageIndex: Int, widthPx: Int): Bitmap? {
        return rendererHelper?.renderPage(pageIndex, widthPx, isThumbnail = false)
    }

    fun getAspectRatio(pageIndex: Int): Float = rendererHelper?.getCachedAspectRatio(pageIndex) ?: 1.414f

    fun setTool(tool: EditorTool) {
        val defaultColor = when (tool) {
            EditorTool.HIGHLIGHT -> 0xFFFFEB3BL
            EditorTool.MARKER -> 0xFFFF9800L
            EditorTool.STRIKEOUT -> 0xFFE53935L
            EditorTool.TEXT_BOX, EditorTool.WHITEOUT -> 0xFF111827L
            else -> _uiState.value.activeColorArgb
        }
        _uiState.update { it.copy(activeTool = tool, activeColorArgb = defaultColor) }
    }

    fun setColor(colorArgb: Long) {
        _uiState.update { it.copy(activeColorArgb = colorArgb) }
        val selId = _uiState.value.selectedAnnotationId ?: return
        updateAnnotation(selId) { it.copy(colorArgb = colorArgb) }
    }

    fun setStrokeWidth(norm: Float) {
        _uiState.update { it.copy(strokeWidthNorm = norm.coerceIn(0.002f, 0.025f)) }
    }

    fun goToPage(delta: Int) {
        val count = _uiState.value.pageCount
        if (count <= 0) return
        val next = (_uiState.value.currentPage + delta).coerceIn(0, count - 1)
        _uiState.update { it.copy(currentPage = next, selectedAnnotationId = null) }
    }

    fun selectAnnotation(id: Long?) {
        _uiState.update { it.copy(selectedAnnotationId = id) }
    }

    fun addAnnotation(type: AnnotationType, payload: AnnotationPayload) {
        val state = _uiState.value
        history.pushUndoSnapshot(state.allAnnotations)
        val newAnn = PageAnnotation(
            id = tempIdCounter--,
            documentId = documentId,
            pageIndex = state.currentPage,
            type = type,
            payload = payload
        )
        val updated = state.allAnnotations + newAnn
        _uiState.update {
            it.copy(
                allAnnotations = updated,
                selectedAnnotationId = if (type in setOf(AnnotationType.TEXT_BOX, AnnotationType.WHITEOUT, AnnotationType.IMAGE, AnnotationType.SIGNATURE, AnnotationType.NOTE)) newAnn.id else null,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
        persistAnnotations(updated)
    }

    fun updateAnnotation(id: Long, pushHistory: Boolean = false, transform: (AnnotationPayload) -> AnnotationPayload) {
        val state = _uiState.value
        if (pushHistory) history.pushUndoSnapshot(state.allAnnotations)
        val updated = state.allAnnotations.map { ann ->
            if (ann.id == id) ann.copy(payload = transform(ann.payload)) else ann
        }
        _uiState.update {
            it.copy(allAnnotations = updated, canUndo = history.canUndo, canRedo = history.canRedo)
        }
        persistAnnotations(updated)
    }

    fun deleteAnnotation(id: Long) {
        val state = _uiState.value
        history.pushUndoSnapshot(state.allAnnotations)
        val updated = state.allAnnotations.filterNot { it.id == id }
        _uiState.update {
            it.copy(
                allAnnotations = updated,
                selectedAnnotationId = if (it.selectedAnnotationId == id) null else it.selectedAnnotationId,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
        persistAnnotations(updated)
    }

    fun undo() {
        val prev = history.undo(_uiState.value.allAnnotations) ?: return
        _uiState.update {
            it.copy(
                allAnnotations = prev,
                selectedAnnotationId = null,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
        persistAnnotations(prev)
    }

    fun redo() {
        val next = history.redo(_uiState.value.allAnnotations) ?: return
        _uiState.update {
            it.copy(
                allAnnotations = next,
                selectedAnnotationId = null,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
        persistAnnotations(next)
    }

    fun insertImageFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "editor_assets").apply { mkdirs() }
                    val dest = File(dir, "img_${UUID.randomUUID().toString().take(8)}.png")
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 1200) sample *= 2
                    val bmp = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                    } ?: return@runCatching null
                    try {
                        FileOutputStream(dest).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                        dest.absolutePath to (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                    } finally {
                        bmp.recycle()
                    }
                }.getOrNull()
            }
            if (savedPath != null) {
                val (path, ratio) = savedPath
                val w = 0.36f
                val h = (w / ratio.coerceIn(0.4f, 4f)).coerceIn(0.08f, 0.45f)
                addAnnotation(
                    AnnotationType.IMAGE,
                    AnnotationPayload(left = 0.32f, top = 0.3f, width = w, height = h, assetPath = path)
                )
            } else {
                _uiState.update { it.copy(userMessage = "Could not insert selected image.") }
            }
        }
    }

    fun placeSignature(signature: SignatureEntity) {
        val w = 0.34f
        val h = (w / signature.aspectRatio.coerceIn(0.8f, 6f)).coerceIn(0.06f, 0.28f)
        addAnnotation(
            AnnotationType.SIGNATURE,
            AnnotationPayload(left = 0.33f, top = 0.62f, width = w, height = h, assetPath = signature.imagePath)
        )
    }

    fun flattenAll() {
        val file = documentFile ?: return
        val annotations = _uiState.value.allAnnotations
        if (annotations.isEmpty()) {
            _uiState.update { it.copy(userMessage = "No edits to flatten.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            PdfFlattenEngine.flattenAnnotations(file, annotations)
                .onSuccess {
                    documentRepository.markAllAnnotationsFlattened(documentId)
                    history.clear()
                    rendererHelper?.reload()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            allAnnotations = emptyList(),
                            selectedAnnotationId = null,
                            canUndo = false,
                            canRedo = false,
                            rendererRevision = rendererHelper?.revision ?: (it.rendererRevision + 1),
                            userMessage = "PDF flattened and saved permanently"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, userMessage = err.message ?: "Flatten failed.")
                    }
                }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    private fun persistAnnotations(list: List<PageAnnotation>) {
        viewModelScope.launch {
            val entities = list.map { ann ->
                AnnotationEntity(
                    documentId = documentId,
                    pageIndex = ann.pageIndex,
                    type = ann.type.name,
                    payloadJson = ann.payload.toJson()
                )
            }
            documentRepository.replaceUnflattenedAnnotations(documentId, entities)
        }
    }

    override fun onCleared() {
        super.onCleared()
        rendererHelper?.close()
    }
}
