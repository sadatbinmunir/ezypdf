package com.perfectpdf.app.core.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Specification for a single page inside the Page Organizer.
 * [sourcePageIndex] == -1 represents a newly inserted blank page.
 */
data class OrganizerPageSpec(
    val id: String,
    val sourcePageIndex: Int,
    val rotationDeltaDeg: Int = 0,
    val cropMarginPercent: Float = 0f // 0f..0.25f per edge
)

object PdfOrganizerEngine {

    suspend fun applyChanges(
        sourceFile: File,
        pageSpecs: List<OrganizerPageSpec>,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            if (pageSpecs.isEmpty()) error("Document must contain at least one page.")
            outputFile.parentFile?.mkdirs()

            val tempOut = File(outputFile.parentFile, "${outputFile.nameWithoutExtension}_org_tmp.pdf")
            try {
                PDDocument.load(sourceFile).use { srcDoc ->
                    PDDocument().use { dstDoc ->
                        val defaultSize = if (srcDoc.numberOfPages > 0) {
                            srcDoc.getPage(0).mediaBox ?: PDRectangle.A4
                        } else {
                            PDRectangle.A4
                        }

                        pageSpecs.forEachIndexed { idx, spec ->
                            coroutineContext.ensureActive()
                            val newPage = if (spec.sourcePageIndex < 0) {
                                PDPage(defaultSize)
                            } else {
                                if (spec.sourcePageIndex !in 0 until srcDoc.numberOfPages) return@forEachIndexed
                                val srcPage = srcDoc.getPage(spec.sourcePageIndex)
                                dstDoc.importPage(srcPage)
                            }
                            if (spec.rotationDeltaDeg % 360 != 0) {
                                val combined = (newPage.rotation + spec.rotationDeltaDeg) % 360
                                newPage.rotation = if (combined < 0) combined + 360 else combined
                            }
                            val cropPct = spec.cropMarginPercent.coerceIn(0f, 0.25f)
                            if (cropPct > 0f) {
                                val box = newPage.cropBox ?: newPage.mediaBox
                                val dx = box.width * cropPct
                                val dy = box.height * cropPct
                                newPage.cropBox = PDRectangle(
                                    box.lowerLeftX + dx,
                                    box.lowerLeftY + dy,
                                    (box.width - dx * 2f).coerceAtLeast(36f),
                                    (box.height - dy * 2f).coerceAtLeast(36f)
                                )
                            }
                            if (spec.sourcePageIndex < 0) {
                                dstDoc.addPage(newPage)
                            }
                            onProgress((idx + 1).toFloat() / pageSpecs.size.toFloat())
                        }
                        dstDoc.save(tempOut)
                    }
                }
                tempOut.copyTo(outputFile, overwrite = true)
            } finally {
                runCatching { tempOut.delete() }
            }
            outputFile
        }
    }

    suspend fun extractPages(
        sourceFile: File,
        zeroBasedIndices: List<Int>,
        outputFile: File
    ): Result<File> {
        val specs = zeroBasedIndices.mapIndexed { i, srcIdx ->
            OrganizerPageSpec(id = "ext_${i}_$srcIdx", sourcePageIndex = srcIdx)
        }
        return applyChanges(sourceFile, specs, outputFile)
    }
}
