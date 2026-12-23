package com.perfectpdf.app.feature.tools

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Image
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.pdf.PageNumberFormat
import com.perfectpdf.app.core.pdf.PageNumberPosition
import com.perfectpdf.app.core.pdf.PdfWatermarkEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatermarkStampScreen(
    documentRepository: DocumentRepository,
    onOpenReader: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val allDocs by documentRepository.observeAllDocuments().collectAsState(initial = emptyList())

    var activeTab by remember { mutableIntStateOf(0) }
    var selectedDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    var wmText by remember { mutableStateOf("CONFIDENTIAL") }
    var wmImagePath by remember { mutableStateOf<String?>(null) }
    var opacity by remember { mutableFloatStateOf(0.28f) }
    var angle by remember { mutableFloatStateOf(40f) }
    var tiled by remember { mutableStateOf(false) }
    var colorArgb by remember { mutableLongStateOf(0xFFE53935L) }

    var selectedStamp by remember { mutableStateOf(PdfWatermarkEngine.PRESET_STAMPS.first()) }
    var customStamp by remember { mutableStateOf("") }
    var stampAllPages by remember { mutableStateOf(false) }

    var numberPosition by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }
    var numberFormat by remember { mutableStateOf(PageNumberFormat.PAGE_X_OF_Y) }
    var startPageText by remember { mutableStateOf("1") }

    var isBusy by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) {
                    runCatching {
                        val dest = File(context.cacheDir, "wm_${UUID.randomUUID().toString().take(8)}.png")
                        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                            ?: return@runCatching null
                        try {
                            FileOutputStream(dest).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, it) }
                            dest.absolutePath
                        } finally {
                            bmp.recycle()
                        }
                    }.getOrNull()
                }
                wmImagePath = path
            }
        }
    }

    val swatches = listOf(0xFF4B5563L, 0xFFE53935L, 0xFF2171E5L, 0xFF1B873FL)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Watermark, Stamps & Numbers") }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Watermark") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Stamp") })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Numbers") })
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SelectedDocumentCard(document = selectedDoc, onPickClick = { showPicker = true })

                if (activeTab == 0) {
                    OutlinedTextField(
                        value = wmText,
                        onValueChange = { wmText = it },
                        singleLine = true,
                        label = { Text("Watermark text") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (wmImagePath == null) "Or pick image watermark" else "Image watermark selected (tap to change)")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Color", style = MaterialTheme.typography.labelLarge)
                        swatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb.toInt()))
                                    .border(if (colorArgb == argb) 3.dp else 1.dp, if (colorArgb == argb) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                                    .clickable { colorArgb = argb }
                            )
                        }
                    }
                    Text("Opacity (${(opacity * 100).toInt()}%)")
                    Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..0.85f)
                    Text("Angle (${angle.toInt()}°)")
                    Slider(value = angle, onValueChange = { angle = it }, valueRange = -60f..60f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tile across entire page")
                        Switch(checked = tiled, onCheckedChange = { tiled = it })
                    }
                    Button(
                        onClick = {
                            val doc = selectedDoc ?: return@Button
                            scope.launch {
                                isBusy = true
                                val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                val outFile = File(docsDir, "wm_${UUID.randomUUID().toString().take(8)}.pdf")
                                val imgPath = wmImagePath
                                val res = if (imgPath != null) {
                                    PdfWatermarkEngine.applyImageWatermark(File(doc.localPath), outFile, File(imgPath), opacity)
                                } else {
                                    PdfWatermarkEngine.applyTextWatermark(File(doc.localPath), outFile, wmText, opacity, angle, tiled, colorArgb)
                                }
                                res.onSuccess { f ->
                                    documentRepository.registerExistingPdfFile(f, "${doc.displayName.removeSuffix(".pdf")}_watermarked.pdf")
                                        .onSuccess { newDoc ->
                                            isBusy = false
                                            onOpenReader(newDoc.id)
                                        }
                                }.onFailure { err ->
                                    isBusy = false
                                    snackbarHostState.showSnackbar(err.message ?: "Watermark failed.")
                                }
                            }
                        },
                        enabled = selectedDoc != null && !isBusy && (wmText.isNotBlank() || wmImagePath != null),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Apply Watermark") }
                } else if (activeTab == 1) {
                    Text("Quick Stamps", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfWatermarkEngine.PRESET_STAMPS.take(3).forEach { s ->
                            FilterChip(selected = customStamp.isBlank() && selectedStamp == s, onClick = { selectedStamp = s; customStamp = "" }, label = { Text(s) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfWatermarkEngine.PRESET_STAMPS.drop(3).forEach { s ->
                            FilterChip(selected = customStamp.isBlank() && selectedStamp == s, onClick = { selectedStamp = s; customStamp = "" }, label = { Text(s) })
                        }
                    }
                    OutlinedTextField(
                        value = customStamp,
                        onValueChange = { customStamp = it },
                        singleLine = true,
                        label = { Text("Or custom stamp text") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Apply to all pages (off = page 1 only)")
                        Switch(checked = stampAllPages, onCheckedChange = { stampAllPages = it })
                    }
                    Button(
                        onClick = {
                            val doc = selectedDoc ?: return@Button
                            scope.launch {
                                isBusy = true
                                val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                val outFile = File(docsDir, "stamp_${UUID.randomUUID().toString().take(8)}.pdf")
                                val text = customStamp.ifBlank { selectedStamp }
                                PdfWatermarkEngine.applyStamp(
                                    sourceFile = File(doc.localPath),
                                    outputFile = outFile,
                                    stampText = text,
                                    colorArgb = colorArgb,
                                    targetPageIndices = if (stampAllPages) emptyList() else listOf(0)
                                ).onSuccess { f ->
                                    documentRepository.registerExistingPdfFile(f, "${doc.displayName.removeSuffix(".pdf")}_stamped.pdf")
                                        .onSuccess { newDoc ->
                                            isBusy = false
                                            onOpenReader(newDoc.id)
                                        }
                                }.onFailure { err ->
                                    isBusy = false
                                    snackbarHostState.showSnackbar(err.message ?: "Stamp failed.")
                                }
                            }
                        },
                        enabled = selectedDoc != null && !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Apply Stamp") }
                } else {
                    Text("Position", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    PageNumberPosition.entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { pos ->
                                FilterChip(selected = numberPosition == pos, onClick = { numberPosition = pos }, label = { Text(pos.label) })
                            }
                        }
                    }
                    Text("Format", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PageNumberFormat.entries.forEach { fmt ->
                            FilterChip(selected = numberFormat == fmt, onClick = { numberFormat = fmt }, label = { Text(fmt.label) })
                        }
                    }
                    OutlinedTextField(
                        value = startPageText,
                        onValueChange = { startPageText = it.filter { ch -> ch.isDigit() } },
                        singleLine = true,
                        label = { Text("Start numbering at page") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val doc = selectedDoc ?: return@Button
                            scope.launch {
                                isBusy = true
                                val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                val outFile = File(docsDir, "num_${UUID.randomUUID().toString().take(8)}.pdf")
                                val startPage = (startPageText.toIntOrNull() ?: 1).coerceAtLeast(1)
                                PdfWatermarkEngine.applyPageNumbers(
                                    sourceFile = File(doc.localPath),
                                    outputFile = outFile,
                                    position = numberPosition,
                                    format = numberFormat,
                                    startPageOneBased = startPage
                                ).onSuccess { f ->
                                    documentRepository.registerExistingPdfFile(f, "${doc.displayName.removeSuffix(".pdf")}_numbered.pdf")
                                        .onSuccess { newDoc ->
                                            isBusy = false
                                            onOpenReader(newDoc.id)
                                        }
                                }.onFailure { err ->
                                    isBusy = false
                                    snackbarHostState.showSnackbar(err.message ?: "Page numbering failed.")
                                }
                            }
                        },
                        enabled = selectedDoc != null && !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Add Page Numbers") }
                }
            }
        }
    }

    if (showPicker) {
        LibraryDocumentPickerDialog(
            documents = allDocs.filterNot { it.isEncrypted },
            onSelect = { doc ->
                selectedDoc = doc
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}
