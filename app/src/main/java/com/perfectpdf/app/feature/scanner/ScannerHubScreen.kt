package com.perfectpdf.app.feature.scanner

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.perfectpdf.app.core.scanner.ScanImageProcessor
import com.perfectpdf.app.core.scanner.ScanMode
import com.perfectpdf.app.core.scanner.ScannerSessionHolder
import kotlinx.coroutines.launch

/**
 * Scanner mode hub that prefers ML Kit Document Scanner (SCANNER_MODE_FULL) and gracefully
 * falls back to the offline CameraX 4-point perspective crop scanner whenever GMS is unavailable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerHubScreen(
    sessionHolder: ScannerSessionHolder,
    onOpenCameraXFallback: (ScanMode) -> Unit,
    onOpenReviewStudio: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var isPreparing by remember { mutableStateOf(false) }
    var pendingMode by remember { mutableStateOf(ScanMode.DOCUMENT) }

    val mlKitLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pageUris = scanResult?.pages?.mapNotNull { it.imageUri }.orEmpty()
            if (pageUris.isNotEmpty()) {
                scope.launch {
                    isPreparing = true
                    val staged = pageUris.mapNotNull { uri ->
                        ScanImageProcessor.copyUriToStaging(context, uri, sessionHolder.stagingDir)
                    }
                    sessionHolder.setMode(pendingMode)
                    if (pendingMode == ScanMode.BOOK_SPLIT) {
                        val splitAll = staged.flatMap { page ->
                            ScanImageProcessor.splitBookSpread(page, sessionHolder.stagingDir)
                        }
                        sessionHolder.replacePages(splitAll)
                    } else {
                        sessionHolder.replacePages(staged)
                    }
                    isPreparing = false
                    if (staged.isNotEmpty()) onOpenReviewStudio()
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isPreparing = true
                val staged = uris.mapNotNull { uri ->
                    ScanImageProcessor.copyUriToStaging(context, uri, sessionHolder.stagingDir)
                }
                sessionHolder.setMode(ScanMode.DOCUMENT)
                sessionHolder.replacePages(staged)
                isPreparing = false
                if (staged.isNotEmpty()) onOpenReviewStudio()
            }
        }
    }

    fun launchSmartScanner(mode: ScanMode) {
        pendingMode = mode
        sessionHolder.setMode(mode)
        if (activity == null) {
            onOpenCameraXFallback(mode)
            return
        }
        val pageLimit = if (mode == ScanMode.ID_CARD) 2 else 30
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(pageLimit)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()

        runCatching {
            GmsDocumentScanning.getClient(options)
                .getStartScanIntent(activity)
                .addOnSuccessListener { intentSender ->
                    mlKitLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                }
                .addOnFailureListener {
                    // Gracefully fall back to offline CameraX + 4-corner perspective crop
                    onOpenCameraXFallback(mode)
                }
        }.onFailure {
            onOpenCameraXFallback(mode)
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
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Scan & Convert") }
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
            if (isPreparing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Text(
                text = "Choose a scan mode — 100% on-device, zero watermarks.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            ScannerModeCard(
                icon = Icons.Rounded.DocumentScanner,
                title = "Document Scan",
                subtitle = "Auto edge detection, perspective fix, shadow cleanup & batch capture.",
                onClick = { launchSmartScanner(ScanMode.DOCUMENT) }
            )

            ScannerModeCard(
                icon = Icons.Rounded.Badge,
                title = "ID Card Mode",
                subtitle = "Capture front & back and auto-compose cleanly onto one centered A4 PDF page.",
                onClick = { launchSmartScanner(ScanMode.ID_CARD) }
            )

            ScannerModeCard(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                title = "Book Spread Split",
                subtitle = "Capture an open 2-page spread and split it cleanly into 2 sequential pages.",
                onClick = { launchSmartScanner(ScanMode.BOOK_SPLIT) }
            )

            ScannerModeCard(
                icon = Icons.Rounded.CameraAlt,
                title = "Offline Camera (Manual 4-Point Crop)",
                subtitle = "Direct CameraX capture with draggable corner perspective adjustment — no Play Services needed.",
                onClick = {
                    sessionHolder.setMode(ScanMode.DOCUMENT)
                    onOpenCameraXFallback(ScanMode.DOCUMENT)
                }
            )

            ScannerModeCard(
                icon = Icons.Rounded.PhotoLibrary,
                title = "Images to PDF",
                subtitle = "Select JPG/PNG photos, reorder, apply document filters, pick A4/Letter/Fit & margins.",
                onClick = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
        }
    }
}

@Composable
private fun ScannerModeCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
