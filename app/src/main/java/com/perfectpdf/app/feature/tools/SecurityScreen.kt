package com.perfectpdf.app.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.pdf.PdfSecurityEngine
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityScreen(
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

    var openPassword by remember { mutableStateOf("") }
    var ownerPassword by remember { mutableStateOf("") }
    var unlockPassword by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }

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
                title = { Text("PDF Security (AES-256)") }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0; selectedDoc = null }, text = { Text("Lock PDF") })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1; selectedDoc = null }, text = { Text("Unlock PDF") })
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
                        value = openPassword,
                        onValueChange = { openPassword = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("Open password (user)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ownerPassword,
                        onValueChange = { ownerPassword = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("Owner password (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Encrypts strictly on-device with AES-256. Keep your password safe — it cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val doc = selectedDoc ?: return@Button
                            scope.launch {
                                isBusy = true
                                val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                val outFile = File(docsDir, "enc_${UUID.randomUUID().toString().take(8)}.pdf")
                                PdfSecurityEngine.encryptAes256(
                                    sourceFile = File(doc.localPath),
                                    outputFile = outFile,
                                    userPassword = openPassword,
                                    ownerPassword = ownerPassword
                                ).onSuccess { f ->
                                    documentRepository.registerExistingPdfFile(f, "${doc.displayName.removeSuffix(".pdf")}_locked.pdf")
                                        .onSuccess {
                                            isBusy = false
                                            openPassword = ""
                                            ownerPassword = ""
                                            snackbarHostState.showSnackbar("AES-256 locked PDF saved to Library")
                                        }
                                }.onFailure { err ->
                                    isBusy = false
                                    snackbarHostState.showSnackbar(err.message ?: "Encryption failed.")
                                }
                            }
                        },
                        enabled = selectedDoc != null && (openPassword.isNotEmpty() || ownerPassword.isNotEmpty()) && !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Encrypt PDF (AES-256)")
                    }
                } else {
                    OutlinedTextField(
                        value = unlockPassword,
                        onValueChange = { unlockPassword = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("Enter PDF password") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val doc = selectedDoc ?: return@Button
                            scope.launch {
                                isBusy = true
                                val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
                                val outFile = File(docsDir, "dec_${UUID.randomUUID().toString().take(8)}.pdf")
                                PdfSecurityEngine.unlockPdf(
                                    sourceFile = File(doc.localPath),
                                    outputFile = outFile,
                                    password = unlockPassword
                                ).onSuccess { f ->
                                    documentRepository.registerExistingPdfFile(f, "${doc.displayName.removeSuffix(".pdf")}_unlocked.pdf")
                                        .onSuccess { newDoc ->
                                            isBusy = false
                                            unlockPassword = ""
                                            onOpenReader(newDoc.id)
                                        }
                                }.onFailure { err ->
                                    isBusy = false
                                    snackbarHostState.showSnackbar(err.message ?: "Incorrect password.")
                                }
                            }
                        },
                        enabled = selectedDoc != null && unlockPassword.isNotEmpty() && !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock PDF")
                    }
                }
            }
        }
    }

    if (showPicker) {
        val candidates = if (activeTab == 0) allDocs.filterNot { it.isEncrypted } else allDocs.filter { it.isEncrypted }
        LibraryDocumentPickerDialog(
            documents = candidates,
            title = if (activeTab == 0) "Select PDF to lock" else "Select locked PDF",
            onSelect = { doc ->
                selectedDoc = doc
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}
