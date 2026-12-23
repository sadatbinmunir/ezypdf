package com.perfectpdf.app.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import com.perfectpdf.app.core.data.datastore.CompressionLevel
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

data class CompressionPresetSpec(
    val level: CompressionLevel,
    val label: String,
    val description: String,
    val targetDpiLabel: String,
    val maxImageDimensionPx: Int,
    val jpegQuality: Float
)

data class CompressionResult(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val reencodedImageCount: Int
) {
    val savedPercent: Int
        get() = CompressionPresets.calculateSavedPercent(originalBytes, compressedBytes)
}

object CompressionPresets {
    fun specFor(level: CompressionLevel): CompressionPresetSpec = when (level) {
        CompressionLevel.LOW -> CompressionPresetSpec(
            level = CompressionLevel.LOW,
            label = "Low (High Quality)",
            description = "Best visual sharpness with light size reduction.",
            targetDpiLabel = "~180 DPI",
            maxImageDimensionPx = 1800,
            jpegQuality = 0.85f
        )
        CompressionLevel.MEDIUM -> CompressionPresetSpec(
            level = CompressionLevel.MEDIUM,
            label = "Medium (Balanced)",
            description = "Recommended balance of clarity and file size.",
            targetDpiLabel = "~130 DPI",
            maxImageDimensionPx = 1280,
            jpegQuality = 0.65f
        )
        CompressionLevel.HIGH -> CompressionPresetSpec(
            level = CompressionLevel.HIGH,
            label = "High (Maximum Shrink)",
            description = "Smallest PDF size for quick sharing or email.",
            targetDpiLabel = "~96 DPI",
            maxImageDimensionPx = 900,
            jpegQuality = 0.45f
        )
    }

    fun calculateSavedPercent(originalBytes: Long, compressedBytes: Long): Int {
        if (originalBytes <= 0L) return 0
        val diff = originalBytes - compressedBytes
        return ((diff.toDouble() / originalBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 99)
    }
}

/**
 * Multi-tier PDF compression via embedded image re-encoding and clean object serialization.
 */
object PdfCompressionEngine {

    suspend fun compress(
        sourceFile: File,
        outputFile: File,
        level: CompressionLevel,
        onProgress: (Float) -> Unit = {}
    ): Result<CompressionResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            outputFile.parentFile?.mkdirs()

            val originalSize = sourceFile.length()
            val spec = CompressionPresets.specFor(level)
            var reencodedCount = 0

            PDDocument.load(sourceFile).use { doc ->
                // Strip heavy metadata blobs safely
                runCatching { doc.documentCatalog.metadata = null }

                val totalPages = doc.numberOfPages.coerceAtLeast(1)
                for (i in 0 until doc.numberOfPages) {
                    coroutineContext.ensureActive()
                    val page = doc.getPage(i)
                    val resources: PDResources = page.resources ?: continue
                    val names = resources.xObjectNames?.toList().orEmpty()
                    for (name: COSName in names) {
                        coroutineContext.ensureActive()
                        if (!resources.isImageXObject(name)) continue
                        val pdImage = runCatching { resources.getXObject(name) as? PDImageXObject }.getOrNull() ?: continue
                        val replaced = reencodeImage(doc, pdImage, spec)
                        if (replaced != null) {
                            resources.put(name, replaced)
                            reencodedCount++
                        }
                    }
                    onProgress((i + 1).toFloat() / totalPages.toFloat())
                }
                doc.save(outputFile)
            }

            // Never return a larger file if source was already ultra-compressed text-only
            if (outputFile.length() >= originalSize && sourceFile.absolutePath != outputFile.absolutePath) {
                sourceFile.copyTo(outputFile, overwrite = true)
            }

            CompressionResult(
                outputFile = outputFile,
                originalBytes = originalSize,
                compressedBytes = outputFile.length(),
                reencodedImageCount = reencodedCount
            )
        }
    }

    private fun reencodeImage(
        doc: PDDocument,
        source: PDImageXObject,
        spec: CompressionPresetSpec
    ): PDImageXObject? {
        // Skip tiny icons/masks and images with soft masks so transparency isn't broken
        if (source.width < 120 || source.height < 120) return null
        if (source.softMask != null) return null

        val rawBmp = runCatching { source.image }.getOrNull() ?: return null
        val maxSide = maxOf(rawBmp.width, rawBmp.height)
        val scaled = if (maxSide > spec.maxImageDimensionPx) {
            val scale = spec.maxImageDimensionPx.toFloat() / maxSide.toFloat()
            val w = (rawBmp.width * scale).roundToInt().coerceAtLeast(1)
            val h = (rawBmp.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBmp, w, h, true).also {
                if (it !== rawBmp) rawBmp.recycle()
            }
        } else {
            rawBmp
        }

        // Convert to opaque RGB bitmap to eliminate alpha bloat during JPEG compression
        val jpegQualityInt = (spec.jpegQuality * 100f).roundToInt().coerceIn(25, 95)
        return try {
            val rgbBmp = if (scaled.hasAlpha()) {
                val copy = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.RGB_565)
                val canvas = android.graphics.Canvas(copy)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(scaled, 0f, 0f, null)
                copy
            } else {
                scaled
            }
            try {
                val stream = ByteArrayOutputStream()
                rgbBmp.compress(Bitmap.CompressFormat.JPEG, jpegQualityInt, stream)
                JPEGFactory.createFromByteArray(doc, stream.toByteArray())
            } finally {
                if (rgbBmp !== scaled) rgbBmp.recycle()
            }
        } catch (_: Exception) {
            null
        } finally {
            scaled.recycle()
        }
    }
}
