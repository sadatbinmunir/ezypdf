package com.perfectpdf.app.feature.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Rectangle
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.data.db.entity.SignatureEntity
import com.perfectpdf.app.core.editor.AnnotationPayload
import com.perfectpdf.app.core.editor.AnnotationType
import com.perfectpdf.app.core.editor.PageAnnotation
import com.perfectpdf.app.core.editor.PointNorm
import com.perfectpdf.app.core.editor.ShapeKind
import com.perfectpdf.app.core.editor.TextAlignKind
import com.perfectpdf.app.core.editor.TextFontKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val EDITOR_SWATCHES = listOf(
    0xFF111827L,
    0xFF2171E5L,
    0xFFE53935L,
    0xFF1B873FL,
    0xFFFFEB3BL,
    0xFFFF9800L
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    uiState: EditorUiState,
    renderPage: suspend (Int, Int) -> Bitmap?,
    getAspectRatio: (Int) -> Float,
    onBack: () -> Unit,
    onOpenSignatureStudio: () -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onColorChange: (Long) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onGoToPage: (Int) -> Unit,
    onSelectAnnotation: (Long?) -> Unit,
    onAddAnnotation: (AnnotationType, AnnotationPayload) -> Unit,
    onUpdateAnnotation: (Long, Boolean, (AnnotationPayload) -> AnnotationPayload) -> Unit,
    onDeleteAnnotation: (Long) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onInsertImage: (android.net.Uri) -> Unit,
    onPlaceSignature: (SignatureEntity) -> Unit,
    onFlattenAll: () -> Unit,
    onConsumeMessage: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showSignatureSheet by remember { mutableStateOf(false) }
    var showFlattenConfirm by remember { mutableStateOf(false) }
    var textDialogState by remember { mutableStateOf<TextEditDialogData?>(null) }

    var liveStroke by remember { mutableStateOf<List<PointNorm>>(emptyList()) }
    var dragStartNorm by remember { mutableStateOf<PointNorm?>(null) }
    var dragCurrentNorm by remember { mutableStateOf<PointNorm?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onInsertImage(uri)
    }

    LaunchedEffect(uiState.userMessage) {
        val msg = uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeMessage()
    }

    val pageBitmap by produceState<Bitmap?>(null, uiState.currentPage, uiState.rendererRevision) {
        value = if (uiState.pageCount > 0) renderPage(uiState.currentPage, 1080) else null
    }

    val selectedAnn = uiState.pageAnnotations.firstOrNull { it.id == uiState.selectedAnnotationId }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color(0xFF0E1012),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = if (uiState.pageCount > 0) "Edit p.${uiState.currentPage + 1}/${uiState.pageCount}" else "Edit PDF",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    IconButton(onClick = onUndo, enabled = uiState.canUndo) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = onRedo, enabled = uiState.canRedo) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    Button(
                        onClick = { showFlattenConfirm = true },
                        enabled = uiState.allAnnotations.isNotEmpty() && !uiState.isBusy,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Flatten")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (selectedAnn != null) {
                        SelectedItemBar(
                            annotation = selectedAnn,
                            onEditText = {
                                textDialogState = TextEditDialogData(
                                    editingId = selectedAnn.id,
                                    isWhiteout = selectedAnn.type == AnnotationType.WHITEOUT,
                                    isNote = selectedAnn.type == AnnotationType.NOTE,
                                    initialText = selectedAnn.payload.text,
                                    initialFontSize = selectedAnn.payload.fontSizeSp,
                                    initialFont = selectedAnn.payload.textFont,
                                    initialAlign = selectedAnn.payload.textAlign,
                                    left = selectedAnn.payload.left,
                                    top = selectedAnn.payload.top,
                                    width = selectedAnn.payload.width,
                                    height = selectedAnn.payload.height,
                                    bgColorArgb = selectedAnn.payload.bgColorArgb
                                )
                            },
                            onScale = { factor ->
                                onUpdateAnnotation(selectedAnn.id, true) { p ->
                                    p.copy(
                                        width = (p.width * factor).coerceIn(0.08f, 0.9f),
                                        height = (p.height * factor).coerceIn(0.04f, 0.8f)
                                    )
                                }
                            },
                            onRotate = {
                                onUpdateAnnotation(selectedAnn.id, true) { p ->
                                    p.copy(rotationDeg = (p.rotationDeg + 90f) % 360f)
                                }
                            },
                            onDelete = { onDeleteAnnotation(selectedAnn.id) }
                        )
                    } else {
                        // Color swatches & page switcher
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                EDITOR_SWATCHES.forEach { argb ->
                                    val c = Color(argb.toInt())
                                    val active = uiState.activeColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(
                                                width = if (active) 2.5.dp else 1.dp,
                                                color = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f),
                                                shape = CircleShape
                                            )
                                            .clickable { onColorChange(argb) }
                                    )
                                }
                            }
                            if (uiState.pageCount > 1) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onGoToPage(-1) }, enabled = uiState.currentPage > 0, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous page", modifier = Modifier.size(18.dp))
                                    }
                                    Text("${uiState.currentPage + 1}/${uiState.pageCount}", style = MaterialTheme.typography.labelMedium)
                                    IconButton(onClick = { onGoToPage(1) }, enabled = uiState.currentPage < uiState.pageCount - 1, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next page", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Tools strip
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(EditorTool.entries) { tool ->
                            val selected = uiState.activeTool == tool
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        when (tool) {
                                            EditorTool.IMAGE -> imagePicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                            EditorTool.SIGNATURE -> showSignatureSheet = true
                                            else -> onSelectTool(tool)
                                        }
                                    }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = toolIcon(tool),
                                        contentDescription = tool.label,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = tool.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (uiState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            val ratio = getAspectRatio(uiState.currentPage).coerceIn(0.45f, 2.2f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = pageBitmap
                if (bmp == null) {
                    CircularProgressIndicator()
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f / ratio)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White)
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(uiState.activeTool, uiState.pageAnnotations, uiState.activeColorArgb, canvasSize, bmp) {
                                detectTapGestures { tapOffset ->
                                    val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                    val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                    val nx = (tapOffset.x / w).coerceIn(0f, 1f)
                                    val ny = (tapOffset.y / h).coerceIn(0f, 1f)

                                    when (uiState.activeTool) {
                                        EditorTool.SELECT -> {
                                            val hit = findHitAnnotation(uiState.pageAnnotations, nx, ny)
                                            onSelectAnnotation(hit?.id)
                                        }
                                        EditorTool.ERASER -> {
                                            findHitAnnotation(uiState.pageAnnotations, nx, ny)?.let {
                                                onDeleteAnnotation(it.id)
                                            }
                                        }
                                        EditorTool.TEXT_BOX -> {
                                            textDialogState = TextEditDialogData(
                                                editingId = null,
                                                isWhiteout = false,
                                                isNote = false,
                                                initialText = "",
                                                left = (nx - 0.1f).coerceIn(0f, 0.65f),
                                                top = ny.coerceIn(0f, 0.9f),
                                                width = 0.35f,
                                                height = 0.08f
                                            )
                                        }
                                        EditorTool.NOTE -> {
                                            textDialogState = TextEditDialogData(
                                                editingId = null,
                                                isWhiteout = false,
                                                isNote = true,
                                                initialText = "",
                                                left = nx.coerceIn(0f, 0.92f),
                                                top = ny.coerceIn(0f, 0.92f),
                                                width = 0.06f,
                                                height = 0.045f
                                            )
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                            .pointerInput(uiState.activeTool, uiState.activeColorArgb, uiState.strokeWidthNorm, uiState.selectedAnnotationId, canvasSize, bmp) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                        val pt = PointNorm((start.x / w).coerceIn(0f, 1f), (start.y / h).coerceIn(0f, 1f))
                                        when (uiState.activeTool) {
                                            EditorTool.PEN, EditorTool.MARKER -> liveStroke = listOf(pt)
                                            EditorTool.SELECT -> {
                                                val hit = findHitAnnotation(uiState.pageAnnotations, pt.x, pt.y)
                                                onSelectAnnotation(hit?.id)
                                            }
                                            EditorTool.ERASER -> {
                                                findHitAnnotation(uiState.pageAnnotations, pt.x, pt.y)?.let {
                                                    onDeleteAnnotation(it.id)
                                                }
                                            }
                                            else -> {
                                                dragStartNorm = pt
                                                dragCurrentNorm = pt
                                            }
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                        val cur = PointNorm((change.position.x / w).coerceIn(0f, 1f), (change.position.y / h).coerceIn(0f, 1f))
                                        when (uiState.activeTool) {
                                            EditorTool.PEN, EditorTool.MARKER -> liveStroke = liveStroke + cur
                                            EditorTool.SELECT -> {
                                                val selId = uiState.selectedAnnotationId ?: return@detectDragGestures
                                                val dx = dragAmount.x / w
                                                val dy = dragAmount.y / h
                                                onUpdateAnnotation(selId, false) { p ->
                                                    p.copy(
                                                        left = (p.left + dx).coerceIn(0f, 1f - p.width.coerceAtMost(0.95f)),
                                                        top = (p.top + dy).coerceIn(0f, 1f - p.height.coerceAtMost(0.95f))
                                                    )
                                                }
                                            }
                                            EditorTool.ERASER -> {
                                                findHitAnnotation(uiState.pageAnnotations, cur.x, cur.y)?.let {
                                                    onDeleteAnnotation(it.id)
                                                }
                                            }
                                            else -> dragCurrentNorm = cur
                                        }
                                    },
                                    onDragEnd = {
                                        when (uiState.activeTool) {
                                            EditorTool.PEN -> {
                                                if (liveStroke.size >= 2) {
                                                    onAddAnnotation(
                                                        AnnotationType.INK,
                                                        AnnotationPayload(
                                                            points = liveStroke,
                                                            colorArgb = uiState.activeColorArgb,
                                                            alpha = 1f,
                                                            strokeWidthNorm = uiState.strokeWidthNorm
                                                        )
                                                    )
                                                }
                                                liveStroke = emptyList()
                                            }
                                            EditorTool.MARKER -> {
                                                if (liveStroke.size >= 2) {
                                                    onAddAnnotation(
                                                        AnnotationType.INK,
                                                        AnnotationPayload(
                                                            points = liveStroke,
                                                            colorArgb = uiState.activeColorArgb,
                                                            alpha = 0.38f,
                                                            strokeWidthNorm = uiState.strokeWidthNorm * 3.5f
                                                        )
                                                    )
                                                }
                                                liveStroke = emptyList()
                                            }
                                            EditorTool.HIGHLIGHT, EditorTool.UNDERLINE, EditorTool.STRIKEOUT -> {
                                                val s = dragStartNorm
                                                val e = dragCurrentNorm
                                                if (s != null && e != null) {
                                                    val left = minOf(s.x, e.x)
                                                    val top = minOf(s.y, e.y)
                                                    val rw = abs(e.x - s.x).coerceAtLeast(0.04f)
                                                    val rh = abs(e.y - s.y).coerceAtLeast(0.025f)
                                                    val type = when (uiState.activeTool) {
                                                        EditorTool.HIGHLIGHT -> AnnotationType.HIGHLIGHT
                                                        EditorTool.UNDERLINE -> AnnotationType.UNDERLINE
                                                        else -> AnnotationType.STRIKEOUT
                                                    }
                                                    onAddAnnotation(
                                                        type,
                                                        AnnotationPayload(
                                                            left = left,
                                                            top = top,
                                                            width = rw,
                                                            height = rh,
                                                            colorArgb = uiState.activeColorArgb,
                                                            strokeWidthNorm = uiState.strokeWidthNorm
                                                        )
                                                    )
                                                }
                                            }
                                            EditorTool.RECT, EditorTool.CIRCLE, EditorTool.LINE, EditorTool.ARROW -> {
                                                val s = dragStartNorm
                                                val e = dragCurrentNorm
                                                if (s != null && e != null) {
                                                    val isLineLike = uiState.activeTool == EditorTool.LINE || uiState.activeTool == EditorTool.ARROW
                                                    val left = if (isLineLike) s.x else minOf(s.x, e.x)
                                                    val top = if (isLineLike) s.y else minOf(s.y, e.y)
                                                    val rw = if (isLineLike) e.x - s.x else abs(e.x - s.x).coerceAtLeast(0.03f)
                                                    val rh = if (isLineLike) e.y - s.y else abs(e.y - s.y).coerceAtLeast(0.03f)
                                                    val kind = when (uiState.activeTool) {
                                                        EditorTool.RECT -> ShapeKind.RECTANGLE
                                                        EditorTool.CIRCLE -> ShapeKind.CIRCLE
                                                        EditorTool.LINE -> ShapeKind.LINE
                                                        else -> ShapeKind.ARROW
                                                    }
                                                    onAddAnnotation(
                                                        AnnotationType.SHAPE,
                                                        AnnotationPayload(
                                                            left = left,
                                                            top = top,
                                                            width = rw,
                                                            height = rh,
                                                            colorArgb = uiState.activeColorArgb,
                                                            strokeWidthNorm = uiState.strokeWidthNorm,
                                                            shapeKind = kind
                                                        )
                                                    )
                                                }
                                            }
                                            EditorTool.WHITEOUT -> {
                                                val s = dragStartNorm
                                                val e = dragCurrentNorm
                                                if (s != null && e != null) {
                                                    val left = minOf(s.x, e.x)
                                                    val top = minOf(s.y, e.y)
                                                    val rw = abs(e.x - s.x).coerceAtLeast(0.05f)
                                                    val rh = abs(e.y - s.y).coerceAtLeast(0.03f)
                                                    val sampledBg = sampleBackgroundColor(bmp, left, top)
                                                    textDialogState = TextEditDialogData(
                                                        editingId = null,
                                                        isWhiteout = true,
                                                        isNote = false,
                                                        initialText = "",
                                                        left = left,
                                                        top = top,
                                                        width = rw,
                                                        height = rh,
                                                        bgColorArgb = sampledBg
                                                    )
                                                }
                                            }
                                            else -> Unit
                                        }
                                        dragStartNorm = null
                                        dragCurrentNorm = null
                                    },
                                    onDragCancel = {
                                        liveStroke = emptyList()
                                        dragStartNorm = null
                                        dragCurrentNorm = null
                                    }
                                )
                            }
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Editable PDF page",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Draw vector annotations & images/signatures
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            uiState.pageAnnotations.forEach { ann ->
                                drawAnnotationOnCanvas(ann, ann.id == uiState.selectedAnnotationId)
                            }
                            if (liveStroke.size >= 2) {
                                val strokeColor = Color(uiState.activeColorArgb.toInt()).copy(
                                    alpha = if (uiState.activeTool == EditorTool.MARKER) 0.38f else 1f
                                )
                                val width = (if (uiState.activeTool == EditorTool.MARKER) uiState.strokeWidthNorm * 3.5f else uiState.strokeWidthNorm) * size.width
                                drawPolyline(liveStroke, strokeColor, width)
                            }
                            val s = dragStartNorm
                            val e = dragCurrentNorm
                            if (s != null && e != null) {
                                drawRect(
                                    color = Color(uiState.activeColorArgb.toInt()).copy(alpha = 0.25f),
                                    topLeft = Offset(minOf(s.x, e.x) * size.width, minOf(s.y, e.y) * size.height),
                                    size = Size(abs(e.x - s.x) * size.width, abs(e.y - s.y) * size.height)
                                )
                            }
                        }

                        // Overlay crisp Android bitmaps for Images/Signatures & text labels for TextBox/Whiteout
                        uiState.pageAnnotations.forEach { ann ->
                            if (ann.type == AnnotationType.IMAGE || ann.type == AnnotationType.SIGNATURE) {
                                val imgBmp by produceState<Bitmap?>(null, ann.payload.assetPath) {
                                    value = withContext(Dispatchers.IO) {
                                        runCatching { BitmapFactory.decodeFile(ann.payload.assetPath) }.getOrNull()
                                    }
                                }
                                val ready = imgBmp
                                if (ready != null && canvasSize.width > 0) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                    ) {
                                        Image(
                                            bitmap = ready.asImageBitmap(),
                                            contentDescription = ann.type.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .offsetPx(
                                                    (ann.payload.left * canvasSize.width).roundToInt(),
                                                    (ann.payload.top * canvasSize.height).roundToInt()
                                                )
                                                .size(
                                                    width = (ann.payload.width * canvasSize.width / context.resources.displayMetrics.density).dp,
                                                    height = (ann.payload.height * canvasSize.height / context.resources.displayMetrics.density).dp
                                                )
                                        )
                                    }
                                }
                            } else if ((ann.type == AnnotationType.TEXT_BOX || ann.type == AnnotationType.WHITEOUT) && ann.payload.text.isNotBlank() && canvasSize.width > 0) {
                                Box(
                                    modifier = Modifier
                                        .offsetPx(
                                            (ann.payload.left * canvasSize.width).roundToInt(),
                                            (ann.payload.top * canvasSize.height).roundToInt()
                                        )
                                        .size(
                                            width = (ann.payload.width * canvasSize.width / context.resources.displayMetrics.density).dp,
                                            height = (ann.payload.height * canvasSize.height / context.resources.displayMetrics.density).dp
                                        )
                                        .padding(2.dp)
                                ) {
                                    Text(
                                        text = ann.payload.text,
                                        color = Color(ann.payload.colorArgb.toInt()),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSignatureSheet) {
        SignaturePickerSheet(
            signatures = uiState.savedSignatures,
            onPick = { sig ->
                showSignatureSheet = false
                onPlaceSignature(sig)
            },
            onCreateNew = {
                showSignatureSheet = false
                onOpenSignatureStudio()
            },
            onDismiss = { showSignatureSheet = false }
        )
    }

    textDialogState?.let { dialog ->
        TextAnnotationDialog(
            data = dialog,
            onConfirm = { text, fontSize, font, align, usePureWhite ->
                if (dialog.editingId != null) {
                    onUpdateAnnotation(dialog.editingId, true) { p ->
                        p.copy(
                            text = text,
                            fontSizeSp = fontSize,
                            textFont = font,
                            textAlign = align,
                            bgColorArgb = if (usePureWhite) 0xFFFFFFFFL else dialog.bgColorArgb
                        )
                    }
                } else {
                    val type = when {
                        dialog.isWhiteout -> AnnotationType.WHITEOUT
                        dialog.isNote -> AnnotationType.NOTE
                        else -> AnnotationType.TEXT_BOX
                    }
                    onAddAnnotation(
                        type,
                        AnnotationPayload(
                            left = dialog.left,
                            top = dialog.top,
                            width = dialog.width,
                            height = dialog.height,
                            colorArgb = uiState.activeColorArgb,
                            text = text,
                            fontSizeSp = fontSize,
                            textFont = font,
                            textAlign = align,
                            bgColorArgb = if (usePureWhite) 0xFFFFFFFFL else dialog.bgColorArgb
                        )
                    )
                }
                textDialogState = null
            },
            onDismiss = { textDialogState = null }
        )
    }

    if (showFlattenConfirm) {
        AlertDialog(
            onDismissRequest = { showFlattenConfirm = false },
            title = { Text("Flatten PDF?") },
            text = {
                Text("This permanently bakes all ${uiState.allAnnotations.size} edit(s), text overlays, images, and signatures into the PDF pages so recipients cannot move or delete them.")
            },
            confirmButton = {
                Button(onClick = {
                    showFlattenConfirm = false
                    onFlattenAll()
                }) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Flatten")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFlattenConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

private fun Modifier.offsetPx(x: Int, y: Int): Modifier =
    this.offset { IntOffset(x, y) }

private data class TextEditDialogData(
    val editingId: Long?,
    val isWhiteout: Boolean,
    val isNote: Boolean,
    val initialText: String,
    val initialFontSize: Float = 14f,
    val initialFont: TextFontKind = TextFontKind.SANS,
    val initialAlign: TextAlignKind = TextAlignKind.LEFT,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val bgColorArgb: Long = 0xFFFFFFFFL
)

@Composable
private fun SelectedItemBar(
    annotation: PageAnnotation,
    onEditText: () -> Unit,
    onScale: (Float) -> Unit,
    onRotate: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (annotation.type in setOf(AnnotationType.TEXT_BOX, AnnotationType.WHITEOUT, AnnotationType.NOTE)) {
            IconButton(onClick = onEditText) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit text")
            }
        }
        IconButton(onClick = { onScale(0.85f) }) {
            Icon(Icons.Rounded.ZoomOut, contentDescription = "Smaller")
        }
        IconButton(onClick = { onScale(1.18f) }) {
            Icon(Icons.Rounded.ZoomIn, contentDescription = "Larger")
        }
        if (annotation.type == AnnotationType.IMAGE || annotation.type == AnnotationType.SIGNATURE) {
            IconButton(onClick = onRotate) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate 90°")
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun TextAnnotationDialog(
    data: TextEditDialogData,
    onConfirm: (String, Float, TextFontKind, TextAlignKind, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(data.initialText) }
    var fontSize by remember { mutableStateOf(data.initialFontSize) }
    var font by remember { mutableStateOf(data.initialFont) }
    var align by remember { mutableStateOf(data.initialAlign) }
    var usePureWhite by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    data.isWhiteout -> "Whiteout Cover & Replace Text"
                    data.isNote -> "Sticky Note"
                    else -> "Text Box"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (data.isWhiteout) "Replacement text (optional)" else "Text") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (!data.isNote) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextFontKind.entries.forEach { fk ->
                            FilterChip(selected = font == fk, onClick = { font = fk }, label = { Text(fk.name) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextAlignKind.entries.forEach { ak ->
                            FilterChip(selected = align == ak, onClick = { align = ak }, label = { Text(ak.name) })
                        }
                    }
                }
                if (data.isWhiteout) {
                    FilterChip(
                        selected = usePureWhite,
                        onClick = { usePureWhite = !usePureWhite },
                        label = { Text(if (usePureWhite) "Patch: Pure White" else "Patch: Auto-Sampled BG") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text, fontSize, font, align, usePureWhite) },
                enabled = data.isWhiteout || text.isNotBlank()
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignaturePickerSheet(
    signatures: List<SignatureEntity>,
    onPick: (SignatureEntity) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Place Signature", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onCreateNew) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
            if (signatures.isEmpty()) {
                Text(
                    "Create a reusable signature by drawing, typing, or scanning white paper.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onCreateNew, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Signature Studio")
                }
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(signatures, key = { it.id }) { sig ->
                        val bmp by produceState<Bitmap?>(null, sig.imagePath) {
                            value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(sig.imagePath) }.getOrNull() }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPick(sig) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(width = 120.dp, height = 42.dp)) {
                                    bmp?.let {
                                        Image(
                                            bitmap = it.asImageBitmap(),
                                            contentDescription = sig.label,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(sig.label, color = Color(0xFF1A1D21), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawAnnotationOnCanvas(ann: PageAnnotation, isSelected: Boolean) {
    val p = ann.payload
    val color = Color(p.colorArgb.toInt()).copy(alpha = p.alpha)
    val strokeW = (p.strokeWidthNorm * size.width).coerceAtLeast(2f)

    when (ann.type) {
        AnnotationType.HIGHLIGHT -> {
            drawRect(
                color = Color(p.colorArgb.toInt()).copy(alpha = 0.35f),
                topLeft = Offset(p.left * size.width, p.top * size.height),
                size = Size(p.width * size.width, p.height * size.height)
            )
        }
        AnnotationType.UNDERLINE -> {
            val y = (p.top + p.height) * size.height
            drawLine(color, Offset(p.left * size.width, y), Offset((p.left + p.width) * size.width, y), strokeW)
        }
        AnnotationType.STRIKEOUT -> {
            val y = (p.top + p.height / 2f) * size.height
            drawLine(color, Offset(p.left * size.width, y), Offset((p.left + p.width) * size.width, y), strokeW)
        }
        AnnotationType.INK -> drawPolyline(p.points, color, strokeW)
        AnnotationType.SHAPE -> {
            val sx = p.left * size.width
            val sy = p.top * size.height
            val sw = p.width * size.width
            val sh = p.height * size.height
            when (p.shapeKind) {
                ShapeKind.RECTANGLE -> drawRect(color, Offset(sx, sy), Size(sw, sh), style = Stroke(strokeW))
                ShapeKind.CIRCLE -> drawOval(color, Offset(sx, sy), Size(sw, sh), style = Stroke(strokeW))
                ShapeKind.LINE -> drawLine(color, Offset(sx, sy), Offset(sx + sw, sy + sh), strokeW)
                ShapeKind.ARROW -> {
                    val ex = sx + sw
                    val ey = sy + sh
                    drawLine(color, Offset(sx, sy), Offset(ex, ey), strokeW)
                    val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                    val head = (strokeW * 4f).coerceIn(14f, 36f).toDouble()
                    drawLine(color, Offset(ex, ey), Offset((ex + head * cos(angle + Math.toRadians(150.0))).toFloat(), (ey + head * sin(angle + Math.toRadians(150.0))).toFloat()), strokeW)
                    drawLine(color, Offset(ex, ey), Offset((ex + head * cos(angle - Math.toRadians(150.0))).toFloat(), (ey + head * sin(angle - Math.toRadians(150.0))).toFloat()), strokeW)
                }
            }
        }
        AnnotationType.WHITEOUT -> {
            drawRect(
                color = Color(p.bgColorArgb.toInt()),
                topLeft = Offset(p.left * size.width, p.top * size.height),
                size = Size(p.width * size.width, p.height * size.height)
            )
        }
        AnnotationType.NOTE -> {
            drawRect(
                color = Color(0xFFFFD54F),
                topLeft = Offset(p.left * size.width, p.top * size.height),
                size = Size(p.width * size.width, p.height * size.height)
            )
            drawRect(
                color = Color(0xFF8D6E00),
                topLeft = Offset(p.left * size.width, p.top * size.height),
                size = Size(p.width * size.width, p.height * size.height),
                style = Stroke(2f)
            )
        }
        AnnotationType.TEXT_BOX, AnnotationType.IMAGE, AnnotationType.SIGNATURE -> Unit
    }

    if (isSelected) {
        drawRect(
            color = Color(0xFF7FB2FF),
            topLeft = Offset(p.left * size.width - 4f, p.top * size.height - 4f),
            size = Size((p.width * size.width).coerceAtLeast(24f) + 8f, (p.height * size.height).coerceAtLeast(24f) + 8f),
            style = Stroke(3f)
        )
    }
}

private fun DrawScope.drawPolyline(points: List<PointNorm>, color: Color, width: Float) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x * size.width, points.first().y * size.height)
        for (i in 1 until points.size) {
            lineTo(points[i].x * size.width, points[i].y * size.height)
        }
    }
    drawPath(path, color = color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun findHitAnnotation(list: List<PageAnnotation>, nx: Float, ny: Float): PageAnnotation? {
    return list.asReversed().firstOrNull { ann ->
        val p = ann.payload
        if (ann.type == AnnotationType.INK && p.points.isNotEmpty()) {
            p.points.any { hypot(it.x - nx, it.y - ny) < 0.04f }
        } else {
            val l = minOf(p.left, p.left + p.width) - 0.02f
            val r = maxOf(p.left, p.left + p.width) + 0.02f
            val t = minOf(p.top, p.top + p.height) - 0.02f
            val b = maxOf(p.top, p.top + p.height) + 0.02f
            nx in l..r && ny in t..b
        }
    }
}

private fun sampleBackgroundColor(bitmap: Bitmap, normX: Float, normY: Float): Long {
    val px = (normX * bitmap.width).toInt().coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
    val py = (normY * bitmap.height).toInt().coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
    return runCatching { bitmap.getPixel(px, py).toLong() and 0xFFFFFFFFL }.getOrDefault(0xFFFFFFFFL)
}

private fun toolIcon(tool: EditorTool): ImageVector = when (tool) {
    EditorTool.SELECT -> Icons.Rounded.NearMe
    EditorTool.PEN -> Icons.Rounded.Draw
    EditorTool.MARKER -> Icons.Rounded.BorderColor
    EditorTool.HIGHLIGHT -> Icons.Rounded.Highlight
    EditorTool.UNDERLINE -> Icons.Rounded.FormatUnderlined
    EditorTool.STRIKEOUT -> Icons.Rounded.FormatStrikethrough
    EditorTool.RECT -> Icons.Rounded.Rectangle
    EditorTool.CIRCLE -> Icons.Rounded.Circle
    EditorTool.LINE -> Icons.Rounded.HorizontalRule
    EditorTool.ARROW -> Icons.AutoMirrored.Rounded.ArrowForward
    EditorTool.TEXT_BOX -> Icons.Rounded.TextFields
    EditorTool.WHITEOUT -> Icons.Rounded.AutoFixHigh
    EditorTool.NOTE -> Icons.AutoMirrored.Rounded.StickyNote2
    EditorTool.IMAGE -> Icons.Rounded.Image
    EditorTool.SIGNATURE -> Icons.Rounded.Edit
    EditorTool.ERASER -> Icons.Rounded.CleaningServices
}
