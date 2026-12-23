package com.perfectpdf.app.feature.editor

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfectpdf.app.core.data.db.entity.SignatureEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.editor.PointNorm
import com.perfectpdf.app.core.editor.SignatureProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureStudioScreen(
    documentRepository: DocumentRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedSignatures by documentRepository.observeSignatures().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Draw", "Type", "Scan")
    var signatureLabel by remember { mutableStateOf("My Signature") }
    var inkColor by remember { mutableStateOf(Color(0xFF111827)) }
    var strokeWidth by remember { mutableFloatStateOf(9f) }

    val completedStrokes = remember { mutableStateListOf<List<PointNorm>>() }
    var activeStroke by remember { mutableStateOf<List<PointNorm>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    var typedText by remember { mutableStateOf("") }
    var typedStyle by remember { mutableIntStateOf(0) }

    val scanImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = SignatureProcessor.saveScannedSignature(context, uri)
                if (result != null) {
                    documentRepository.insertSignature(
                        SignatureEntity(
                            label = signatureLabel.ifBlank { "Scanned Signature" },
                            imagePath = result.filePath,
                            sourceType = "SCANNED",
                            aspectRatio = result.aspectRatio
                        )
                    )
                    snackbarHostState.showSnackbar("Signature saved with transparent background")
                } else {
                    snackbarHostState.showSnackbar("Could not process signature image")
                }
            }
        }
    }

    val inkColors = listOf(Color(0xFF111827), Color(0xFF1E3A8A), Color(0xFF2171E5))

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Signature Studio") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(title) })
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = signatureLabel,
                    onValueChange = { signatureLabel = it },
                    singleLine = true,
                    label = { Text("Signature label") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedTab != 2) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Ink color", style = MaterialTheme.typography.labelLarge)
                        inkColors.forEach { c ->
                            val active = inkColor == c
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (active) 3.dp else 1.dp,
                                        color = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable { inkColor = c }
                            )
                        }
                    }
                }

                when (selectedTab) {
                    0 -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged { canvasSize = it }
                                    .pointerInput(canvasSize) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                                val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                                activeStroke = listOf(PointNorm((start.x / w).coerceIn(0f, 1f), (start.y / h).coerceIn(0f, 1f)))
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                                val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                                val p = PointNorm(
                                                    (change.position.x / w).coerceIn(0f, 1f),
                                                    (change.position.y / h).coerceIn(0f, 1f)
                                                )
                                                activeStroke = activeStroke + p
                                            },
                                            onDragEnd = {
                                                if (activeStroke.size >= 2) {
                                                    completedStrokes.add(activeStroke)
                                                }
                                                activeStroke = emptyList()
                                            },
                                            onDragCancel = { activeStroke = emptyList() }
                                        )
                                    }
                            ) {
                                val baselineY = size.height * 0.78f
                                drawLine(
                                    color = Color(0xFFD1D5DB),
                                    start = Offset(24f, baselineY),
                                    end = Offset(size.width - 24f, baselineY),
                                    strokeWidth = 2f
                                )
                                val all = if (activeStroke.isNotEmpty()) completedStrokes + listOf(activeStroke) else completedStrokes
                                all.forEach { pts ->
                                    if (pts.size < 2) return@forEach
                                    val path = Path().apply {
                                        moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                        for (i in 1 until pts.size) {
                                            val prev = pts[i - 1]
                                            val cur = pts[i]
                                            quadraticTo(
                                                prev.x * size.width, prev.y * size.height,
                                                ((prev.x + cur.x) / 2f) * size.width,
                                                ((prev.y + cur.y) / 2f) * size.height
                                            )
                                        }
                                        lineTo(pts.last().x * size.width, pts.last().y * size.height)
                                    }
                                    drawPath(
                                        path = path,
                                        color = inkColor,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                            }
                        }
                        Text("Stroke thickness", style = MaterialTheme.typography.labelLarge)
                        Slider(value = strokeWidth, onValueChange = { strokeWidth = it }, valueRange = 4f..18f)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    completedStrokes.clear()
                                    activeStroke = emptyList()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Clear")
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val res = SignatureProcessor.saveDrawnSignature(
                                            context = context,
                                            strokes = completedStrokes.toList(),
                                            colorArgb = inkColor.toArgb(),
                                            strokeWidthPx = strokeWidth
                                        )
                                        if (res != null) {
                                            documentRepository.insertSignature(
                                                SignatureEntity(
                                                    label = signatureLabel.ifBlank { "Drawn Signature" },
                                                    imagePath = res.filePath,
                                                    sourceType = "DRAWN",
                                                    aspectRatio = res.aspectRatio
                                                )
                                            )
                                            completedStrokes.clear()
                                            snackbarHostState.showSnackbar("Signature saved")
                                        }
                                    }
                                },
                                enabled = completedStrokes.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Save")
                            }
                        }
                    }

                    1 -> {
                        OutlinedTextField(
                            value = typedText,
                            onValueChange = { typedText = it },
                            label = { Text("Type your name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Script", "Serif", "Cursive", "Italic").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = typedStyle == idx,
                                    onClick = { typedStyle = idx },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = typedText.ifBlank { "Preview Signature" },
                                    color = inkColor.copy(alpha = if (typedText.isBlank()) 0.35f else 1f),
                                    fontSize = 36.sp,
                                    fontFamily = when (typedStyle) {
                                        0, 2 -> FontFamily.Cursive
                                        1 -> FontFamily.Serif
                                        else -> FontFamily.SansSerif
                                    },
                                    fontStyle = if (typedStyle == 2) FontStyle.Normal else FontStyle.Italic,
                                    fontWeight = if (typedStyle == 1) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = SignatureProcessor.saveTypedSignature(
                                        context = context,
                                        text = typedText,
                                        styleIndex = typedStyle,
                                        colorArgb = inkColor.toArgb()
                                    )
                                    if (res != null) {
                                        documentRepository.insertSignature(
                                            SignatureEntity(
                                                label = signatureLabel.ifBlank { typedText },
                                                imagePath = res.filePath,
                                                sourceType = "TYPED",
                                                aspectRatio = res.aspectRatio
                                            )
                                        )
                                        typedText = ""
                                        snackbarHostState.showSnackbar("Typed signature saved")
                                    }
                                }
                            },
                            enabled = typedText.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Save Typed Signature")
                        }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DocumentScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text("Scan Handwritten Signature", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Pick a photo of your signature on white paper. EZYpdfeasypdf removes the white background automatically into a crisp transparent PNG.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = {
                                        scanImageLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                ) {
                                    Text("Choose Signature Photo")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Saved Signatures (${savedSignatures.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                if (savedSignatures.isEmpty()) {
                    Text(
                        "No saved signatures yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(savedSignatures, key = { it.id }) { sig ->
                            val bmp by produceState<android.graphics.Bitmap?>(null, sig.imagePath) {
                                value = withContext(Dispatchers.IO) {
                                    runCatching { BitmapFactory.decodeFile(sig.imagePath) }.getOrNull()
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.width(156.dp)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val ready = bmp
                                        if (ready != null) {
                                            Image(
                                                bitmap = ready.asImageBitmap(),
                                                contentDescription = sig.label,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = sig.label,
                                            color = Color(0xFF1A1D21),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { scope.launch { documentRepository.deleteSignature(sig) } },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
