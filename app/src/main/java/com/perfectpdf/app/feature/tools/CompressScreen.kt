package com.perfectpdf.app.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.data.datastore.CompressionLevel
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.monetization.AdManager
import com.perfectpdf.app.core.monetization.AdTriggerAction
import com.perfectpdf.app.core.pdf.CompressionPresets
import com.perfectpdf.app.core.pdf.CompressionResult
import com.perfectpdf.app.core.pdf.PdfCompressionEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressScreen(
    defaultLevel: CompressionLevel,
    documentRepository: DocumentRepository,
    adManager: AdManager,
    onOpenReader: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val allDocs by documentRepository.observeAllDocuments().collectAsState(initial = emptyList())

    var selectedDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(defaultLevel) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var lastResult by remember { mutableStateOf<Pair<CompressionResult, Long>?>(null) }

    LaunchedEffect(defaultLevel) {
        if (lastResult == null) level = defaultLevel
    }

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
                title = { Text("Compress PDF") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SelectedDocumentCard(document = selectedDoc, onPickClick = { showPicker = true })

            Text("Compression Tier", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            CompressionLevel.entries.forEach { tier ->
                val spec = CompressionPresets.specFor(tier)
                val selected = level == tier
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { level = tier }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = { level = tier })
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${spec.label} • ${spec.targetDpiLabel}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                spec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (activeJob != null) {
                ToolProgressCard("Compressing embedded images…", progress) {
                    activeJob?.cancel()
                    activeJob = null
                }
            }

            Button(
                onClick = {
                    val doc = selectedDoc ?: return@Button
                    lastResult = null
                    activeJob = scope.launch {
                        progress = 0f
                        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                        val outFile = File(docsDir, "cmp_${UUID.randomUUID().toString().take(8)}.pdf")
                        PdfCompressionEngine.compress(
                            sourceFile = File(doc.localPath),
                            outputFile = outFile,
                            level = level,
                            onProgress = { progress = it }
                        ).onSuccess { res ->
                            val outName = "${doc.displayName.removeSuffix(".pdf")}_compressed.pdf"
                            documentRepository.registerExistingPdfFile(res.outputFile, outName)
                                .onSuccess { newDoc ->
                                    activeJob = null
                                    lastResult = res to newDoc.id
                                    adManager.maybeShowInterstitial(AdTriggerAction.COMPRESS_EXPORT)
                                }
                        }.onFailure { err ->
                            activeJob = null
                            snackbarHostState.showSnackbar(err.message ?: "Compression failed.")
                        }
                    }
                },
                enabled = selectedDoc != null && activeJob == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Compress, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Compress PDF")
            }

            lastResult?.let { (res, docId) ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Text("Saved ${res.savedPercent}%", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "${FileFormatters.formatFileSize(res.originalBytes)} → ${FileFormatters.formatFileSize(res.compressedBytes)} (${res.reencodedImageCount} images optimized)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = { onOpenReader(docId) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Open Compressed PDF")
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        LibraryDocumentPickerDialog(
            documents = allDocs.filterNot { it.isEncrypted },
            onSelect = { doc ->
                selectedDoc = doc
                lastResult = null
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}
