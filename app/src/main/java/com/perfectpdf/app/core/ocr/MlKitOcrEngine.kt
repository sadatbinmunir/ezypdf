package com.perfectpdf.app.core.ocr

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrTextBox(
    val text: String,
    val leftNorm: Float,
    val topNorm: Float,
    val widthNorm: Float,
    val heightNorm: Float
)

data class OcrPageResult(
    val pageIndex: Int,
    val fullText: String,
    val boxes: List<OcrTextBox>
)

/**
 * 100% offline on-device OCR powered by bundled com.google.mlkit:text-recognition:16.0.1.
 */
object MlKitOcrEngine {

    suspend fun recognizePdfPages(
        pdfFile: File,
        pageIndices: List<Int>,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<List<OcrPageResult>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!pdfFile.exists()) error("PDF file not found.")
            if (pageIndices.isEmpty()) error("No pages selected for OCR.")

            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val results = mutableListOf<OcrPageResult>()
            try {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val validPages = pageIndices.filter { it in 0 until renderer.pageCount }
                        validPages.forEachIndexed { idx, pageIdx ->
                            coroutineContext.ensureActive()
                            val bitmap = renderer.openPage(pageIdx).use { page ->
                                val targetW = 1440
                                val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                                val targetH = (targetW * ratio).toInt().coerceIn(300, 2800)
                                Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also { bmp ->
                                    bmp.eraseColor(Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                }
                            }
                            try {
                                val visionText = awaitRecognize(recognizer, InputImage.fromBitmap(bitmap, 0))
                                val boxes = extractLineBoxes(visionText, bitmap.width, bitmap.height)
                                results.add(
                                    OcrPageResult(
                                        pageIndex = pageIdx,
                                        fullText = visionText.text.trim(),
                                        boxes = boxes
                                    )
                                )
                            } finally {
                                bitmap.recycle()
                            }
                            onProgress(idx + 1, validPages.size)
                        }
                    }
                }
            } finally {
                recognizer.close()
            }
            results
        }
    }

    private suspend fun awaitRecognize(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage
    ): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { error ->
                if (cont.isActive) cont.resumeWithException(error)
            }
    }

    private fun extractLineBoxes(result: Text, width: Int, height: Int): List<OcrTextBox> {
        val safeW = width.coerceAtLeast(1).toFloat()
        val safeH = height.coerceAtLeast(1).toFloat()
        return buildList {
            for (block in result.textBlocks) {
                for (line in block.lines) {
                    val rect: Rect = line.boundingBox ?: continue
                    val lineText = line.text.trim()
                    if (lineText.isEmpty()) continue
                    add(
                        OcrTextBox(
                            text = lineText,
                            leftNorm = (rect.left / safeW).coerceIn(0f, 1f),
                            topNorm = (rect.top / safeH).coerceIn(0f, 1f),
                            widthNorm = (rect.width() / safeW).coerceIn(0.01f, 1f),
                            heightNorm = (rect.height() / safeH).coerceIn(0.008f, 1f)
                        )
                    )
                }
            }
        }
    }
}
