package com.perfectpdf.app.core.common

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FileFormatters {

    private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\x00-\x1F]""")
    private val FTS_SPECIAL_CHARS = Regex("""["*+\-():^~]""")
    private val WHITESPACE = Regex("""\s+""")

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroup = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceAtMost(units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroup.toDouble())
        return if (value >= 100.0 || digitGroup == 0) {
            String.format(Locale.US, "%.0f %s", value, units[digitGroup])
        } else {
            String.format(Locale.US, "%.1f %s", value, units[digitGroup])
        }
    }

    fun formatDate(epochMillis: Long?): String {
        if (epochMillis == null || epochMillis <= 0L) return "—"
        return DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
            .format(Date(epochMillis))
    }

    /**
     * Produces a safe filename while preserving extension intent.
     */
    fun sanitizeFileName(raw: String, fallback: String = "Document.pdf"): String {
        val cleaned = raw
            .replace(INVALID_FILENAME_CHARS, "_")
            .trim()
            .trim('.', '_')
            .replace(WHITESPACE, " ")
        if (cleaned.isEmpty()) return fallback
        return if (cleaned.length > 180) cleaned.take(180).trimEnd() else cleaned
    }

    /**
     * Ensures a PDF filename ends cleanly with `.pdf`.
     */
    fun ensurePdfExtension(name: String): String {
        val safe = sanitizeFileName(name)
        return if (safe.lowercase(Locale.ROOT).endsWith(".pdf")) safe else "$safe.pdf"
    }

    /**
     * Sanitizes user search text for SQLite FTS4 MATCH queries so punctuation never throws syntax errors.
     * Example: `invoice "2025"-A` -> `invoice* 2025* A*`
     */
    fun sanitizeFtsQuery(rawQuery: String): String {
        val tokens = rawQuery
            .replace(FTS_SPECIAL_CHARS, " ")
            .trim()
            .split(WHITESPACE)
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(separator = " ") { token -> "$token*" }
    }
}
