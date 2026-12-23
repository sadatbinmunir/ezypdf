package com.perfectpdf.app.core.pdf

import android.graphics.Bitmap
import android.util.LruCache

data class PdfPageKey(
    val documentPath: String,
    val pageIndex: Int,
    val targetWidthPx: Int,
    val revision: Int = 0
)

/**
 * Memory-bounded LRU cache for rendered PDF page bitmaps.
 * Prevents OutOfMemoryError when scrolling large documents.
 */
class PdfBitmapCache(
    maxMemoryKb: Int = defaultCacheSizeKb()
) {
    private val cache = object : LruCache<PdfPageKey, Bitmap>(maxMemoryKb.coerceAtLeast(4 * 1024)) {
        override fun sizeOf(key: PdfPageKey, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun get(key: PdfPageKey): Bitmap? {
        val bmp = cache.get(key) ?: return null
        return if (bmp.isRecycled) {
            cache.remove(key)
            null
        } else {
            bmp
        }
    }

    fun put(key: PdfPageKey, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun evictDocument(documentPath: String) {
        val snapshot = cache.snapshot()
        snapshot.keys
            .filter { it.documentPath == documentPath }
            .forEach { cache.remove(it) }
    }

    fun clear() {
        cache.evictAll()
    }

    companion object {
        fun defaultCacheSizeKb(): Int {
            val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
            // Cap at 64 MB or 1/6 of max heap so large PDFs never trigger OOM.
            return (maxHeapKb / 6).coerceIn(8 * 1024, 64 * 1024)
        }
    }
}
