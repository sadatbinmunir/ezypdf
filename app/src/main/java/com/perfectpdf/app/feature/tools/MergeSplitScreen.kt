package com.perfectpdf.app.feature.tools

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.common.PageRangeParser
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.monetization.AdManager
import com.perfectpdf.app.core.monetization.AdTriggerAction
import com.perfectpdf.app.core.pdf.PdfMergeSplitEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergeSplitScreen(
    startOnSplit: Boolean,
    documentRepository: DocumentRepository,
    adManager: AdManager,
    onOpenReader: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val allDocs by documentRepository.observeAllDocuments().collectAsState(initial = emptyList())

    var activeTab by remember { mutableIntStateOf(if (startOnSplit) 1 else 0) }
    var mergeList by remember { mutableStateOf<List<DocumentEntity>>(emptyList()) }
    var mergeOutputName by remember { mutableStateOf("Merged_${System.currentTimeMillis() / 1000}") }
    var showMergePicker by remember { mutableStateOf(false) }

    var splitDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var showSplitPicker by remember { mutableStateOf(false) }
    var splitByRange by remember { mutableStateOf(true) }
    var rangeInput by remember { mutableStateOf("1-2") }
    var chunkInput by remember { mutableStateOf("2") }

    var activeJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }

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
                title = { Text("Merge & Split") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Merge") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Split") })
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeJob != null) {
                    ToolProgressCard(
                        label = if (activeTab == 0) "Merging PDFs…" else "Splitting PDF…",
                        progress = progress
                    ) {
                        activeJob?.cancel()
                        activeJob = null
                    }
                }

                if (activeTab == 0) {
                    OutlinedTextField(
                        value = mergeOutputName,
                        onValueChange = { mergeOutputName = it },
                        singleLine = true,
                        label = { Text("Merged file name") },
                        suffix = { Text(".pdf") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(onClick = { showMergePicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add PDF to merge (${mergeList.size})")
                    }

                    mergeList.forEachIndexed { idx, doc ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(doc.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val m = mergeList.toMutableList()
                                            val item = m.removeAt(idx)
                                            m.add(idx - 1, item)
                                            mergeList = m
                                        }
                                    },
                                    enabled = idx > 0
                                ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up") }
                                IconButton(
                                    onClick = {
                                        if (idx < mergeList.lastIndex) {
                                            val m = mergeList.toMutableList()
                                            val item = m.removeAt(idx)
                                            m.add(idx + 1, item)
                                            mergeList = m
                                        }
                                    },
                                    enabled = idx < mergeList.lastIndex
                                ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down") }
                                IconButton(onClick = { mergeList = mergeList.filterIndexed { i, _ -> i != idx } }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            activeJob = scope.launch {
                                progress = 0f
                                val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                val outFile = File(docsDir, "merge_${UUID.randomUUID().toString().take(8)}.pdf")
                                PdfMergeSplitEngine.mergePdfs(
                                    sourceFiles = mergeList.map { File(it.localPath) },
                                    outputFile = outFile,
                                    onProgress = { progress = it }
                                ).onSuccess { file ->
                                    documentRepository.registerExistingPdfFile(file, FileFormatters.ensurePdfExtension(mergeOutputName))
                                        .onSuccess { newDoc ->
                                            activeJob = null
                                            adManager.maybeShowInterstitial(AdTriggerAction.MERGE_EXPORT)
                                            onOpenReader(newDoc.id)
                                        }
                                }.onFailure { err ->
                                    activeJob = null
                                    snackbarHostState.showSnackbar(err.message ?: "Merge failed.")
                                }
                            }
                        },
                        enabled = mergeList.size >= 2 && mergeOutputName.isNotBlank() && activeJob == null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Merge PDFs")
                    }
                } else {
                    SelectedDocumentCard(document = splitDoc, onPickClick = { showSplitPicker = true })

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = splitByRange, onClick = { splitByRange = true }, label = { Text("Custom ranges") })
                        FilterChip(selected = !splitByRange, onClick = { splitByRange = false }, label = { Text("Every N pages") })
                    }

                    if (splitByRange) {
                        OutlinedTextField(
                            value = rangeInput,
                            onValueChange = { rangeInput = it },
                            singleLine = true,
                            label = { Text("Page ranges (e.g. 1-3, 5, 8-12)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = chunkInput,
                            onValueChange = { chunkInput = it.filter { ch -> ch.isDigit() } },
                            singleLine = true,
                            label = { Text("Pages per split file") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = {
                            val doc = splitDoc ?: return@Button
                            val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                            val base = doc.displayName.removeSuffix(".pdf").removeSuffix(".PDF")

                            if (splitByRange) {
                                when (val parsed = PageRangeParser.parse(rangeInput, doc.pageCount.coerceAtLeast(1))) {
                                    is PageRangeParser.ParseResult.Error -> {
                                        scope.launch { snackbarHostState.showSnackbar(parsed.message) }
                                    }
                                    is PageRangeParser.ParseResult.Success -> {
                                        activeJob = scope.launch {
                                            progress = 0f
                                            val outFile = File(docsDir, "split_${UUID.randomUUID().toString().take(8)}.pdf")
                                            PdfMergeSplitEngine.splitByRanges(
                                                sourceFile = File(doc.localPath),
                                                zeroBasedPages = parsed.zeroBasedIndices,
                                                outputFile = outFile,
                                                onProgress = { progress = it }
                                            ).onSuccess { f ->
                                                documentRepository.registerExistingPdfFile(f, "${base}_split.pdf")
                                                    .onSuccess { newDoc ->
                                                        activeJob = null
                                                        adManager.maybeShowInterstitial(AdTriggerAction.SPLIT_EXPORT)
                                                        onOpenReader(newDoc.id)
                                                    }
                                            }.onFailure { err ->
                                                activeJob = null
                                                snackbarHostState.showSnackbar(err.message ?: "Split failed.")
                                            }
                                        }
                                    }
                                }
                            } else {
                                val chunk = chunkInput.toIntOrNull() ?: 0
                                if (chunk <= 0) {
                                    scope.launch { snackbarHostState.showSnackbar("Enter a valid chunk size (1+).") }
                                    return@Button
                                }
                                activeJob = scope.launch {
                                    progress = 0f
                                    PdfMergeSplitEngine.splitEveryN(
                                        sourceFile = File(doc.localPath),
                                        chunkSize = chunk,
                                        outputDir = docsDir,
                                        baseName = "${base}_${UUID.randomUUID().toString().take(4)}",
                                        onProgress = { progress = it }
                                    ).onSuccess { files ->
                                        files.forEachIndexed { idx, file ->
                                            documentRepository.registerExistingPdfFile(file, "${base}_part${idx + 1}.pdf")
                                        }
                                        activeJob = null
                                        adManager.maybeShowInterstitial(AdTriggerAction.SPLIT_EXPORT)
                                        snackbarHostState.showSnackbar("Created ${files.size} split PDF(s) in your library")
                                    }.onFailure { err ->
                                        activeJob = null
                                        snackbarHostState.showSnackbar(err.message ?: "Split failed.")
                                    }
                                }
                            }
                        },
                        enabled = splitDoc != null && activeJob == null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Split PDF")
                    }
                }
            }
        }
    }

    if (showMergePicker) {
        LibraryDocumentPickerDialog(
            documents = allDocs.filterNot { it.isEncrypted },
            title = "Add PDF to merge",
            onSelect = { doc ->
                mergeList = mergeList + doc
                showMergePicker = false
            },
            onDismiss = { showMergePicker = false }
        )
    }
    if (showSplitPicker) {
        LibraryDocumentPickerDialog(
            documents = allDocs.filterNot { it.isEncrypted },
            title = "Select PDF to split",
            onSelect = { doc ->
                splitDoc = doc
                showSplitPicker = false
            },
            onDismiss = { showSplitPicker = false }
        )
    }
}
