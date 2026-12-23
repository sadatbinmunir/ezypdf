package com.perfectpdf.app.core.scanner

import kotlin.math.hypot
import kotlin.math.roundToInt

enum class ScanFilterMode(val label: String) {
    ORIGINAL("Original"),
    MAGIC_COLOR("Magic Color"),
    BLACK_AND_WHITE("B&W"),
    GRAYSCALE("Grayscale")
}

enum class ScanMode(val label: String) {
    DOCUMENT("Document"),
    ID_CARD("ID Card"),
    BOOK_SPLIT("Book Spread")
}

enum class ExportPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
    FIT_IMAGE("Fit to Image", 0, 0)
}

enum class ExportMargin(val label: String, val points: Float) {
    NONE("None", 0f),
    SMALL("Small", 18f),
    MEDIUM("Medium", 36f)
}

data class NormalizedPoint(val x: Float, val y: Float) {
    fun clamped(): NormalizedPoint = NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

data class IntRectBounds(val left: Int, val top: Int, val width: Int, val height: Int)

data class FloatRectBounds(val left: Float, val top: Float, val width: Float, val height: Float)

data class PageLayoutSpec(
    val pageWidthPt: Int,
    val pageHeightPt: Int,
    val imageRect: FloatRectBounds
)

/**
 * Pure geometry helpers for Book Spread splitting, ID Card A4 compositing, and PDF page layout.
 */
object ScanGeometry {

    fun bookSpreadSplitRects(
        imageWidth: Int,
        imageHeight: Int,
        gutterOverlapFraction: Float = 0.01f
    ): Pair<IntRectBounds, IntRectBounds> {
        val safeW = imageWidth.coerceAtLeast(2)
        val safeH = imageHeight.coerceAtLeast(1)
        val mid = safeW / 2
        val overlap = (safeW * gutterOverlapFraction.coerceIn(0f, 0.05f)).roundToInt()

        val leftW = (mid + overlap).coerceAtMost(safeW)
        val rightStart = (mid - overlap).coerceAtLeast(0)
        val rightW = (safeW - rightStart).coerceAtLeast(1)

        return IntRectBounds(0, 0, leftW, safeH) to IntRectBounds(rightStart, 0, rightW, safeH)
    }

    /**
     * Computes centered top (front) and bottom (back) placement rectangles for an ID Card scan
     * on a standard portrait A4 PDF page (595 x 842 pt).
     */
    fun idCardA4Layout(
        frontWidth: Int,
        frontHeight: Int,
        backWidth: Int,
        backHeight: Int,
        pageWidthPt: Int = ExportPageSize.A4.widthPt,
        pageHeightPt: Int = ExportPageSize.A4.heightPt
    ): Pair<FloatRectBounds, FloatRectBounds> {
        val horizontalMargin = 56f
        val gap = 42f
        val maxCardW = pageWidthPt - horizontalMargin * 2f
        val maxCardH = (pageHeightPt - 140f - gap) / 2f

        val frontRect = fitCenteredInBox(
            srcW = frontWidth,
            srcH = frontHeight,
            boxLeft = horizontalMargin,
            boxTop = (pageHeightPt / 2f) - gap / 2f - maxCardH,
            boxW = maxCardW,
            boxH = maxCardH,
            alignBottom = true
        )
        val backRect = fitCenteredInBox(
            srcW = backWidth,
            srcH = backHeight,
            boxLeft = horizontalMargin,
            boxTop = (pageHeightPt / 2f) + gap / 2f,
            boxW = maxCardW,
            boxH = maxCardH,
            alignBottom = false
        )
        return frontRect to backRect
    }

    fun computePageLayout(
        imageWidth: Int,
        imageHeight: Int,
        pageSize: ExportPageSize,
        margin: ExportMargin
    ): PageLayoutSpec {
        val safeW = imageWidth.coerceAtLeast(1)
        val safeH = imageHeight.coerceAtLeast(1)

        if (pageSize == ExportPageSize.FIT_IMAGE) {
            val m = margin.points
            val maxSide = maxOf(safeW, safeH).toFloat()
            val scaleToPt = (842f / maxSide).coerceAtMost(1f)
            val drawW = safeW * scaleToPt
            val drawH = safeH * scaleToPt
            val pageW = (drawW + m * 2f).roundToInt().coerceAtLeast(1)
            val pageH = (drawH + m * 2f).roundToInt().coerceAtLeast(1)
            return PageLayoutSpec(
                pageWidthPt = pageW,
                pageHeightPt = pageH,
                imageRect = FloatRectBounds(m, m, drawW, drawH)
            )
        }

        val isLandscape = safeW > safeH
        val pageW = if (isLandscape) pageSize.heightPt else pageSize.widthPt
        val pageH = if (isLandscape) pageSize.widthPt else pageSize.heightPt
        val m = margin.points
        val availW = (pageW - m * 2f).coerceAtLeast(10f)
        val availH = (pageH - m * 2f).coerceAtLeast(10f)
        val scale = minOf(availW / safeW.toFloat(), availH / safeH.toFloat())
        val drawW = safeW * scale
        val drawH = safeH * scale
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f

        return PageLayoutSpec(
            pageWidthPt = pageW,
            pageHeightPt = pageH,
            imageRect = FloatRectBounds(left, top, drawW, drawH)
        )
    }

    /**
     * Computes destination output width/height for a 4-corner perspective warp.
     */
    fun quadOutputSize(
        tl: NormalizedPoint,
        tr: NormalizedPoint,
        br: NormalizedPoint,
        bl: NormalizedPoint,
        srcWidth: Int,
        srcHeight: Int
    ): Pair<Int, Int> {
        val topW = hypot((tr.x - tl.x) * srcWidth, (tr.y - tl.y) * srcHeight)
        val bottomW = hypot((br.x - bl.x) * srcWidth, (br.y - bl.y) * srcHeight)
        val leftH = hypot((bl.x - tl.x) * srcWidth, (bl.y - tl.y) * srcHeight)
        val rightH = hypot((br.x - tr.x) * srcWidth, (br.y - tr.y) * srcHeight)

        val outW = maxOf(topW, bottomW).roundToInt().coerceIn(200, 2200)
        val outH = maxOf(leftH, rightH).roundToInt().coerceIn(200, 2800)
        return outW to outH
    }

    private fun fitCenteredInBox(
        srcW: Int,
        srcH: Int,
        boxLeft: Float,
        boxTop: Float,
        boxW: Float,
        boxH: Float,
        alignBottom: Boolean
    ): FloatRectBounds {
        val safeW = srcW.coerceAtLeast(1).toFloat()
        val safeH = srcH.coerceAtLeast(1).toFloat()
        val scale = minOf(boxW / safeW, boxH / safeH)
        val drawW = safeW * scale
        val drawH = safeH * scale
        val left = boxLeft + (boxW - drawW) / 2f
        val top = if (alignBottom) boxTop + (boxH - drawH) else boxTop
        return FloatRectBounds(left, top, drawW, drawH)
    }
}
