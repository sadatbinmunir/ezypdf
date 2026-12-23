package com.perfectpdf.app.feature.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.ocr.MlKitOcrEngine
import com.perfectpdf.app.core.ocr.OcrPageResult
import com.perfectpdf.app.core.ocr.SearchablePdfBuilder
import com.perfectpdf.app.core.pdf.PdfConverterEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrScreen(
    documentRepository: DocumentRepository,
    onOpenReader: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val allDocs by documentRepository.observeAllDocuments().collectAsState(initial = emptyList())

    var selectedDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var fullDocument by remember { mutableStateOf(true) }
    var singlePageInput by remember { mutableStateOf("1") }

    var activeJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("Running offline OCR…") }
    var ocrResults by remember { mutableStateOf<List<OcrPageResult>>(emptyList()) }

    val combinedText = remember(ocrResults) {
        ocrResults.joinToString("\n\n") { res ->
            "--- Page ${res.pageIndex + 1} ---\n${res.fullText}"
        }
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
                title = { Text("Offline OCR & Searchable PDF") }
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

            Text(
                "Powered by bundled on-device ML Kit Text Recognition. Zero internet connection required. Extracted text is indexed automatically for global Library Search.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = fullDocument, onClick = { fullDocument = true }, label = { Text("All pages") })
                FilterChip(selected = !fullDocument, onClick = { fullDocument = false }, label = { Text("Single page") })
            }

            if (!fullDocument) {
                OutlinedTextField(
                    value = singlePageInput,
                    onValueChange = { singlePageInput = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    label = { Text("Page number (1–${selectedDoc?.pageCount ?: 1})") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (activeJob != null) {
                ToolProgressCard(progressLabel, progress) {
                    activeJob?.cancel()
                    activeJob = null
                }
            }

            Button(
                onClick = {
                    val doc = selectedDoc ?: return@Button
                    val total = doc.pageCount.coerceAtLeast(1)
                    val pages = if (fullDocument) {
                        (0 until total).toList()
                    } else {
                        val p = (singlePageInput.toIntOrNull() ?: 1).coerceIn(1, total)
                        listOf(p - 1)
                    }
                    ocrResults = emptyList()
                    activeJob = scope.launch {
                        progress = 0f
                        progressLabel = "Running offline OCR…"
                        MlKitOcrEngine.recognizePdfPages(
                            pdfFile = File(doc.localPath),
                            pageIndices = pages,
                            onProgress = { done, count ->
                                progress = done.toFloat() / count.coerceAtLeast(1).toFloat()
                                progressLabel = "Scanning page $done of $count…"
                            }
                        ).onSuccess { results ->
                            ocrResults = results
                            // Index immediately in Room FTS4 so Library Search finds scanned docs!
                            documentRepository.saveOcrIndex(
                                documentId = doc.id,
                                pages = results.map { it.pageIndex to it.fullText }
                            )
                            activeJob = null
                            snackbarHostState.showSnackbar("OCR complete & indexed for Library Search")
                        }.onFailure { err ->
                            activeJob = null
                            snackbarHostState.showSnackbar(err.message ?: "OCR failed.")
                        }
                    }
                },
                enabled = selectedDoc != null && activeJob == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Rounded.TextSnippet, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Run Offline OCR")
            }

            if (ocrResults.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Scanned ${ocrResults.size} page(s) • Indexed in offline search",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }

                Button(
                    onClick = {
                        val doc = selectedDoc ?: return@Button
                        activeJob = scope.launch {
                            progress = 0f
                            progressLabel = "Embedding invisible text layer…"
                            val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                            val outFile = File(docsDir, "ocr_${UUID.randomUUID().toString().take(8)}.pdf")
                            SearchablePdfBuilder.embedTextLayer(
                                sourceFile = File(doc.localPath),
                                ocrResults = ocrResults,
                                outputFile = outFile,
                                onProgress = { progress = it }
                            ).onSuccess { f ->
                                val name = "${doc.displayName.removeSuffix(".pdf")}_searchable.pdf"
                                documentRepository.registerExistingPdfFile(f, name)
                                    .onSuccess { newDoc ->
                                        documentRepository.saveOcrIndex(
                                            newDoc.id,
                                            ocrResults.map { it.pageIndex to it.fullText }
                                        )
                                        activeJob = null
                                        onOpenReader(newDoc.id)
                                    }
                            }.onFailure { err ->
                                activeJob = null
                                snackbarHostState.showSnackbar(err.message ?: "Failed to build searchable PDF.")
                            }
                        }
                    },
                    enabled = activeJob == null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Make Searchable PDF")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("OCR Text", combinedText))
                            scope.launch { snackbarHostState.showSnackbar("Copied extracted text") }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    OutlinedButton(
                        onClick = {
                            val doc = selectedDoc ?: return@OutlinedButton
                            scope.launch {
                                val fileName = "${FileFormatters.sanitizeFileName(doc.displayName.removeSuffix(".pdf"))}_ocr.txt"
                                PdfConverterEngine.saveTextExport(context, combinedText, fileName)
                                    .onSuccess { snackbarHostState.showSnackbar("Saved $fileName") }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export .txt")
                    }
                }

                OutlinedTextField(
                    value = combinedText.take(5000),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Recognized text") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
            }
        }
    }

    if (showPicker) {
        LibraryDocumentPickerDialog(
            documents = allDocs.filterNot { it.isEncrypted },
            onSelect = { doc ->
                selectedDoc = doc
                ocrResults = emptyList()
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}
