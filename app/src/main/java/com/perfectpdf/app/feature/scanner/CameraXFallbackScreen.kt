package com.perfectpdf.app.feature.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.perfectpdf.app.core.scanner.NormalizedPoint
import com.perfectpdf.app.core.scanner.ScanImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.hypot

/**
 * Offline CameraX fallback scanner with manual draggable 4-corner perspective crop.
 * Used automatically whenever ML Kit Document Scanner is unavailable or unsupported.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraXFallbackScreen(
    stagingDir: File,
    captureHint: String,
    onImageCropped: (File) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var capturedFile by remember { mutableStateOf<File?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.72f),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = if (capturedFile != null) "Adjust 4 corners" else captureHint,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                !hasPermission -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Camera permission needed", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Allow camera access to scan documents offline.",
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Grant Permission")
                        }
                    }
                }

                capturedFile != null -> {
                    val file = capturedFile!!
                    FourPointCropOverlay(
                        imageFile = file,
                        isProcessing = isProcessing,
                        onRetake = {
                            runCatching { file.delete() }
                            capturedFile = null
                        },
                        onConfirm = { tl, tr, br, bl ->
                            scope.launch {
                                isProcessing = true
                                val warped = ScanImageProcessor.warpPerspective(
                                    sourceFile = file,
                                    tl = tl, tr = tr, br = br, bl = bl,
                                    stagingDir = stagingDir
                                )
                                isProcessing = false
                                onImageCropped(warped ?: file)
                            }
                        }
                    )
                }

                else -> {
                    val previewView = remember { PreviewView(context) }

                    DisposableEffect(lifecycleOwner) {
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                        val executor = ContextCompat.getMainExecutor(context)
                        cameraProviderFuture.addListener({
                            runCatching {
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageCapture
                                )
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Unable to start camera."
                            }
                        }, executor)

                        onDispose {
                            runCatching {
                                cameraProviderFuture.get().unbindAll()
                            }
                        }
                    }

                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    errorMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .background(Color.Black.copy(alpha = 0.7f))
                                .padding(16.dp)
                        )
                    }

                    FloatingActionButton(
                        onClick = {
                            if (isProcessing) return@FloatingActionButton
                            isProcessing = true
                            stagingDir.mkdirs()
                            val outFile = File(stagingDir, "raw_${UUID.randomUUID().toString().take(8)}.jpg")
                            val options = ImageCapture.OutputFileOptions.Builder(outFile).build()
                            imageCapture.takePicture(
                                options,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        isProcessing = false
                                        capturedFile = outFile
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isProcessing = false
                                        errorMessage = exception.message ?: "Capture failed."
                                    }
                                }
                            )
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 32.dp)
                            .size(72.dp)
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Capture page", modifier = Modifier.size(30.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FourPointCropOverlay(
    imageFile: File,
    isProcessing: Boolean,
    onRetake: () -> Unit,
    onConfirm: (NormalizedPoint, NormalizedPoint, NormalizedPoint, NormalizedPoint) -> Unit
) {
    var previewBitmap by remember(imageFile.absolutePath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var activeCorner by remember { mutableIntStateOf(-1) }

    var tl by remember { mutableStateOf(NormalizedPoint(0.08f, 0.08f)) }
    var tr by remember { mutableStateOf(NormalizedPoint(0.92f, 0.08f)) }
    var br by remember { mutableStateOf(NormalizedPoint(0.92f, 0.92f)) }
    var bl by remember { mutableStateOf(NormalizedPoint(0.08f, 0.92f)) }

    LaunchedEffect(imageFile.absolutePath) {
        previewBitmap = withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeFile(imageFile.absolutePath, opts)
        }
    }

    val accent = MaterialTheme.colorScheme.primary

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { containerSize = it }
                .pointerInput(containerSize) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = containerSize.width.coerceAtLeast(1).toFloat()
                            val h = containerSize.height.coerceAtLeast(1).toFloat()
                            val corners = listOf(tl, tr, br, bl)
                            activeCorner = corners.indices.minByOrNull { idx ->
                                val c = corners[idx]
                                hypot(c.x * w - start.x, c.y * h - start.y)
                            } ?: -1
                        },
                        onDragEnd = { activeCorner = -1 },
                        onDragCancel = { activeCorner = -1 },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val w = containerSize.width.coerceAtLeast(1).toFloat()
                            val h = containerSize.height.coerceAtLeast(1).toFloat()
                            val dx = dragAmount.x / w
                            val dy = dragAmount.y / h
                            when (activeCorner) {
                                0 -> tl = NormalizedPoint(tl.x + dx, tl.y + dy).clamped()
                                1 -> tr = NormalizedPoint(tr.x + dx, tr.y + dy).clamped()
                                2 -> br = NormalizedPoint(br.x + dx, br.y + dy).clamped()
                                3 -> bl = NormalizedPoint(bl.x + dx, bl.y + dy).clamped()
                            }
                        }
                    )
                }
        ) {
            val bmp = previewBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Captured scan",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val p0 = Offset(tl.x * size.width, tl.y * size.height)
                val p1 = Offset(tr.x * size.width, tr.y * size.height)
                val p2 = Offset(br.x * size.width, br.y * size.height)
                val p3 = Offset(bl.x * size.width, bl.y * size.height)

                val path = Path().apply {
                    moveTo(p0.x, p0.y)
                    lineTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    lineTo(p3.x, p3.y)
                    close()
                }
                drawPath(path, color = accent.copy(alpha = 0.16f))
                drawPath(path, color = accent, style = Stroke(width = 5f))

                listOf(p0, p1, p2, p3).forEach { pt ->
                    drawCircle(color = Color.White, radius = 22f, center = pt)
                    drawCircle(color = accent, radius = 14f, center = pt)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.86f))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onRetake, enabled = !isProcessing) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Retake", color = Color.White)
            }
            Button(
                onClick = { onConfirm(tl, tr, br, bl) },
                enabled = !isProcessing
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Apply Crop")
                }
            }
        }
    }
}
