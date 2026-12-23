package com.perfectpdf.app.core.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.perfectpdf.app.core.common.DispatcherProvider
import com.perfectpdf.app.core.common.FileFormatters
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ImportedPdfMetadata(
    val displayName: String,
    val localPath: String,
    val thumbnailPath: String?,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val isEncrypted: Boolean
)

class DocumentStorageManager(
    private val context: Context,
    private val dispatchers: DispatcherProvider
) {
    private val documentsDir: File
        get() = File(context.filesDir, "documents").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    private val thumbnailsDir: File
        get() = File(context.cacheDir, "thumbnails").apply { mkdirs() }

    suspend fun importPdfFromUri(uri: Uri): Result<ImportedPdfMetadata> = withContext(dispatchers.io) {
        runCatching {
            val rawName = queryDisplayName(uri) ?: "Document.pdf"
            val displayName = FileFormatters.ensurePdfExtension(rawName)
            val targetFile = uniqueTargetFile(documentsDir, displayName)

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open selected file.")
            inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }

            if (targetFile.length() == 0L) {
                targetFile.delete()
                throw IllegalStateException("The selected file is empty.")
            }

            inspectAndGenerateThumbnail(targetFile, displayName)
        }
    }

    /**
     * Converts one or more gallery/shared image URIs into a watermark-free PDF inside app storage.
     */
    suspend fun createPdfFromImages(
        imageUris: List<Uri>,
        outputTitle: String = "Images_${System.currentTimeMillis()}.pdf"
    ): Result<ImportedPdfMetadata> = withContext(dispatchers.io) {
        runCatching {
            if (imageUris.isEmpty()) {
                throw IllegalArgumentException("No images selected.")
            }
            val displayName = FileFormatters.ensurePdfExtension(outputTitle)
            val targetFile = uniqueTargetFile(documentsDir, displayName)

            val pdfDocument = PdfDocument()
            try {
                var writtenPages = 0
                imageUris.forEachIndexed { index, uri ->
                    val bitmap = decodeBoundedBitmap(uri, maxDimension = 2048) ?: return@forEachIndexed
                    try {
                        // Fit onto standard A4 portrait (or landscape for wide images) at 72 dpi scale
                        val isLandscape = bitmap.width > bitmap.height
                        val pageWidth = if (isLandscape) 842 else 595
                        val pageHeight = if (isLandscape) 595 else 842
                        val margin = 24f

                        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                        val page = pdfDocument.startPage(pageInfo)
                        val canvas: Canvas = page.canvas
                        canvas.drawColor(Color.WHITE)

                        val availableW = pageWidth - margin * 2f
                        val availableH = pageHeight - margin * 2f
                        val scale = minOf(availableW / bitmap.width, availableH / bitmap.height)
                        val drawW = bitmap.width * scale
                        val drawH = bitmap.height * scale
                        val left = (pageWidth - drawW) / 2f
                        val top = (pageHeight - drawH) / 2f

                        val matrix = Matrix().apply {
                            postScale(scale, scale)
                            postTranslate(left, top)
                        }
                        canvas.drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
                        pdfDocument.finishPage(page)
                        writtenPages++
                    } finally {
                        bitmap.recycle()
                    }
                }
                if (writtenPages == 0) {
                    throw IllegalStateException("Could not decode any of the selected images.")
                }
                FileOutputStream(targetFile).use { out ->
                    pdfDocument.writeTo(out)
                }
            } finally {
                pdfDocument.close()
            }

            inspectAndGenerateThumbnail(targetFile, displayName)
        }
    }

    suspend fun inspectAndGenerateThumbnail(
        pdfFile: File,
        displayName: String
    ): ImportedPdfMetadata = withContext(dispatchers.io) {
        var pageCount = 0
        var isEncrypted = false
        var thumbnailPath: String? = null

        try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                    if (pageCount > 0) {
                        renderer.openPage(0).use { page ->
                            val targetWidth = 360
                            val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                            val targetHeight = (targetWidth * ratio).toInt().coerceIn(200, 640)
                            val bitmap = Bitmap.createBitmap(
                                targetWidth,
                                targetHeight,
                                Bitmap.Config.ARGB_8888
                            )
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                                val thumbFile = File(thumbnailsDir, "${pdfFile.nameWithoutExtension}_${UUID.randomUUID().toString().take(8)}.jpg")
                                FileOutputStream(thumbFile).use { out ->
                                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                                }
                                thumbnailPath = thumbFile.absolutePath
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
        } catch (_: SecurityException) {
            isEncrypted = true
        } catch (_: Exception) {
            // Fallback inspection via PdfBox for edge-case PDFs or password-protected files
            try {
                PDDocument.load(pdfFile).use { doc ->
                    pageCount = doc.numberOfPages
                    isEncrypted = doc.isEncrypted
                }
            } catch (_: InvalidPasswordException) {
                isEncrypted = true
            } catch (_: Exception) {
                // Keep defaults; reader will surface detailed error when opened
            }
        }

        ImportedPdfMetadata(
            displayName = displayName,
            localPath = pdfFile.absolutePath,
            thumbnailPath = thumbnailPath,
            fileSizeBytes = pdfFile.length(),
            pageCount = pageCount,
            isEncrypted = isEncrypted
        )
    }

    suspend fun deleteLocalFiles(localPath: String, thumbnailPath: String?) = withContext(dispatchers.io) {
        if (localPath.isNotBlank()) {
            runCatching { File(localPath).delete() }
        }
        if (!thumbnailPath.isNullOrBlank()) {
            runCatching { File(thumbnailPath).delete() }
        }
    }

    suspend fun clearThumbnailsCache(): Long = withContext(dispatchers.io) {
        var freed = 0L
        thumbnailsDir.listFiles()?.forEach { file ->
            freed += file.length()
            file.delete()
        }
        freed
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun uniqueTargetFile(dir: File, displayName: String): File {
        val base = FileFormatters.sanitizeFileName(displayName.removeSuffix(".pdf").removeSuffix(".PDF"))
        val suffix = UUID.randomUUID().toString().take(8)
        return File(dir, "${base}_$suffix.pdf")
    }

    private fun decodeBoundedBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null

        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        if (width <= 0 || height <= 0) return null

        var sampleSize = 1
        while (maxOf(width / sampleSize, height / sampleSize) > maxDimension) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }
}
