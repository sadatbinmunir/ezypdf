package com.perfectpdf.app.feature.tools

import android.graphics.Bitmap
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.pdf.OrganizerPageSpec
import com.perfectpdf.app.core.pdf.PdfBitmapCache
import com.perfectpdf.app.core.pdf.PdfOrganizerEngine
import com.perfectpdf.app.core.pdf.PdfRendererHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOrganizerScreen(
    initialDocumentId: Long?,
    documentRepository: DocumentRepository,
    bitmapCache: PdfBitmapCache,
    onSavedOpenReader: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val allDocs by documentRepository.observeAllDocuments().collectAsState(initial = emptyList())

    var selectedDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var showDocPicker by remember { mutableStateOf(false) }
    var pages by remember { mutableStateOf<List<OrganizerPageSpec>>(emptyList()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var rendererHelper by remember { mutableStateOf<PdfRendererHelper?>(null) }
    var showCropDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(initialDocumentId, allDocs) {
        if (selectedDoc == null && initialDocumentId != null && initialDocumentId > 0L) {
            selectedDoc = allDocs.firstOrNull { it.id == initialDocumentId }
        }
    }

    LaunchedEffect(selectedDoc?.id) {
        rendererHelper?.close()
        rendererHelper = null
        pages = emptyList()
        selectedIds = emptySet()
        val doc = selectedDoc ?: return@LaunchedEffect
        val helper = PdfRendererHelper(File(doc.localPath), bitmapCache)
        val res = helper.open()
        if (res is PdfRendererHelper.OpenResult.Success) {
            rendererHelper = helper
            pages = (0 until res.pageCount).map { idx ->
                OrganizerPageSpec(id = "pg_${idx}_${UUID.randomUUID().toString().take(6)}", sourcePageIndex = idx)
            }
        } else {
            helper.close()
            snackbarHostState.showSnackbar("Cannot organize encrypted or unreadable PDF.")
        }
    }

    DisposableEffect(Unit) {
        onDispose { rendererHelper?.close() }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        if (selectedIds.isNotEmpty()) "${selectedIds.size} selected" else "Page Organizer"
                    )
                },
                actions = {
                    if (selectedDoc != null && pages.isNotEmpty()) {
                        Button(
                            onClick = { showSaveDialog = true },
                            enabled = activeJob == null,
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (selectedDoc != null && pages.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(
                            onClick = {
                                val target = selectedIds.firstOrNull() ?: return@IconButton
                                val idx = pages.indexOfFirst { it.id == target }
                                if (idx > 0) {
                                    val m = pages.toMutableList()
                                    val moved = m.removeAt(idx)
                                    m.add(idx - 1, moved)
                                    pages = m
                                }
                            },
                            enabled = selectedIds.size == 1
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Move left")
                        }
                        IconButton(
                            onClick = {
                                val target = selectedIds.firstOrNull() ?: return@IconButton
                                val idx = pages.indexOfFirst { it.id == target }
                                if (idx in 0 until pages.lastIndex) {
                                    val m = pages.toMutableList()
                                    val moved = m.removeAt(idx)
                                    m.add(idx + 1, moved)
                                    pages = m
                                }
                            },
                            enabled = selectedIds.size == 1
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Move right")
                        }
                        IconButton(
                            onClick = {
                                pages = pages.map { p ->
                                    if (p.id in selectedIds || selectedIds.isEmpty()) p.copy(rotationDeltaDeg = (p.rotationDeltaDeg - 90) % 360) else p
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = "Rotate left")
                        }
                        IconButton(
                            onClick = {
                                pages = pages.map { p ->
                                    if (p.id in selectedIds || selectedIds.isEmpty()) p.copy(rotationDeltaDeg = (p.rotationDeltaDeg + 90) % 360) else p
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate right")
                        }
                        IconButton(
                            onClick = {
                                val target = pages.indexOfFirst { it.id in selectedIds }.takeIf { it >= 0 } ?: pages.lastIndex
                                val m = pages.toMutableList()
                                val orig = m[target]
                                m.add(target + 1, orig.copy(id = "dup_${UUID.randomUUID().toString().take(6)}"))
                                pages = m
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate")
                        }
                        IconButton(
                            onClick = {
                                val insertAt = (pages.indexOfFirst { it.id in selectedIds }.takeIf { it >= 0 } ?: pages.lastIndex) + 1
                                val m = pages.toMutableList()
                                m.add(insertAt, OrganizerPageSpec(id = "blank_${UUID.randomUUID().toString().take(6)}", sourcePageIndex = -1))
                                pages = m
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Insert blank page")
                        }
                        IconButton(onClick = { showCropDialog = true }) {
                            Icon(Icons.Rounded.Crop, contentDescription = "Crop margins")
                        }
                        IconButton(
                            onClick = {
                                val doc = selectedDoc ?: return@IconButton
                                val chosen = pages.filter { it.id in selectedIds && it.sourcePageIndex >= 0 }
                                if (chosen.isEmpty()) return@IconButton
                                activeJob = scope.launch {
                                    progress = 0.2f
                                    val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                    val outFile = File(docsDir, "extracted_${UUID.randomUUID().toString().take(8)}.pdf")
                                    PdfOrganizerEngine.extractPages(
                                        sourceFile = File(doc.localPath),
                                        zeroBasedIndices = chosen.map { it.sourcePageIndex },
                                        outputFile = outFile
                                    ).onSuccess { f ->
                                        val name = "${doc.displayName.removeSuffix(".pdf")}_extracted.pdf"
                                        documentRepository.registerExistingPdfFile(f, name)
                                            .onSuccess { newDoc ->
                                                activeJob = null
                                                onSavedOpenReader(newDoc.id)
                                            }
                                    }.onFailure { err ->
                                        activeJob = null
                                        snackbarHostState.showSnackbar(err.message ?: "Extract failed.")
                                    }
                                }
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = "Extract selected")
                        }
                        IconButton(
                            onClick = {
                                if (selectedIds.isEmpty()) return@IconButton
                                val remaining = pages.filterNot { it.id in selectedIds }
                                if (remaining.isEmpty()) {
                                    scope.launch { snackbarHostState.showSnackbar("Document must keep at least 1 page.") }
                                } else {
                                    pages = remaining
                                    selectedIds = emptySet()
                                }
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                SelectedDocumentCard(
                    document = selectedDoc,
                    onPickClick = { showDocPicker = true }
                )
            }

            if (activeJob != null) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    ToolProgressCard("Applying page changes…", progress) {
                        activeJob?.cancel()
                        activeJob = null
                    }
                }
            }

            val helper = rendererHelper
            if (helper != null) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(pages, key = { _, p -> p.id }) { idx, spec ->
                        val isSelected = spec.id in selectedIds
                        val bmp by produceState<Bitmap?>(null, spec.sourcePageIndex, helper.revision) {
                            value = if (spec.sourcePageIndex >= 0) {
                                helper.renderPage(spec.sourcePageIndex, 240, isThumbnail = true)
                            } else null
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            color = if (spec.sourcePageIndex < 0) Color.White else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedIds = if (isSelected) selectedIds - spec.id else selectedIds + spec.id
                                }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.72f)
                                        .background(if (spec.sourcePageIndex < 0) Color.White else MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val ready = bmp
                                    if (ready != null && !ready.isRecycled) {
                                        Image(
                                            bitmap = ready.asImageBitmap(),
                                            contentDescription = "Page ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer { rotationZ = spec.rotationDeltaDeg.toFloat() }
                                        )
                                    } else if (spec.sourcePageIndex < 0) {
                                        Text("Blank", color = Color.Gray, style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${idx + 1}" + if (spec.cropMarginPercent > 0f) " (Crop)" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDocPicker) {
        LibraryDocumentPickerDialog(
            documents = allDocs,
            onSelect = { doc ->
                selectedDoc = doc
                showDocPicker = false
            },
            onDismiss = { showDocPicker = false }
        )
    }

    if (showCropDialog) {
        var cropPercent by remember { mutableFloatStateOf(0.05f) }
        AlertDialog(
            onDismissRequest = { showCropDialog = false },
            title = { Text("Crop Page Margins") },
            text = {
                Column {
                    Text(
                        text = "Trim ${(cropPercent * 100).toInt()}% from each edge of ${if (selectedIds.isEmpty()) "all pages" else "${selectedIds.size} selected page(s)"}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(value = cropPercent, onValueChange = { cropPercent = it }, valueRange = 0f..0.20f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    pages = pages.map { p ->
                        if (selectedIds.isEmpty() || p.id in selectedIds) p.copy(cropMarginPercent = cropPercent) else p
                    }
                    showCropDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showCropDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSaveDialog) {
        val doc = selectedDoc
        var outputName by remember(doc?.id) {
            mutableStateOf("${doc?.displayName?.removeSuffix(".pdf") ?: "Document"}_organized")
        }
        var saveAsNew by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Organized PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = saveAsNew, onClick = { saveAsNew = true }, label = { Text("Save copy") })
                        FilterChip(selected = !saveAsNew, onClick = { saveAsNew = false }, label = { Text("Overwrite") })
                    }
                    if (saveAsNew) {
                        OutlinedTextField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            singleLine = true,
                            label = { Text("File name") },
                            suffix = { Text(".pdf") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showSaveDialog = false
                    val src = doc ?: return@Button
                    activeJob = scope.launch {
                        progress = 0f
                        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                        val outFile = if (saveAsNew) {
                            File(docsDir, "org_${UUID.randomUUID().toString().take(8)}.pdf")
                        } else {
                            File(src.localPath)
                        }
                        PdfOrganizerEngine.applyChanges(
                            sourceFile = File(src.localPath),
                            pageSpecs = pages,
                            outputFile = outFile,
                            onProgress = { progress = it }
                        ).onSuccess { file ->
                            if (saveAsNew) {
                                documentRepository.registerExistingPdfFile(file, FileFormatters.ensurePdfExtension(outputName))
                                    .onSuccess { newDoc ->
                                        activeJob = null
                                        onSavedOpenReader(newDoc.id)
                                    }
                            } else {
                                bitmapCache.evictDocument(file.absolutePath)
                                activeJob = null
                                onSavedOpenReader(src.id)
                            }
                        }.onFailure { err ->
                            activeJob = null
                            snackbarHostState.showSnackbar(err.message ?: "Failed to save organized PDF.")
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") } }
        )
    }
}
