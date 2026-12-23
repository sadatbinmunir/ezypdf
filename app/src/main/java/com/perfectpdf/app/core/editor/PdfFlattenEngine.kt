package com.perfectpdf.app.core.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.tom_roush.harmony.awt.AWTColor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix as PdfMatrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Permanently flattens all annotations, ink strokes, shapes, text boxes, whiteout patches,
 * images, and signatures into the PDF page content stream using PdfBox on Dispatchers.IO.
 */
object PdfFlattenEngine {

    suspend fun flattenAnnotations(
        pdfFile: File,
        annotations: List<PageAnnotation>,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!pdfFile.exists()) error("PDF file not found.")
            if (annotations.isEmpty()) return@runCatching

            val byPage = annotations.groupBy { it.pageIndex }
            val tempFile = File(pdfFile.parentFile, "${pdfFile.nameWithoutExtension}_flat_tmp.pdf")
            try {
                PDDocument.load(pdfFile).use { doc ->
                    val entries = byPage.entries.toList()
                    entries.forEachIndexed { idx, (pageIndex, pageAnnotations) ->
                        coroutineContext.ensureActive()
                        if (pageIndex !in 0 until doc.numberOfPages) return@forEachIndexed
                        val page = doc.getPage(pageIndex)
                        val box = page.cropBox ?: page.mediaBox
                        val pageW = box.width
                        val pageH = box.height

                        PDPageContentStream(
                            doc,
                            page,
                            PDPageContentStream.AppendMode.APPEND,
                            true,
                            true
                        ).use { stream ->
                            pageAnnotations.forEach { ann ->
                                drawAnnotation(doc, stream, ann, pageW, pageH)
                            }
                        }
                        onProgress((idx + 1).toFloat() / entries.size.coerceAtLeast(1).toFloat())
                    }
                    doc.save(tempFile)
                }
                tempFile.copyTo(pdfFile, overwrite = true)
            } finally {
                runCatching { tempFile.delete() }
            }
        }
    }

    private fun drawAnnotation(
        doc: PDDocument,
        stream: PDPageContentStream,
        ann: PageAnnotation,
        pageW: Float,
        pageH: Float
    ) {
        val p = ann.payload
        val strokeColor = toAwtColor(p.colorArgb)
        val strokeWidth = (p.strokeWidthNorm * pageW).coerceAtLeast(0.8f)

        stream.saveGraphicsState()
        try {
            if (p.alpha < 0.99f) {
                val gs = PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = p.alpha.coerceIn(0.05f, 1f)
                    strokingAlphaConstant = p.alpha.coerceIn(0.05f, 1f)
                }
                stream.setGraphicsStateParameters(gs)
            }

            when (ann.type) {
                AnnotationType.HIGHLIGHT -> {
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = 0.35f
                    }
                    stream.setGraphicsStateParameters(gs)
                    val r = PdfCoordMapper.toPdfRect(p.left, p.top, p.width, p.height, pageW, pageH)
                    stream.setNonStrokingColor(strokeColor)
                    stream.addRect(r[0], r[1], r[2], r[3])
                    stream.fill()
                }

                AnnotationType.UNDERLINE -> {
                    val x1 = PdfCoordMapper.toPdfX(p.left, pageW)
                    val x2 = PdfCoordMapper.toPdfX(p.left + p.width, pageW)
                    val y = PdfCoordMapper.toPdfY(p.top + p.height, pageH)
                    stream.setStrokingColor(strokeColor)
                    stream.setLineWidth(strokeWidth.coerceAtLeast(1.5f))
                    stream.moveTo(x1, y)
                    stream.lineTo(x2, y)
                    stream.stroke()
                }

                AnnotationType.STRIKEOUT -> {
                    val x1 = PdfCoordMapper.toPdfX(p.left, pageW)
                    val x2 = PdfCoordMapper.toPdfX(p.left + p.width, pageW)
                    val y = PdfCoordMapper.toPdfY(p.top + p.height / 2f, pageH)
                    stream.setStrokingColor(strokeColor)
                    stream.setLineWidth(strokeWidth.coerceAtLeast(1.5f))
                    stream.moveTo(x1, y)
                    stream.lineTo(x2, y)
                    stream.stroke()
                }

                AnnotationType.INK -> {
                    if (p.points.size >= 2) {
                        stream.setStrokingColor(strokeColor)
                        stream.setLineWidth(strokeWidth)
                        stream.setLineCapStyle(1) // Round cap
                        stream.setLineJoinStyle(1) // Round join
                        stream.moveTo(
                            PdfCoordMapper.toPdfX(p.points.first().x, pageW),
                            PdfCoordMapper.toPdfY(p.points.first().y, pageH)
                        )
                        for (i in 1 until p.points.size) {
                            stream.lineTo(
                                PdfCoordMapper.toPdfX(p.points[i].x, pageW),
                                PdfCoordMapper.toPdfY(p.points[i].y, pageH)
                            )
                        }
                        stream.stroke()
                    }
                }

                AnnotationType.SHAPE -> {
                    stream.setStrokingColor(strokeColor)
                    stream.setLineWidth(strokeWidth)
                    val r = PdfCoordMapper.toPdfRect(p.left, p.top, p.width, p.height, pageW, pageH)
                    when (p.shapeKind) {
                        ShapeKind.RECTANGLE -> {
                            stream.addRect(r[0], r[1], r[2], r[3])
                            stream.stroke()
                        }
                        ShapeKind.CIRCLE -> {
                            drawEllipse(stream, r[0], r[1], r[2], r[3])
                            stream.stroke()
                        }
                        ShapeKind.LINE -> {
                            val sx = PdfCoordMapper.toPdfX(p.left, pageW)
                            val sy = PdfCoordMapper.toPdfY(p.top, pageH)
                            val ex = PdfCoordMapper.toPdfX(p.left + p.width, pageW)
                            val ey = PdfCoordMapper.toPdfY(p.top + p.height, pageH)
                            stream.moveTo(sx, sy)
                            stream.lineTo(ex, ey)
                            stream.stroke()
                        }
                        ShapeKind.ARROW -> {
                            val sx = PdfCoordMapper.toPdfX(p.left, pageW)
                            val sy = PdfCoordMapper.toPdfY(p.top, pageH)
                            val ex = PdfCoordMapper.toPdfX(p.left + p.width, pageW)
                            val ey = PdfCoordMapper.toPdfY(p.top + p.height, pageH)
                            stream.moveTo(sx, sy)
                            stream.lineTo(ex, ey)
                            stream.stroke()
                            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                            val headLen = (strokeWidth * 4.5f).coerceIn(8f, 22f).toDouble()
                            val a1 = angle + Math.toRadians(150.0)
                            val a2 = angle - Math.toRadians(150.0)
                            stream.moveTo(ex, ey)
                            stream.lineTo((ex + headLen * cos(a1)).toFloat(), (ey + headLen * sin(a1)).toFloat())
                            stream.moveTo(ex, ey)
                            stream.lineTo((ex + headLen * cos(a2)).toFloat(), (ey + headLen * sin(a2)).toFloat())
                            stream.stroke()
                        }
                    }
                }

                AnnotationType.WHITEOUT -> {
                    val r = PdfCoordMapper.toPdfRect(p.left, p.top, p.width, p.height, pageW, pageH)
                    stream.setNonStrokingColor(toAwtColor(p.bgColorArgb))
                    stream.addRect(r[0], r[1], r[2], r[3])
                    stream.fill()
                    if (p.text.isNotBlank()) {
                        drawWrappedText(stream, p, r, strokeColor)
                    }
                }

                AnnotationType.TEXT_BOX -> {
                    if (p.text.isNotBlank()) {
                        val r = PdfCoordMapper.toPdfRect(p.left, p.top, p.width, p.height, pageW, pageH)
                        drawWrappedText(stream, p, r, strokeColor)
                    }
                }

                AnnotationType.NOTE -> {
                    val cx = PdfCoordMapper.toPdfX(p.left, pageW)
                    val cy = PdfCoordMapper.toPdfY(p.top, pageH)
                    stream.setNonStrokingColor(toAwtColor(0xFFFFD54FL))
                    stream.addRect(cx, cy - 16f, 16f, 16f)
                    stream.fill()
                    stream.setStrokingColor(toAwtColor(0xFF8D6E00L))
                    stream.setLineWidth(1f)
                    stream.addRect(cx, cy - 16f, 16f, 16f)
                    stream.stroke()
                }

                AnnotationType.IMAGE, AnnotationType.SIGNATURE -> {
                    if (p.assetPath.isNotBlank()) {
                        val assetFile = File(p.assetPath)
                        if (assetFile.exists()) {
                            val rawBmp = BitmapFactory.decodeFile(assetFile.absolutePath)
                            if (rawBmp != null) {
                                val finalBmp = if (p.rotationDeg != 0f) {
                                    val m = Matrix().apply { postRotate(p.rotationDeg) }
                                    Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true).also {
                                        if (it !== rawBmp) rawBmp.recycle()
                                    }
                                } else {
                                    rawBmp
                                }
                                try {
                                    val pdImage = LosslessFactory.createFromImage(doc, finalBmp)
                                    val r = PdfCoordMapper.toPdfRect(p.left, p.top, p.width, p.height, pageW, pageH)
                                    stream.drawImage(pdImage, r[0], r[1], r[2], r[3])
                                } finally {
                                    finalBmp.recycle()
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            stream.restoreGraphicsState()
        }
    }

    private fun drawWrappedText(
        stream: PDPageContentStream,
        p: AnnotationPayload,
        rect: FloatArray,
        textColor: AWTColor
    ) {
        val font = when (p.textFont) {
            TextFontKind.SANS -> PDType1Font.HELVETICA
            TextFontKind.SERIF -> PDType1Font.TIMES_ROMAN
            TextFontKind.MONO -> PDType1Font.COURIER
        }
        val fontSize = p.fontSizeSp.coerceIn(6f, 64f)
        val lineHeight = fontSize * 1.25f
        val safeText = p.text.replace(Regex("""[^\x20-\x7E\n]"""), "?")
        val lines = safeText.split("\n")

        stream.setNonStrokingColor(textColor)
        lines.forEachIndexed { idx, line ->
            val y = rect[1] + rect[3] - fontSize - (idx * lineHeight)
            if (y < rect[1] - fontSize) return@forEachIndexed
            val lineW = runCatching { font.getStringWidth(line) / 1000f * fontSize }.getOrDefault(0f)
            val x = when (p.textAlign) {
                TextAlignKind.LEFT -> rect[0] + 2f
                TextAlignKind.CENTER -> rect[0] + (rect[2] - lineW) / 2f
                TextAlignKind.RIGHT -> rect[0] + rect[2] - lineW - 2f
            }
            stream.beginText()
            stream.setFont(font, fontSize)
            stream.setTextMatrix(PdfMatrix.getTranslateInstance(x, y))
            stream.showText(line)
            stream.endText()
        }
    }

    private fun drawEllipse(stream: PDPageContentStream, x: Float, y: Float, w: Float, h: Float) {
        val k = 0.55228475f
        val ox = (w / 2f) * k
        val oy = (h / 2f) * k
        val xe = x + w
        val ye = y + h
        val xm = x + w / 2f
        val ym = y + h / 2f

        stream.moveTo(x, ym)
        stream.curveTo(x, ym + oy, xm - ox, ye, xm, ye)
        stream.curveTo(xm + ox, ye, xe, ym + oy, xe, ym)
        stream.curveTo(xe, ym - oy, xm + ox, y, xm, y)
        stream.curveTo(xm - ox, y, x, ym - oy, x, ym)
        stream.closePath()
    }

    private fun toAwtColor(argb: Long): AWTColor {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return AWTColor(r, g, b)
    }
}
