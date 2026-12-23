package com.perfectpdf.app.feature.scanner

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PictureAsPdf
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.monetization.AdManager
import com.perfectpdf.app.core.monetization.AdTriggerAction
import com.perfectpdf.app.core.scanner.ExportMargin
import com.perfectpdf.app.core.scanner.ExportPageSize
import com.perfectpdf.app.core.scanner.ScanFilterMode
import com.perfectpdf.app.core.scanner.ScanImageProcessor
import com.perfectpdf.app.core.scanner.ScanMode
import com.perfectpdf.app.core.scanner.ScannerSessionHolder
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanReviewScreen(
    sessionHolder: ScannerSessionHolder,
    documentRepository: DocumentRepository,
    adManager: AdManager,
    onExportedOpenReader: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val pages by sessionHolder.pages.collectAsState()
    val mode by sessionHolder.mode.collectAsState()

    var selectedIndex by remember { mutableIntStateOf(0) }
    val safeIndex = selectedIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val activePage = pages.getOrNull(safeIndex)

    var showExportSheet by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }

    val addImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val added = uris.mapNotNull { uri ->
                    ScanImageProcessor.copyUriToStaging(context, uri, sessionHolder.stagingDir)
                }
                sessionHolder.addPages(added)
            }
        }
    }

    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        activePage?.id,
        activePage?.filter,
        activePage?.brightness,
        activePage?.contrast,
        activePage?.rotationDegrees
    ) {
        value = activePage?.let { ScanImageProcessor.renderEnhancedBitmap(it, maxDimension = 1200) }
    }

    DisposableEffect(previewBitmap) {
        val bmp = previewBitmap
        onDispose {
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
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
                        text = if (pages.isEmpty()) "Review Scan" else "Page ${safeIndex + 1} of ${pages.size}",
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            addImagesLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Add pages")
                    }
                    Button(
                        onClick = { showExportSheet = true },
                        enabled = pages.isNotEmpty() && !isExporting,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save PDF")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (activePage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("No pages staged yet. Add images or capture a scan.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            if (isExporting) {
                LinearProgressIndicator(
                    progress = { exportProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Large enhanced preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(Color(0xFF0A0C0E))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Scan preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator()
                }
            }

            // Page filmstrip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(pages, key = { _, p -> p.id }) { idx, page ->
                    val thumb by produceState<Bitmap?>(initialValue = null, page.id, page.filter, page.rotationDegrees) {
                        value = ScanImageProcessor.renderEnhancedBitmap(page, maxDimension = 220)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = if (idx == safeIndex) 2.dp else 1.dp,
                            color = if (idx == safeIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .size(width = 58.dp, height = 76.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedIndex = idx }
                    ) {
                        Box(contentAlignment = Alignment.BottomCenter) {
                            val t = thumb
                            if (t != null && !t.isRecycled) {
                                Image(
                                    bitmap = t.asImageBitmap(),
                                    contentDescription = "Thumb ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .padding(vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            // Page actions row (reorder, rotate, split book spread, delete)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = {
                        sessionHolder.movePage(safeIndex, safeIndex - 1)
                        selectedIndex = (safeIndex - 1).coerceAtLeast(0)
                    },
                    enabled = safeIndex > 0
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Move left")
                }
                IconButton(
                    onClick = {
                        sessionHolder.movePage(safeIndex, safeIndex + 1)
                        selectedIndex = (safeIndex + 1).coerceAtMost(pages.lastIndex)
                    },
                    enabled = safeIndex < pages.lastIndex
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Move right")
                }
                IconButton(
                    onClick = {
                        sessionHolder.updatePage(
                            activePage.copy(rotationDegrees = (activePage.rotationDegrees + 90) % 360)
                        )
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate 90°")
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            val split = ScanImageProcessor.splitBookSpread(activePage, sessionHolder.stagingDir)
                            sessionHolder.replacePageWithMany(activePage.id, split)
                            snackbarHostState.showSnackbar("Split into 2 sequential pages")
                        }
                    }
                ) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = "Split book spread")
                }
                IconButton(
                    onClick = {
                        sessionHolder.removePage(activePage.id)
                        if (selectedIndex >= pages.lastIndex) {
                            selectedIndex = (pages.size - 2).coerceAtLeast(0)
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Remove page", tint = MaterialTheme.colorScheme.error)
                }
            }

            // Enhancement controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Filter", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (pages.size > 1) {
                        TextButton(onClick = {
                            sessionHolder.applyFilterToAll(activePage.filter)
                            scope.launch { snackbarHostState.showSnackbar("Applied ${activePage.filter.label} to all pages") }
                        }) {
                            Text("Apply to all")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ScanFilterMode.entries.forEach { filter ->
                        FilterChip(
                            selected = activePage.filter == filter,
                            onClick = { sessionHolder.updatePage(activePage.copy(filter = filter)) },
                            label = { Text(filter.label, maxLines = 1) }
                        )
                    }
                }

                Text("Brightness (${activePage.brightness.toInt()})", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = activePage.brightness,
                    onValueChange = { sessionHolder.updatePage(activePage.copy(brightness = it)) },
                    valueRange = -80f..80f
                )

                Text("Contrast (${String.format(java.util.Locale.US, "%.2f", activePage.contrast)}x)", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = activePage.contrast,
                    onValueChange = { sessionHolder.updatePage(activePage.copy(contrast = it)) },
                    valueRange = 0.6f..1.8f
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showExportSheet) {
        ExportPdfSheet(
            initialIdCardMode = mode == ScanMode.ID_CARD && pages.size >= 2,
            canUseIdCardMode = pages.size >= 2,
            onExport = { filename, pageSize, margin, idCard ->
                showExportSheet = false
                scope.launch {
                    isExporting = true
                    exportProgress = 0f
                    val safeName = FileFormatters.ensurePdfExtension(filename)
                    val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                    val targetFile = File(docsDir, "scan_${UUID.randomUUID().toString().take(8)}.pdf")

                    val exportResult = ScanImageProcessor.exportToPdf(
                        pages = pages,
                        outputFile = targetFile,
                        pageSize = pageSize,
                        margin = margin,
                        idCardMode = idCard,
                        onProgress = { exportProgress = it }
                    )

                    exportResult
                        .onSuccess { pdfFile ->
                            val regResult = documentRepository.registerExistingPdfFile(pdfFile, safeName)
                            isExporting = false
                            regResult
                                .onSuccess { doc ->
                                    sessionHolder.clearSession()
                                    adManager.maybeShowInterstitial(AdTriggerAction.SCAN_EXPORT)
                                    onExportedOpenReader(doc.id)
                                }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "Saved file but failed to index.")
                                }
                        }
                        .onFailure { err ->
                            isExporting = false
                            snackbarHostState.showSnackbar(err.message ?: "Export failed.")
                        }
                }
            },
            onDismiss = { showExportSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportPdfSheet(
    initialIdCardMode: Boolean,
    canUseIdCardMode: Boolean,
    onExport: (String, ExportPageSize, ExportMargin, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var filename by remember { mutableStateOf("Scan_${System.currentTimeMillis() / 1000}") }
    var pageSize by remember { mutableStateOf(ExportPageSize.A4) }
    var margin by remember { mutableStateOf(ExportMargin.SMALL) }
    var idCardMode by remember { mutableStateOf(initialIdCardMode) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Export watermark-free PDF", style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = filename,
                onValueChange = { filename = it },
                singleLine = true,
                label = { Text("Document name") },
                suffix = { Text(".pdf") },
                modifier = Modifier.fillMaxWidth()
            )

            if (canUseIdCardMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ID Card A4 Layout", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Combine first 2 captures (front + back) onto one A4 page",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = idCardMode, onCheckedChange = { idCardMode = it })
                }
            }

            if (!idCardMode) {
                Text("Page size", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportPageSize.entries.forEach { size ->
                        FilterChip(
                            selected = pageSize == size,
                            onClick = { pageSize = size },
                            label = { Text(size.label) }
                        )
                    }
                }

                Text("Margins", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportMargin.entries.forEach { m ->
                        FilterChip(
                            selected = margin == m,
                            onClick = { margin = m },
                            label = { Text(m.label) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { onExport(filename, pageSize, margin, idCardMode) },
                enabled = filename.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Export PDF")
            }
        }
    }
}
