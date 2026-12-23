package com.perfectpdf.app.core.pdf

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

enum class ImageExportFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png")
}

data class StyledLine(val text: String, val fontSize: Float, val isBold: Boolean, val extraTopSpace: Float = 0f)

/**
 * Pure Markdown/text line parser & word wrapper (unit-testable).
 */
object MarkdownPdfLayout {

    fun parseAndWrap(rawText: String, maxCharsPerLine: Int = 78): List<StyledLine> {
        val result = mutableListOf<StyledLine>()
        val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')
        normalized.split("\n").forEach { rawLine ->
            val trimmed = rawLine.trimEnd()
            when {
                trimmed.isBlank() -> result.add(StyledLine("", 11f, false, extraTopSpace = 6f))
                trimmed.startsWith("### ") -> {
                    wrapText(trimmed.removePrefix("### "), (maxCharsPerLine * 0.85f).toInt().coerceAtLeast(24))
                        .forEachIndexed { i, seg -> result.add(StyledLine(seg, 13f, true, if (i == 0) 8f else 0f)) }
                }
                trimmed.startsWith("## ") -> {
                    wrapText(trimmed.removePrefix("## "), (maxCharsPerLine * 0.72f).toInt().coerceAtLeast(20))
                        .forEachIndexed { i, seg -> result.add(StyledLine(seg, 15.5f, true, if (i == 0) 10f else 0f)) }
                }
                trimmed.startsWith("# ") -> {
                    wrapText(trimmed.removePrefix("# "), (maxCharsPerLine * 0.6f).toInt().coerceAtLeast(18))
                        .forEachIndexed { i, seg -> result.add(StyledLine(seg, 19f, true, if (i == 0) 12f else 0f)) }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val bulletText = "• " + trimmed.drop(2).trimStart()
                    wrapText(bulletText, maxCharsPerLine)
                        .forEach { seg -> result.add(StyledLine(seg, 11f, false)) }
                }
                else -> {
                    wrapText(trimmed, maxCharsPerLine)
                        .forEach { seg -> result.add(StyledLine(seg, 11f, false)) }
                }
            }
        }
        return result
    }

    fun wrapText(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val lines = mutableListOf<String>()
        val words = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        var current = StringBuilder()
        for (word in words) {
            if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= maxChars) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return if (lines.isEmpty()) listOf("") else lines
    }
}

object PdfConverterEngine {

    /**
     * Converts selected PDF pages to JPG or PNG images saved into Pictures/EZYpdfeasypdf (MediaStore)
     * or app exports folder on API 28.
     */
    suspend fun pdfToImages(
        context: Context,
        sourceFile: File,
        pageIndices: List<Int>,
        format: ImageExportFormat,
        baseName: String,
        onProgress: (Float) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            if (pageIndices.isEmpty()) error("No pages selected.")
            var exportedCount = 0

            ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageIndices.forEachIndexed { i, pageIdx ->
                        coroutineContext.ensureActive()
                        if (pageIdx !in 0 until renderer.pageCount) return@forEachIndexed
                        renderer.openPage(pageIdx).use { page ->
                            val targetW = 1440
                            val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                            val targetH = (targetW * ratio).toInt().coerceIn(200, 3200)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            try {
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val displayName = "${baseName}_p${pageIdx + 1}.${format.extension}"
                                val compressFmt = if (format == ImageExportFormat.JPEG) {
                                    Bitmap.CompressFormat.JPEG
                                } else {
                                    Bitmap.CompressFormat.PNG
                                }
                                saveImageToDevice(context, bmp, displayName, format.mimeType, compressFmt)
                                exportedCount++
                            } finally {
                                bmp.recycle()
                            }
                        }
                        onProgress((i + 1).toFloat() / pageIndices.size.toFloat())
                    }
                }
            }
            exportedCount
        }
    }

    suspend fun pdfToText(sourceFile: File, asMarkdown: Boolean): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            PDDocument.load(sourceFile).use { doc ->
                val stripper = PDFTextStripper().apply { sortByPosition = true }
                val sb = StringBuilder()
                for (p in 1..doc.numberOfPages) {
                    coroutineContext.ensureActive()
                    stripper.startPage = p
                    stripper.endPage = p
                    val pageText = stripper.getText(doc).trim()
                    if (asMarkdown) {
                        sb.append("## Page ").append(p).append("\n\n")
                        sb.append(pageText).append("\n\n---\n\n")
                    } else {
                        sb.append(pageText).append("\n\n")
                    }
                }
                sb.toString().trim()
            }
        }
    }

    suspend fun saveTextExport(
        context: Context,
        content: String,
        fileName: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val outFile = File(exportsDir, fileName)
            outFile.writeText(content, Charsets.UTF_8)
            outFile
        }
    }

    suspend fun textToPdf(
        rawText: String,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (rawText.isBlank()) error("Enter or select text to convert.")
            outputFile.parentFile?.mkdirs()

            val lines = MarkdownPdfLayout.parseAndWrap(rawText)
            val pageW = PDRectangle.A4.width
            val pageH = PDRectangle.A4.height
            val margin = 52f
            val bottomLimit = margin

            PDDocument().use { doc ->
                var page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                var stream = PDPageContentStream(doc, page)
                var cursorY = pageH - margin

                try {
                    lines.forEachIndexed { idx, line ->
                        coroutineContext.ensureActive()
                        cursorY -= line.extraTopSpace
                        val lineHeight = line.fontSize * 1.4f
                        if (cursorY - lineHeight < bottomLimit) {
                            stream.close()
                            page = PDPage(PDRectangle.A4)
                            doc.addPage(page)
                            stream = PDPageContentStream(doc, page)
                            cursorY = pageH - margin
                        }
                        if (line.text.isNotEmpty()) {
                            val safe = line.text.replace(Regex("""[^\x20-\x7E]"""), " ")
                            val font = if (line.isBold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
                            stream.beginText()
                            stream.setFont(font, line.fontSize)
                            stream.newLineAtOffset(margin, cursorY - line.fontSize)
                            stream.showText(safe)
                            stream.endText()
                        }
                        cursorY -= lineHeight
                        onProgress((idx + 1).toFloat() / lines.size.coerceAtLeast(1).toFloat())
                    }
                } finally {
                    stream.close()
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }

    private fun saveImageToDevice(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
        mimeType: String,
        format: Bitmap.CompressFormat
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/EZYpdfeasypdf")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create image entry.")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(format, 92, out)
            } ?: error("Could not write exported image.")
        } else {
            val outDir = File(context.filesDir, "exports/images").apply { mkdirs() }
            FileOutputStream(File(outDir, displayName)).use { out ->
                bitmap.compress(format, 92, out)
            }
        }
    }
}
