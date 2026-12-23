package com.perfectpdf.app.core.pdf

import com.perfectpdf.app.core.common.PageRangeParser
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

object PdfMergeSplitEngine {

    suspend fun mergePdfs(
        sourceFiles: List<File>,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val valid = sourceFiles.filter { it.exists() }
            if (valid.size < 2) error("Select at least 2 PDF files to merge.")
            outputFile.parentFile?.mkdirs()

            val merger = PDFMergerUtility().apply {
                destinationFileName = outputFile.absolutePath
            }
            valid.forEachIndexed { idx, file ->
                coroutineContext.ensureActive()
                merger.addSource(file)
                onProgress((idx + 1).toFloat() / (valid.size + 1).toFloat())
            }
            merger.mergeDocuments(null)
            onProgress(1f)
            outputFile
        }
    }

    suspend fun splitByRanges(
        sourceFile: File,
        zeroBasedPages: List<Int>,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            if (zeroBasedPages.isEmpty()) error("Select at least one page.")
            outputFile.parentFile?.mkdirs()

            PDDocument.load(sourceFile).use { src ->
                PDDocument().use { dst ->
                    zeroBasedPages.forEachIndexed { idx, pageIdx ->
                        coroutineContext.ensureActive()
                        if (pageIdx in 0 until src.numberOfPages) {
                            dst.importPage(src.getPage(pageIdx))
                        }
                        onProgress((idx + 1).toFloat() / zeroBasedPages.size.toFloat())
                    }
                    if (dst.numberOfPages == 0) error("No valid pages matched that range.")
                    dst.save(outputFile)
                }
            }
            outputFile
        }
    }

    suspend fun splitEveryN(
        sourceFile: File,
        chunkSize: Int,
        outputDir: File,
        baseName: String,
        onProgress: (Float) -> Unit = {}
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            if (chunkSize <= 0) error("Chunk size must be at least 1.")
            outputDir.mkdirs()

            val results = mutableListOf<File>()
            PDDocument.load(sourceFile).use { src ->
                val chunks = PageRangeParser.splitEveryN(src.numberOfPages, chunkSize)
                chunks.forEachIndexed { partIdx, pageIndices ->
                    coroutineContext.ensureActive()
                    val partFile = File(outputDir, "${baseName}_part${partIdx + 1}.pdf")
                    PDDocument().use { dst ->
                        pageIndices.forEach { p -> dst.importPage(src.getPage(p)) }
                        dst.save(partFile)
                    }
                    results.add(partFile)
                    onProgress((partIdx + 1).toFloat() / chunks.size.coerceAtLeast(1).toFloat())
                }
            }
            results
        }
    }
}
