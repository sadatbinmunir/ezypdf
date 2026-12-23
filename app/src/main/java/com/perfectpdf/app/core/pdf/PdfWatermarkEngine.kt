package com.perfectpdf.app.core.pdf

import android.graphics.BitmapFactory
import com.tom_roush.harmony.awt.AWTColor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

enum class PageNumberPosition(val label: String) {
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right")
}

enum class PageNumberFormat(val label: String) {
    PAGE_X_OF_Y("Page X of Y"),
    X_SLASH_Y("X / Y"),
    X_ONLY("X")
}

object PdfWatermarkEngine {

    val PRESET_STAMPS = listOf("APPROVED", "DRAFT", "CONFIDENTIAL", "PAID", "COPY")

    suspend fun applyTextWatermark(
        sourceFile: File,
        outputFile: File,
        text: String,
        opacity: Float,
        angleDegrees: Float,
        tiled: Boolean,
        colorArgb: Long,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            if (text.isBlank()) error("Watermark text cannot be empty.")
            outputFile.parentFile?.mkdirs()

            val safeText = text.replace(Regex("""[^\x20-\x7E]"""), " ")
            val font = PDType1Font.HELVETICA_BOLD
            val fontSize = if (tiled) 26f else 54f
            val color = toAwtColor(colorArgb)

            PDDocument.load(sourceFile).use { doc ->
                val count = doc.numberOfPages.coerceAtLeast(1)
                for (i in 0 until doc.numberOfPages) {
                    coroutineContext.ensureActive()
                    val page = doc.getPage(i)
                    val box = page.cropBox ?: page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                        stream.saveGraphicsState()
                        stream.setGraphicsStateParameters(PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 0.9f)
                        })
                        stream.setNonStrokingColor(color)
                        val textW = font.getStringWidth(safeText) / 1000f * fontSize
                        val rad = Math.toRadians(angleDegrees.toDouble())

                        if (tiled) {
                            var y = 60f
                            while (y < box.height + 40f) {
                                var x = 40f
                                while (x < box.width + 40f) {
                                    stream.beginText()
                                    stream.setFont(font, fontSize)
                                    val m = Matrix.getRotateInstance(rad, x, y)
                                    stream.setTextMatrix(m)
                                    stream.showText(safeText)
                                    stream.endText()
                                    x += maxOf(textW + 90f, 180f)
                                }
                                y += 160f
                            }
                        } else {
                            val cx = box.width / 2f
                            val cy = box.height / 2f
                            stream.beginText()
                            stream.setFont(font, fontSize)
                            val m = Matrix.getRotateInstance(rad, cx, cy)
                            m.translate(-textW / 2f, -fontSize / 3f)
                            stream.setTextMatrix(m)
                            stream.showText(safeText)
                            stream.endText()
                        }
                        stream.restoreGraphicsState()
                    }
                    onProgress((i + 1).toFloat() / count.toFloat())
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun applyImageWatermark(
        sourceFile: File,
        outputFile: File,
        imageFile: File,
        opacity: Float,
        scaleFraction: Float = 0.45f
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists() || !imageFile.exists()) error("Source PDF or watermark image missing.")
            outputFile.parentFile?.mkdirs()

            val bmp = BitmapFactory.decodeFile(imageFile.absolutePath) ?: error("Invalid image file.")
            try {
                PDDocument.load(sourceFile).use { doc ->
                    val pdImage = LosslessFactory.createFromImage(doc, bmp)
                    val ratio = bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
                    for (i in 0 until doc.numberOfPages) {
                        coroutineContext.ensureActive()
                        val page = doc.getPage(i)
                        val box = page.cropBox ?: page.mediaBox
                        val drawW = box.width * scaleFraction.coerceIn(0.15f, 0.85f)
                        val drawH = drawW * ratio
                        val x = (box.width - drawW) / 2f
                        val y = (box.height - drawH) / 2f
                        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                            stream.saveGraphicsState()
                            stream.setGraphicsStateParameters(PDExtendedGraphicsState().apply {
                                nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 0.9f)
                            })
                            stream.drawImage(pdImage, x, y, drawW, drawH)
                            stream.restoreGraphicsState()
                        }
                    }
                    doc.save(outputFile)
                }
            } finally {
                bmp.recycle()
            }
            outputFile
        }
    }

    suspend fun applyStamp(
        sourceFile: File,
        outputFile: File,
        stampText: String,
        colorArgb: Long,
        targetPageIndices: List<Int>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            if (stampText.isBlank()) error("Stamp text cannot be empty.")
            outputFile.parentFile?.mkdirs()

            val safeText = stampText.uppercase().replace(Regex("""[^\x20-\x7E]"""), " ")
            val font = PDType1Font.HELVETICA_BOLD
            val fontSize = 22f
            val color = toAwtColor(colorArgb)

            PDDocument.load(sourceFile).use { doc ->
                val indices = if (targetPageIndices.isEmpty()) (0 until doc.numberOfPages).toList() else targetPageIndices
                indices.forEach { pageIdx ->
                    coroutineContext.ensureActive()
                    if (pageIdx !in 0 until doc.numberOfPages) return@forEach
                    val page = doc.getPage(pageIdx)
                    val box = page.cropBox ?: page.mediaBox
                    val textW = font.getStringWidth(safeText) / 1000f * fontSize
                    val padX = 16f
                    val padY = 10f
                    val rectW = textW + padX * 2f
                    val rectH = fontSize + padY * 2f
                    val rectX = box.width - rectW - 36f
                    val rectY = box.height - rectH - 36f

                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                        stream.saveGraphicsState()
                        stream.setGraphicsStateParameters(PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = 0.85f
                            strokingAlphaConstant = 0.85f
                        })
                        stream.setStrokingColor(color)
                        stream.setLineWidth(3f)
                        stream.addRect(rectX, rectY, rectW, rectH)
                        stream.stroke()

                        stream.setNonStrokingColor(color)
                        stream.beginText()
                        stream.setFont(font, fontSize)
                        stream.newLineAtOffset(rectX + padX, rectY + padY + 3f)
                        stream.showText(safeText)
                        stream.endText()
                        stream.restoreGraphicsState()
                    }
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    suspend fun applyPageNumbers(
        sourceFile: File,
        outputFile: File,
        position: PageNumberPosition,
        format: PageNumberFormat,
        startPageOneBased: Int = 1
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            outputFile.parentFile?.mkdirs()

            val font = PDType1Font.HELVETICA
            val fontSize = 10f
            PDDocument.load(sourceFile).use { doc ->
                val total = doc.numberOfPages
                val startIdx = (startPageOneBased - 1).coerceIn(0, (total - 1).coerceAtLeast(0))
                val numberedTotal = total - startIdx

                for (i in startIdx until total) {
                    coroutineContext.ensureActive()
                    val displayNum = (i - startIdx) + 1
                    val label = when (format) {
                        PageNumberFormat.PAGE_X_OF_Y -> "Page $displayNum of $numberedTotal"
                        PageNumberFormat.X_SLASH_Y -> "$displayNum / $numberedTotal"
                        PageNumberFormat.X_ONLY -> "$displayNum"
                    }
                    val page = doc.getPage(i)
                    val box = page.cropBox ?: page.mediaBox
                    val textW = font.getStringWidth(label) / 1000f * fontSize
                    val margin = 28f
                    val x = when (position) {
                        PageNumberPosition.BOTTOM_LEFT -> margin
                        PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.TOP_CENTER -> (box.width - textW) / 2f
                        PageNumberPosition.BOTTOM_RIGHT, PageNumberPosition.TOP_RIGHT -> box.width - textW - margin
                    }
                    val y = when (position) {
                        PageNumberPosition.TOP_CENTER, PageNumberPosition.TOP_RIGHT -> box.height - margin
                        else -> margin - 4f
                    }
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                        stream.setNonStrokingColor(AWTColor(80, 86, 96))
                        stream.beginText()
                        stream.setFont(font, fontSize)
                        stream.newLineAtOffset(x, y)
                        stream.showText(label)
                        stream.endText()
                    }
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    private fun toAwtColor(argb: Long): AWTColor {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return AWTColor(r, g, b)
    }
}
