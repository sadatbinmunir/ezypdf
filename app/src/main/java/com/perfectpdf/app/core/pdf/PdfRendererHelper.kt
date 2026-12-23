package com.perfectpdf.app.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.perfectpdf.app.core.data.datastore.ReadingTintMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * Color filters for comfortable reading modes without re-rendering PDF bitmaps.
 */
object ReadingColorFilters {
    // Smart dark-mode inversion (soft charcoal background instead of harsh pure black)
    private val nightMatrix = ColorMatrix(
        floatArrayOf(
            -0.88f, 0f, 0f, 0f, 232f,
            0f, -0.88f, 0f, 0f, 232f,
            0f, 0f, -0.88f, 0f, 235f,
            0f, 0f, 0f, 1f, 0f
        )
    )

    // Warm eye-care sepia tint
    private val sepiaMatrix = ColorMatrix(
        floatArrayOf(
            0.96f, 0.04f, 0.02f, 0f, 0f,
            0.03f, 0.90f, 0.02f, 0f, 0f,
            0.01f, 0.02f, 0.74f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )

    fun colorFilterFor(mode: ReadingTintMode): ColorFilter? = when (mode) {
        ReadingTintMode.ORIGINAL -> null
        ReadingTintMode.NIGHT -> ColorFilter.colorMatrix(nightMatrix)
        ReadingTintMode.SEPIA -> ColorFilter.colorMatrix(sepiaMatrix)
    }
}

/**
 * Thread-safe wrapper over Android [PdfRenderer] paired with [PdfBitmapCache].
 * Supports opening, rendering pages/thumbnails off the main thread, and safe reload after edits.
 */
class PdfRendererHelper(
    private val file: File,
    private val cache: PdfBitmapCache
) : Closeable {

    private val mutex = Mutex()
    private var descriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    var pageCount: Int = 0
        private set

    var revision: Int = 0
        private set

    private var aspectRatios: FloatArray = FloatArray(0)

    sealed interface OpenResult {
        data class Success(val pageCount: Int) : OpenResult
        data object PasswordRequired : OpenResult
        data class Failure(val message: String) : OpenResult
    }

    suspend fun open(): OpenResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
            if (!file.exists()) {
                return@withContext OpenResult.Failure("File not found on device.")
            }
            try {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val pdfRenderer = PdfRenderer(pfd)
                descriptor = pfd
                renderer = pdfRenderer
                pageCount = pdfRenderer.pageCount
                aspectRatios = FloatArray(pageCount) { 1.414f }
                // Pre-sample first page ratio quickly
                if (pageCount > 0) {
                    pdfRenderer.openPage(0).use { p ->
                        val ratio = p.height.toFloat() / p.width.coerceAtLeast(1).toFloat()
                        if (ratio in 0.2f..5f) {
                            aspectRatios.fill(ratio)
                        }
                    }
                }
                OpenResult.Success(pageCount)
            } catch (_: SecurityException) {
                closeInternal()
                OpenResult.PasswordRequired
            } catch (e: Exception) {
                closeInternal()
                OpenResult.Failure(e.message ?: "Unable to open PDF.")
            }
        }
    }

    suspend fun reload(): OpenResult {
        revision += 1
        cache.evictDocument(file.absolutePath)
        return open()
    }

    fun getCachedAspectRatio(pageIndex: Int): Float {
        return aspectRatios.getOrNull(pageIndex) ?: 1.414f
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        isThumbnail: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        val safeWidth = targetWidthPx.coerceIn(160, if (isThumbnail) 360 else 2048)
        val key = PdfPageKey(
            documentPath = file.absolutePath,
            pageIndex = pageIndex,
            targetWidthPx = safeWidth,
            revision = revision
        )
        cache.get(key)?.let { return@withContext it }

        mutex.withLock {
            cache.get(key)?.let { return@withLock it }
            val r = renderer ?: return@withLock null
            if (pageIndex < 0 || pageIndex >= r.pageCount) return@withLock null

            runCatching {
                r.openPage(pageIndex).use { page ->
                    val ratio = (page.height.toFloat() / page.width.coerceAtLeast(1).toFloat())
                        .coerceIn(0.25f, 4.0f)
                    if (pageIndex in aspectRatios.indices) {
                        aspectRatios[pageIndex] = ratio
                    }
                    val targetHeight = (safeWidth * ratio).toInt().coerceIn(120, if (isThumbnail) 720 else 3200)
                    val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(
                        bitmap,
                        null,
                        null,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )
                    cache.put(key, bitmap)
                    bitmap
                }
            }.getOrNull()
        }
    }

    private fun closeInternal() {
        runCatching { renderer?.close() }
        runCatching { descriptor?.close() }
        renderer = null
        descriptor = null
        pageCount = 0
    }

    override fun close() {
        closeInternal()
    }
}
