package com.perfectpdf.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRangeParserTest {

    @Test
    fun `parses mixed single pages and ranges sorted and deduplicated`() {
        val result = PageRangeParser.parse("8-10, 1-3, 5, 2", totalPages = 12)
        assertTrue(result is PageRangeParser.ParseResult.Success)
        val indices = (result as PageRangeParser.ParseResult.Success).zeroBasedIndices
        assertEquals(listOf(0, 1, 2, 4, 7, 8, 9), indices)
    }

    @Test
    fun `preserves order including reversed range when requested`() {
        val result = PageRangeParser.parse("5-3, 1", totalPages = 6, preserveOrder = true)
        assertTrue(result is PageRangeParser.ParseResult.Success)
        val indices = (result as PageRangeParser.ParseResult.Success).zeroBasedIndices
        assertEquals(listOf(4, 3, 2, 0), indices)
    }

    @Test
    fun `rejects out of bounds and malformed inputs`() {
        assertTrue(PageRangeParser.parse("0, 1", totalPages = 5) is PageRangeParser.ParseResult.Error)
        assertTrue(PageRangeParser.parse("1-8", totalPages = 5) is PageRangeParser.ParseResult.Error)
        assertTrue(PageRangeParser.parse("abc", totalPages = 5) is PageRangeParser.ParseResult.Error)
        assertTrue(PageRangeParser.parse("   ", totalPages = 5) is PageRangeParser.ParseResult.Error)
        assertTrue(PageRangeParser.parse("1", totalPages = 0) is PageRangeParser.ParseResult.Error)
    }

    @Test
    fun `splits pages into fixed chunks`() {
        val chunks = PageRangeParser.splitEveryN(totalPages = 7, chunkSize = 3)
        assertEquals(
            listOf(
                listOf(0, 1, 2),
                listOf(3, 4, 5),
                listOf(6)
            ),
            chunks
        )
    }
}
