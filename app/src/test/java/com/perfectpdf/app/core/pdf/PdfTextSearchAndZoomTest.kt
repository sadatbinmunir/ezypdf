package com.perfectpdf.app.core.pdf

import androidx.compose.ui.geometry.Offset
import com.perfectpdf.app.feature.reader.ZoomMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTextSearchAndZoomTest {

    @Test
    fun `finds case-insensitive matches across multiple pages with snippets`() {
        val pages = listOf(
            "Quarterly invoice summary for March. Total invoice amount is 420.",
            "No matching words on this page.",
            "Appendix: INVOICE verification completed offline."
        )
        val matches = PdfTextExtractor.searchInPages(pages, "invoice")
        assertEquals(3, matches.size)
        assertEquals(0, matches[0].pageIndex)
        assertEquals(0, matches[0].occurrenceInPage)
        assertEquals(0, matches[1].pageIndex)
        assertEquals(1, matches[1].occurrenceInPage)
        assertEquals(2, matches[2].pageIndex)
        assertTrue(matches[2].snippet.contains("INVOICE"))
    }

    @Test
    fun `returns empty list for blank query or empty pages`() {
        assertTrue(PdfTextExtractor.searchInPages(listOf("hello"), "   ").isEmpty())
        assertTrue(PdfTextExtractor.searchInPages(emptyList(), "hello").isEmpty())
    }

    @Test
    fun `clamps zoom pan offset to zero at default scale and bounds when zoomed`() {
        assertEquals(Offset.Zero, ZoomMath.clampOffset(Offset(500f, -300f), scale = 1.0f))

        val clamped = ZoomMath.clampOffset(Offset(9999f, -9999f), scale = 2.0f, maxDimensionPx = 1000f)
        assertEquals(500f, clamped.x, 0.01f)
        assertEquals(-500f, clamped.y, 0.01f)
    }
}
