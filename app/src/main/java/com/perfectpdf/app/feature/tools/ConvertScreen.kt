package com.perfectpdf.app.feature.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.common.PageRangeParser
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.monetization.AdManager
import com.perfectpdf.app.core.monetization.AdTriggerAction
import com.perfectpdf.app.core.pdf.ImageExportFormat
import com.perfectpdf.app.core.pdf.PdfConverterEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConvertScreen(
    documentRepository: DocumentRepository,
    adManager: AdManager,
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

    var imgFormat by remember { mutableStateOf(ImageExportFormat.JPEG) }
    var allPages by remember { mutableStateOf(true) }
    var rangeInput by remember { mutableStateOf("1") }

    var asMarkdown by remember { mutableStateOf(false) }
    var extractedText by remember { mutableStateOf("") }

    var textTitle by remember { mutableStateOf("Document") }
    var textInput by remember { mutableStateOf("# Heading\n\nType or paste plain text or Markdown here.\n\n- Offline conversion\n- Zero watermarks") }

    var activeJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }

    val textFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                textInput = content
            }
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
                title = { Text("Convert Hub") }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("PDF → Img") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("PDF → TXT") })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("TXT → PDF") })
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeJob != null) {
                    ToolProgressCard("Converting…", progress) {
                        activeJob?.cancel()
                        activeJob = null
                    }
                }

                when (activeTab) {
                    0 -> {
                        SelectedDocumentCard(document = selectedDoc, onPickClick = { showPicker = true })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ImageExportFormat.entries.forEach { fmt ->
                                FilterChip(selected = imgFormat == fmt, onClick = { imgFormat = fmt }, label = { Text(fmt.label) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = allPages, onClick = { allPages = true }, label = { Text("All pages") })
                            FilterChip(selected = !allPages, onClick = { allPages = false }, label = { Text("Page range") })
                        }
                        if (!allPages) {
                            OutlinedTextField(
                                value = rangeInput,
                                onValueChange = { rangeInput = it },
                                singleLine = true,
                                label = { Text("Pages (e.g. 1-3, 5)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Button(
                            onClick = {
                                val doc = selectedDoc ?: return@Button
                                val total = doc.pageCount.coerceAtLeast(1)
                                val indices = if (allPages) {
                                    (0 until total).toList()
                                } else {
                                    when (val p = PageRangeParser.parse(rangeInput, total)) {
                                        is PageRangeParser.ParseResult.Error -> {
                                            scope.launch { snackbarHostState.showSnackbar(p.message) }
                                            return@Button
                                        }
                                        is PageRangeParser.ParseResult.Success -> p.zeroBasedIndices
                                    }
                                }
                                activeJob = scope.launch {
                                    progress = 0f
                                    val base = FileFormatters.sanitizeFileName(doc.displayName.removeSuffix(".pdf"), "Page")
                                    PdfConverterEngine.pdfToImages(
                                        context = context,
                                        sourceFile = File(doc.localPath),
                                        pageIndices = indices,
                                        format = imgFormat,
                                        baseName = base,
                                        onProgress = { progress = it }
                                    ).onSuccess { count ->
                                        activeJob = null
                                        adManager.maybeShowInterstitial(AdTriggerAction.CONVERT_EXPORT)
                                        snackbarHostState.showSnackbar("Saved $count ${imgFormat.label} image(s) to Pictures/EZYpdfeasypdf")
                                    }.onFailure { err ->
                                        activeJob = null
                                        snackbarHostState.showSnackbar(err.message ?: "Image export failed.")
                                    }
                                }
                            },
                            enabled = selectedDoc != null && activeJob == null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Export Images") }
                    }

                    1 -> {
                        SelectedDocumentCard(document = selectedDoc, onPickClick = { showPicker = true })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !asMarkdown, onClick = { asMarkdown = false }, label = { Text("Plain Text (.txt)") })
                            FilterChip(selected = asMarkdown, onClick = { asMarkdown = true }, label = { Text("Markdown (.md)") })
                        }
                        Button(
                            onClick = {
                                val doc = selectedDoc ?: return@Button
                                activeJob = scope.launch {
                                    progress = 0.4f
                                    PdfConverterEngine.pdfToText(File(doc.localPath), asMarkdown)
                                        .onSuccess { text ->
                                            extractedText = text
                                            val ext = if (asMarkdown) "md" else "txt"
                                            val fileName = "${FileFormatters.sanitizeFileName(doc.displayName.removeSuffix(".pdf"))}.$ext"
                                            PdfConverterEngine.saveTextExport(context, text, fileName)
                                            activeJob = null
                                            adManager.maybeShowInterstitial(AdTriggerAction.CONVERT_EXPORT)
                                            snackbarHostState.showSnackbar("Extracted & saved $fileName")
                                        }
                                        .onFailure { err ->
                                            activeJob = null
                                            snackbarHostState.showSnackbar(err.message ?: "Extraction failed.")
                                        }
                                }
                            },
                            enabled = selectedDoc != null && activeJob == null,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Extract Text") }

                        if (extractedText.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Extracted PDF Text", extractedText))
                                    scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Extracted Text")
                            }
                            OutlinedTextField(
                                value = extractedText.take(4000),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Preview") },
                                modifier = Modifier.fillMaxWidth().height(220.dp)
                            )
                        }
                    }

                    else -> {
                        OutlinedTextField(
                            value = textTitle,
                            onValueChange = { textTitle = it },
                            singleLine = true,
                            label = { Text("Output PDF name") },
                            suffix = { Text(".pdf") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { textFilePicker.launch(arrayOf("text/plain", "text/markdown", "text/*")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Load .txt or .md file")
                        }
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            label = { Text("Text or Markdown content") },
                            modifier = Modifier.fillMaxWidth().height(260.dp)
                        )
                        Button(
                            onClick = {
                                activeJob = scope.launch {
                                    progress = 0f
                                    val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                    val outFile = File(docsDir, "txt_${UUID.randomUUID().toString().take(8)}.pdf")
                                    PdfConverterEngine.textToPdf(textInput, outFile, onProgress = { progress = it })
                                        .onSuccess { f ->
                                            documentRepository.registerExistingPdfFile(f, FileFormatters.ensurePdfExtension(textTitle))
                                                .onSuccess { doc ->
                                                    activeJob = null
                                                    adManager.maybeShowInterstitial(AdTriggerAction.CONVERT_EXPORT)
                                                    onOpenReader(doc.id)
                                                }
                                        }
                                        .onFailure { err ->
                                            activeJob = null
                                            snackbarHostState.showSnackbar(err.message ?: "PDF creation failed.")
                                        }
                                }
                            },
                            enabled = textInput.isNotBlank() && textTitle.isNotBlank() && activeJob == null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Create PDF")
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
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}
