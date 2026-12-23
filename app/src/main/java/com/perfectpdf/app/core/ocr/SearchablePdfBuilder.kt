package com.perfectpdf.app.core.ocr

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Embeds an invisible, selectable, searchable text layer beneath scanned PDF pages at exact
 * OCR bounding-box coordinates using PdfBox RenderingMode.NEITHER.
 */
object SearchablePdfBuilder {

    suspend fun embedTextLayer(
        sourceFile: File,
        ocrResults: List<OcrPageResult>,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            outputFile.parentFile?.mkdirs()

            val byPage = ocrResults.associateBy { it.pageIndex }
            val font = PDType1Font.HELVETICA

            PDDocument.load(sourceFile).use { doc ->
                val count = doc.numberOfPages.coerceAtLeast(1)
                for (pageIdx in 0 until doc.numberOfPages) {
                    coroutineContext.ensureActive()
                    val ocr = byPage[pageIdx]
                    if (ocr != null && ocr.boxes.isNotEmpty()) {
                        val page = doc.getPage(pageIdx)
                        val box = page.cropBox ?: page.mediaBox
                        val pageW = box.width
                        val pageH = box.height

                        PDPageContentStream(
                            doc,
                            page,
                            PDPageContentStream.AppendMode.APPEND,
                            true,
                            true
                        ).use { stream ->
                            stream.saveGraphicsState()
                            stream.setRenderingMode(RenderingMode.NEITHER)

                            for (tb in ocr.boxes) {
                                val safeText = tb.text.replace(Regex("""[^\x20-\x7E]"""), " ").trim()
                                if (safeText.isEmpty()) continue
                                val targetH = (tb.heightNorm * pageH).coerceIn(5f, 72f)
                                val targetW = (tb.widthNorm * pageW).coerceAtLeast(8f)
                                val x = tb.leftNorm * pageW
                                // Align baseline inside bottom-left PDF coordinates
                                val y = (1f - (tb.topNorm + tb.heightNorm)) * pageH + (targetH * 0.15f)
                                val fontSize = (targetH * 0.85f).coerceIn(5f, 48f)
                                val naturalW = runCatching {
                                    font.getStringWidth(safeText) / 1000f * fontSize
                                }.getOrDefault(0f)
                                val horizScalePct = if (naturalW > 1f) {
                                    ((targetW / naturalW) * 100f).coerceIn(40f, 250f)
                                } else {
                                    100f
                                }

                                stream.beginText()
                                stream.setFont(font, fontSize)
                                stream.setHorizontalScaling(horizScalePct)
                                stream.newLineAtOffset(x, y)
                                stream.showText(safeText)
                                stream.endText()
                            }

                            stream.restoreGraphicsState()
                        }
                    }
                    onProgress((pageIdx + 1).toFloat() / count.toFloat())
                }
                doc.save(outputFile)
            }
            outputFile
        }
    }
}
