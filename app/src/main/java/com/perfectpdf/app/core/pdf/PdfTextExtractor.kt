package com.perfectpdf.app.core.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

data class PdfOutlineEntry(
    val title: String,
    val pageIndex: Int,
    val depth: Int
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val occurrenceInPage: Int
)

/**
 * Extracts text (for Reflow mode, TTS, and Search) and document outlines (TOC) using PdfBox on IO.
 */
object PdfTextExtractor {

    suspend fun extractPageText(file: File, pageIndex: Int): String = withContext(Dispatchers.IO) {
        if (!file.exists() || pageIndex < 0) return@withContext ""
        runCatching {
            PDDocument.load(file).use { doc ->
                if (pageIndex >= doc.numberOfPages) return@use ""
                val stripper = PDFTextStripper().apply {
                    startPage = pageIndex + 1
                    endPage = pageIndex + 1
                    sortByPosition = true
                }
                cleanExtractedText(stripper.getText(doc))
            }
        }.getOrDefault("")
    }

    suspend fun extractAllPages(file: File): List<String> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            PDDocument.load(file).use { doc ->
                val count = doc.numberOfPages
                val stripper = PDFTextStripper().apply { sortByPosition = true }
                buildList(count) {
                    for (pageNum in 1..count) {
                        coroutineContext.ensureActive()
                        stripper.startPage = pageNum
                        stripper.endPage = pageNum
                        add(cleanExtractedText(stripper.getText(doc)))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun extractOutline(file: File): List<PdfOutlineEntry> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            PDDocument.load(file).use { doc ->
                val outline = doc.documentCatalog?.documentOutline ?: return@use emptyList()
                val entries = mutableListOf<PdfOutlineEntry>()
                fun walk(item: PDOutlineItem?, depth: Int) {
                    var current = item
                    while (current != null) {
                        val targetPage = runCatching { current.findDestinationPage(doc) }.getOrNull()
                        val pageIdx = if (targetPage != null) {
                            doc.pages.indexOf(targetPage).coerceAtLeast(0)
                        } else {
                            0
                        }
                        val label = current.title?.trim().orEmpty()
                        if (label.isNotEmpty()) {
                            entries.add(PdfOutlineEntry(title = label, pageIndex = pageIdx, depth = depth))
                        }
                        walk(current.firstChild, depth + 1)
                        current = current.nextSibling
                    }
                }
                walk(outline.firstChild, 0)
                entries
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Pure matching helper (unit-tested) that finds all case-insensitive occurrences across pages
     * and returns compact readable snippets.
     */
    fun searchInPages(pages: List<String>, rawQuery: String, maxMatches: Int = 500): List<PdfSearchMatch> {
        val query = rawQuery.trim()
        if (query.isEmpty() || pages.isEmpty()) return emptyList()

        val matches = mutableListOf<PdfSearchMatch>()
        pages.forEachIndexed { pageIndex, text ->
            if (matches.size >= maxMatches) return matches
            var searchFrom = 0
            var occurrence = 0
            while (searchFrom < text.length && matches.size < maxMatches) {
                val idx = text.indexOf(query, startIndex = searchFrom, ignoreCase = true)
                if (idx < 0) break
                val start = (idx - 32).coerceAtLeast(0)
                val end = (idx + query.length + 48).coerceAtMost(text.length)
                val prefix = if (start > 0) "…" else ""
                val suffix = if (end < text.length) "…" else ""
                val snippet = (prefix + text.substring(start, end) + suffix)
                    .replace('\n', ' ')
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                matches.add(
                    PdfSearchMatch(
                        pageIndex = pageIndex,
                        snippet = snippet,
                        occurrenceInPage = occurrence
                    )
                )
                occurrence++
                searchFrom = idx + query.length.coerceAtLeast(1)
            }
        }
        return matches
    }

    private fun cleanExtractedText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("""[ \t]+\n"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }
}
