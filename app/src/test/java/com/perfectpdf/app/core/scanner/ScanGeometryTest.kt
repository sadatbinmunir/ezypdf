package com.perfectpdf.app.core.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanGeometryTest {

    @Test
    fun `splits book spread into two sequential halves with small overlap`() {
        val (left, right) = ScanGeometry.bookSpreadSplitRects(imageWidth = 2000, imageHeight = 1400, gutterOverlapFraction = 0.01f)
        assertEquals(0, left.left)
        assertEquals(1020, left.width)
        assertEquals(980, right.left)
        assertEquals(1020, right.width)
        assertEquals(1400, left.height)
        assertEquals(1400, right.height)
    }

    @Test
    fun `positions front and back ID card centered on A4 without overlap`() {
        val (front, back) = ScanGeometry.idCardA4Layout(
            frontWidth = 1000, frontHeight = 630,
            backWidth = 1000, backHeight = 630
        )
        // Horizontally centered on 595pt A4
        val frontCenterX = front.left + front.width / 2f
        val backCenterX = back.left + back.width / 2f
        assertEquals(595f / 2f, frontCenterX, 1f)
        assertEquals(595f / 2f, backCenterX, 1f)
        // Front sits strictly above back
        assertTrue(front.top + front.height < back.top)
        // Both stay inside page height
        assertTrue(front.top >= 0f && back.top + back.height <= 842f)
    }

    @Test
    fun `computes A4 Letter and Fit-to-Image page layouts cleanly`() {
        val a4Portrait = ScanGeometry.computePageLayout(1000, 1400, ExportPageSize.A4, ExportMargin.SMALL)
        assertEquals(595, a4Portrait.pageWidthPt)
        assertEquals(842, a4Portrait.pageHeightPt)
        assertTrue(a4Portrait.imageRect.left >= 18f)
        assertTrue(a4Portrait.imageRect.top >= 18f)

        val letterLandscape = ScanGeometry.computePageLayout(1600, 900, ExportPageSize.LETTER, ExportMargin.MEDIUM)
        assertEquals(792, letterLandscape.pageWidthPt)
        assertEquals(612, letterLandscape.pageHeightPt)

        val fit = ScanGeometry.computePageLayout(800, 600, ExportPageSize.FIT_IMAGE, ExportMargin.NONE)
        assertEquals(800, fit.pageWidthPt)
        assertEquals(600, fit.pageHeightPt)
        assertEquals(0f, fit.imageRect.left, 0.01f)
    }

    @Test
    fun `computes 4-corner perspective output size within bounded limits`() {
        val (w, h) = ScanGeometry.quadOutputSize(
            tl = NormalizedPoint(0.1f, 0.1f),
            tr = NormalizedPoint(0.9f, 0.1f),
            br = NormalizedPoint(0.9f, 0.9f),
            bl = NormalizedPoint(0.1f, 0.9f),
            srcWidth = 1000,
            srcHeight = 1500
        )
        assertEquals(800, w)
        assertEquals(1200, h)
    }
}
