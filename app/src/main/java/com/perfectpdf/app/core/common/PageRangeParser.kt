package com.perfectpdf.app.core.common

/**
 * Parses 1-based user page range strings (e.g., "1-3, 5, 8-12") into sorted or ordered
 * 0-based page indices validated against [totalPages].
 */
object PageRangeParser {

    sealed interface ParseResult {
        data class Success(val zeroBasedIndices: List<Int>) : ParseResult
        data class Error(val message: String) : ParseResult
    }

    fun parse(
        input: String,
        totalPages: Int,
        preserveOrder: Boolean = false,
        deduplicate: Boolean = true
    ): ParseResult {
        if (totalPages <= 0) {
            return ParseResult.Error("Document has no pages.")
        }
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return ParseResult.Error("Enter at least one page or range (e.g. 1-3, 5).")
        }

        val collected = mutableListOf<Int>()
        val parts = trimmed.split(",")
        for (rawPart in parts) {
            val part = rawPart.trim()
            if (part.isEmpty()) continue

            if (part.contains("-")) {
                val bounds = part.split("-").map { it.trim() }
                if (bounds.size != 2) {
                    return ParseResult.Error("Invalid range: '$part'.")
                }
                val start = bounds[0].toIntOrNull()
                    ?: return ParseResult.Error("Invalid page number in '$part'.")
                val end = bounds[1].toIntOrNull()
                    ?: return ParseResult.Error("Invalid page number in '$part'.")
                if (start < 1 || end < 1 || start > totalPages || end > totalPages) {
                    return ParseResult.Error("Range '$part' is outside 1–$totalPages.")
                }
                val step = if (start <= end) 1 else -1
                var current = start
                while (true) {
                    collected.add(current - 1)
                    if (current == end) break
                    current += step
                }
            } else {
                val page = part.toIntOrNull()
                    ?: return ParseResult.Error("Invalid page number: '$part'.")
                if (page < 1 || page > totalPages) {
                    return ParseResult.Error("Page $page is outside 1–$totalPages.")
                }
                collected.add(page - 1)
            }
        }

        if (collected.isEmpty()) {
            return ParseResult.Error("Enter at least one valid page number.")
        }

        val distinct = if (deduplicate) collected.distinct() else collected
        val result = if (preserveOrder) distinct else distinct.sorted()
        return ParseResult.Success(result)
    }

    /**
     * Splits pages [0 until totalPages] into fixed-size chunks of [chunkSize].
     */
    fun splitEveryN(totalPages: Int, chunkSize: Int): List<List<Int>> {
        if (totalPages <= 0 || chunkSize <= 0) return emptyList()
        return (0 until totalPages).chunked(chunkSize)
    }
}
