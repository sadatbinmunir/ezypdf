package com.perfectpdf.app.core.pdf

import com.perfectpdf.app.core.data.datastore.CompressionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressionAndMarkdownTest {

    @Test
    fun `compression tiers decrease dimension and quality progressively`() {
        val low = CompressionPresets.specFor(CompressionLevel.LOW)
        val medium = CompressionPresets.specFor(CompressionLevel.MEDIUM)
        val high = CompressionPresets.specFor(CompressionLevel.HIGH)

        assertTrue(low.maxImageDimensionPx > medium.maxImageDimensionPx)
        assertTrue(medium.maxImageDimensionPx > high.maxImageDimensionPx)
        assertTrue(low.jpegQuality > medium.jpegQuality)
        assertTrue(medium.jpegQuality > high.jpegQuality)
    }

    @Test
    fun `calculates saved percentage safely`() {
        assertEquals(50, CompressionPresets.calculateSavedPercent(1000L, 500L))
        assertEquals(0, CompressionPresets.calculateSavedPercent(1000L, 1200L))
        assertEquals(0, CompressionPresets.calculateSavedPercent(0L, 500L))
    }

    @Test
    fun `parses markdown headings bullets and wraps long lines`() {
        val md = "# Title\n\n- First item\nThis is a very long sentence that definitely needs to wrap cleanly across multiple lines."
        val lines = MarkdownPdfLayout.parseAndWrap(md, maxCharsPerLine = 32)
        assertTrue(lines.first().isBold)
        assertEquals("Title", lines.first().text)
        assertTrue(lines.any { it.text.startsWith("• First item") })
        assertTrue(lines.all { it.text.length <= 34 })
    }
}
