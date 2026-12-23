package com.perfectpdf.app.core.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

data class ScanPageItem(
    val id: String = UUID.randomUUID().toString(),
    val imagePath: String,
    val filter: ScanFilterMode = ScanFilterMode.ORIGINAL,
    val brightness: Float = 0f, // -100..100
    val contrast: Float = 1.0f, // 0.5..2.0
    val rotationDegrees: Int = 0
)

/**
 * On-device image enhancement, 4-point perspective warp, Book Spread split, ID Card A4 compositor,
 * and watermark-free PDF exporter.
 */
object ScanImageProcessor {

    suspend fun copyUriToStaging(context: Context, uri: Uri, stagingDir: File): ScanPageItem? =
        withContext(Dispatchers.IO) {
            stagingDir.mkdirs()
            val target = File(stagingDir, "page_${UUID.randomUUID().toString().take(8)}.jpg")
            runCatching {
                val bmp = decodeBoundedBitmap(context, uri, maxDimension = 2048) ?: return@runCatching null
                try {
                    FileOutputStream(target).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    ScanPageItem(imagePath = target.absolutePath)
                } finally {
                    bmp.recycle()
                }
            }.getOrNull()
        }

    suspend fun warpPerspective(
        sourceFile: File,
        tl: NormalizedPoint,
        tr: NormalizedPoint,
        br: NormalizedPoint,
        bl: NormalizedPoint,
        stagingDir: File
    ): File? = withContext(Dispatchers.IO) {
        stagingDir.mkdirs()
        runCatching {
            val src = decodeBoundedFile(sourceFile, maxDimension = 2048) ?: return@runCatching null
            try {
                val w = src.width.toFloat()
                val h = src.height.toFloat()
                val (outW, outH) = ScanGeometry.quadOutputSize(tl, tr, br, bl, src.width, src.height)

                val srcPts = floatArrayOf(
                    tl.x * w, tl.y * h,
                    tr.x * w, tr.y * h,
                    br.x * w, br.y * h,
                    bl.x * w, bl.y * h
                )
                val dstPts = floatArrayOf(
                    0f, 0f,
                    outW.toFloat(), 0f,
                    outW.toFloat(), outH.toFloat(),
                    0f, outH.toFloat()
                )

                val matrix = Matrix()
                matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)

                val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(outBmp)
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(src, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))

                    val outFile = File(stagingDir, "crop_${UUID.randomUUID().toString().take(8)}.jpg")
                    FileOutputStream(outFile).use { out ->
                        outBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    outFile
                } finally {
                    outBmp.recycle()
                }
            } finally {
                src.recycle()
            }
        }.getOrNull()
    }

    suspend fun splitBookSpread(
        page: ScanPageItem,
        stagingDir: File
    ): List<ScanPageItem> = withContext(Dispatchers.IO) {
        stagingDir.mkdirs()
        val src = renderEnhancedBitmap(page, maxDimension = 2200) ?: return@withContext listOf(page)
        try {
            val (leftRect, rightRect) = ScanGeometry.bookSpreadSplitRects(src.width, src.height)
            val leftBmp = Bitmap.createBitmap(src, leftRect.left, leftRect.top, leftRect.width, leftRect.height)
            val rightBmp = Bitmap.createBitmap(src, rightRect.left, rightRect.top, rightRect.width, rightRect.height)
            val leftFile = File(stagingDir, "splitL_${UUID.randomUUID().toString().take(8)}.jpg")
            val rightFile = File(stagingDir, "splitR_${UUID.randomUUID().toString().take(8)}.jpg")
            try {
                FileOutputStream(leftFile).use { leftBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                FileOutputStream(rightFile).use { rightBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                listOf(
                    ScanPageItem(imagePath = leftFile.absolutePath),
                    ScanPageItem(imagePath = rightFile.absolutePath)
                )
            } finally {
                leftBmp.recycle()
                rightBmp.recycle()
            }
        } finally {
            src.recycle()
        }
    }

    suspend fun renderEnhancedBitmap(
        item: ScanPageItem,
        maxDimension: Int = 1400
    ): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(item.imagePath)
        if (!file.exists()) return@withContext null
        val decoded = decodeBoundedFile(file, maxDimension) ?: return@withContext null

        val rotated = if (item.rotationDegrees % 360 != 0) {
            val matrix = Matrix().apply { postRotate(item.rotationDegrees.toFloat()) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        if (item.filter == ScanFilterMode.ORIGINAL && item.brightness == 0f && item.contrast == 1f) {
            return@withContext rotated
        }

        val filtered = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(filtered)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(buildColorMatrix(item.filter, item.brightness, item.contrast))
            }
            canvas.drawBitmap(rotated, 0f, 0f, paint)
            if (item.filter == ScanFilterMode.BLACK_AND_WHITE) {
                applyAdaptiveThreshold(filtered)
            }
        } finally {
            rotated.recycle()
        }
        filtered
    }

    suspend fun exportToPdf(
        pages: List<ScanPageItem>,
        outputFile: File,
        pageSize: ExportPageSize,
        margin: ExportMargin,
        idCardMode: Boolean,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (pages.isEmpty()) error("No scanned pages to export.")
            outputFile.parentFile?.mkdirs()

            val pdf = PdfDocument()
            try {
                if (idCardMode && pages.size >= 2) {
                    onProgress(0.25f)
                    val front = renderEnhancedBitmap(pages[0], maxDimension = 1800)
                        ?: error("Could not load front side image.")
                    val back = renderEnhancedBitmap(pages[1], maxDimension = 1800)
                        ?: run {
                            front.recycle()
                            error("Could not load back side image.")
                        }
                    try {
                        val (frontRect, backRect) = ScanGeometry.idCardA4Layout(
                            front.width, front.height, back.width, back.height
                        )
                        val info = PdfDocument.PageInfo.Builder(
                            ExportPageSize.A4.widthPt, ExportPageSize.A4.heightPt, 1
                        ).create()
                        val page = pdf.startPage(info)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                        canvas.drawBitmap(
                            front, null,
                            RectF(frontRect.left, frontRect.top, frontRect.left + frontRect.width, frontRect.top + frontRect.height),
                            paint
                        )
                        canvas.drawBitmap(
                            back, null,
                            RectF(backRect.left, backRect.top, backRect.left + backRect.width, backRect.top + backRect.height),
                            paint
                        )
                        pdf.finishPage(page)
                        onProgress(0.9f)
                    } finally {
                        front.recycle()
                        back.recycle()
                    }
                } else {
                    pages.forEachIndexed { idx, item ->
                        coroutineContext.ensureActive()
                        val bmp = renderEnhancedBitmap(item, maxDimension = 1800) ?: return@forEachIndexed
                        try {
                            val layout = ScanGeometry.computePageLayout(bmp.width, bmp.height, pageSize, margin)
                            val info = PdfDocument.PageInfo.Builder(
                                layout.pageWidthPt, layout.pageHeightPt, idx + 1
                            ).create()
                            val pdfPage = pdf.startPage(info)
                            val canvas = pdfPage.canvas
                            canvas.drawColor(Color.WHITE)
                            val r = layout.imageRect
                            canvas.drawBitmap(
                                bmp, null,
                                RectF(r.left, r.top, r.left + r.width, r.top + r.height),
                                Paint(Paint.FILTER_BITMAP_FLAG)
                            )
                            pdf.finishPage(pdfPage)
                        } finally {
                            bmp.recycle()
                        }
                        onProgress((idx + 1).toFloat() / pages.size.toFloat())
                    }
                }

                FileOutputStream(outputFile).use { out ->
                    pdf.writeTo(out)
                }
            } finally {
                pdf.close()
            }
            outputFile
        }
    }

    private fun buildColorMatrix(filter: ScanFilterMode, brightness: Float, contrast: Float): ColorMatrix {
        val result = ColorMatrix()
        when (filter) {
            ScanFilterMode.ORIGINAL -> Unit
            ScanFilterMode.GRAYSCALE, ScanFilterMode.BLACK_AND_WHITE -> {
                result.setSaturation(0f)
            }
            ScanFilterMode.MAGIC_COLOR -> {
                result.setSaturation(1.18f)
                val magicContrast = 1.24f
                val magicTranslate = 18f
                result.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            magicContrast, 0f, 0f, 0f, magicTranslate,
                            0f, magicContrast, 0f, 0f, magicTranslate,
                            0f, 0f, magicContrast, 0f, magicTranslate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }

        val c = contrast.coerceIn(0.5f, 2.0f)
        val t = (-(c - 1f) * 128f) + brightness.coerceIn(-100f, 100f)
        if (c != 1f || brightness != 0f) {
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        return result
    }

    /**
     * Crisp B&W document binarization using fast luminance mean thresholding.
     */
    private fun applyAdaptiveThreshold(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var lumSum = 0L
        for (p in pixels) {
            lumSum += (p shr 16) and 0xFF
        }
        val mean = (lumSum / pixels.size.coerceAtLeast(1)).toInt()
        val threshold = (mean - 14).coerceIn(90, 200)

        for (i in pixels.indices) {
            val lum = (pixels[i] shr 16) and 0xFF
            pixels[i] = if (lum >= threshold) Color.WHITE else Color.rgb(20, 20, 22)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun decodeBoundedFile(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDimension) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun decodeBoundedBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDimension) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }
}
