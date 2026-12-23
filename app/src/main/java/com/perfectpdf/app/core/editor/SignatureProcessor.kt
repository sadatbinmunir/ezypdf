package com.perfectpdf.app.core.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class SavedSignatureResult(
    val filePath: String,
    val aspectRatio: Float
)

/**
 * Generates crisp transparent PNG signatures from drawn paths, typed script text,
 * or scanned white-paper signature photos (with automatic white-background removal).
 */
object SignatureProcessor {

    private fun signaturesDir(context: Context): File =
        File(context.filesDir, "signatures").apply { mkdirs() }

    /**
     * Pure pixel luminance threshold helper (unit-testable):
     * Pixels lighter than [whiteThreshold] become transparent; darker ink pixels keep crisp opacity.
     */
    fun computeInkAlpha(r: Int, g: Int, b: Int, whiteThreshold: Int = 205): Int {
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        return when {
            luminance >= whiteThreshold -> 0
            luminance <= 120 -> 255
            else -> ((whiteThreshold - luminance) * 255 / (whiteThreshold - 120)).coerceIn(0, 255)
        }
    }

    suspend fun saveDrawnSignature(
        context: Context,
        strokes: List<List<PointNorm>>,
        colorArgb: Int,
        strokeWidthPx: Float
    ): SavedSignatureResult? = withContext(Dispatchers.IO) {
        if (strokes.isEmpty() || strokes.all { it.size < 2 }) return@withContext null
        val w = 900
        val h = 360
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.TRANSPARENT)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorArgb
                style = Paint.Style.STROKE
                strokeWidth = strokeWidthPx.coerceIn(4f, 22f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            strokes.forEach { pts ->
                if (pts.size < 2) return@forEach
                val path = Path().apply {
                    moveTo(pts.first().x * w, pts.first().y * h)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val cur = pts[i]
                        val midX = ((prev.x + cur.x) / 2f) * w
                        val midY = ((prev.y + cur.y) / 2f) * h
                        quadTo(prev.x * w, prev.y * h, midX, midY)
                    }
                    lineTo(pts.last().x * w, pts.last().y * h)
                }
                canvas.drawPath(path, paint)
            }
            writeTrimmedPng(bitmap, signaturesDir(context))
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun saveTypedSignature(
        context: Context,
        text: String,
        styleIndex: Int,
        colorArgb: Int
    ): SavedSignatureResult? = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext null

        val typeface = when (styleIndex % 4) {
            0 -> Typeface.create("cursive", Typeface.ITALIC)
            1 -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            2 -> Typeface.create("cursive", Typeface.NORMAL)
            else -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = 132f
            this.typeface = typeface
        }
        val textW = paint.measureText(clean).toInt().coerceAtLeast(180)
        val fm = paint.fontMetrics
        val textH = (fm.descent - fm.ascent).toInt().coerceAtLeast(120)
        val pad = 36
        val bmp = Bitmap.createBitmap(textW + pad * 2, textH + pad * 2, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.TRANSPARENT)
            canvas.drawText(clean, pad.toFloat(), pad - fm.ascent, paint)
            writeTrimmedPng(bmp, signaturesDir(context))
        } finally {
            bmp.recycle()
        }
    }

    suspend fun saveScannedSignature(
        context: Context,
        imageUri: Uri
    ): SavedSignatureResult? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(imageUri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return@withContext null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 1200) sample *= 2
        val raw = context.contentResolver.openInputStream(imageUri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        } ?: return@withContext null

        val out = Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888)
        try {
            val pixels = IntArray(raw.width * raw.height)
            raw.getPixels(pixels, 0, raw.width, 0, 0, raw.width, raw.height)
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = Color.red(p)
                val g = Color.green(p)
                val b = Color.blue(p)
                val alpha = computeInkAlpha(r, g, b)
                pixels[i] = if (alpha == 0) {
                    Color.TRANSPARENT
                } else {
                    // Darken ink slightly so signature pops crisply on PDFs
                    Color.argb(alpha, (r * 0.65f).toInt(), (g * 0.65f).toInt(), (b * 0.65f).toInt())
                }
            }
            out.setPixels(pixels, 0, raw.width, 0, 0, raw.width, raw.height)
            writeTrimmedPng(out, signaturesDir(context))
        } finally {
            raw.recycle()
            out.recycle()
        }
    }

    private fun writeTrimmedPng(source: Bitmap, dir: File): SavedSignatureResult {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = 0
        var maxY = 0
        var foundInk = false
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                if (Color.alpha(pixels[rowOffset + x]) > 20) {
                    foundInk = true
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val finalBmp = if (foundInk && maxX > minX && maxY > minY) {
            val pad = 12
            val left = (minX - pad).coerceAtLeast(0)
            val top = (minY - pad).coerceAtLeast(0)
            val right = (maxX + pad).coerceAtMost(w - 1)
            val bottom = (maxY + pad).coerceAtMost(h - 1)
            Bitmap.createBitmap(source, left, top, right - left + 1, bottom - top + 1)
        } else {
            source
        }

        val file = File(dir, "sig_${UUID.randomUUID().toString().take(8)}.png")
        try {
            FileOutputStream(file).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val ratio = (finalBmp.width.toFloat() / finalBmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.8f, 6f)
            return SavedSignatureResult(file.absolutePath, ratio)
        } finally {
            if (finalBmp !== source) finalBmp.recycle()
        }
    }
}
