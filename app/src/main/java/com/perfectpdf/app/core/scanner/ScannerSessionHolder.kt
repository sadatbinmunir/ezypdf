package com.perfectpdf.app.core.scanner

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/**
 * Holds staged scan pages across Scanner / CameraX Fallback / Gallery Picker -> Review Studio
 * without stuffing large bitmaps inside navigation arguments.
 */
class ScannerSessionHolder(context: Context) {

    val stagingDir: File = File(context.cacheDir, "scan_staging").apply { mkdirs() }

    private val _pages = MutableStateFlow<List<ScanPageItem>>(emptyList())
    val pages: StateFlow<List<ScanPageItem>> = _pages.asStateFlow()

    private val _mode = MutableStateFlow(ScanMode.DOCUMENT)
    val mode: StateFlow<ScanMode> = _mode.asStateFlow()

    fun setMode(mode: ScanMode) {
        _mode.value = mode
    }

    fun replacePages(newPages: List<ScanPageItem>) {
        _pages.value = newPages
    }

    fun addPages(newPages: List<ScanPageItem>) {
        if (newPages.isEmpty()) return
        _pages.update { it + newPages }
    }

    fun updatePage(page: ScanPageItem) {
        _pages.update { list -> list.map { if (it.id == page.id) page else it } }
    }

    fun replacePageWithMany(targetId: String, replacements: List<ScanPageItem>) {
        _pages.update { list ->
            buildList {
                for (item in list) {
                    if (item.id == targetId) addAll(replacements) else add(item)
                }
            }
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        _pages.update { list ->
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update list
            }
            val mutable = list.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            mutable
        }
    }

    fun removePage(id: String) {
        _pages.update { list -> list.filterNot { it.id == id } }
    }

    fun applyFilterToAll(filter: ScanFilterMode) {
        _pages.update { list -> list.map { it.copy(filter = filter) } }
    }

    fun clearSession() {
        _pages.value = emptyList()
        _mode.value = ScanMode.DOCUMENT
        runCatching {
            stagingDir.listFiles()?.forEach { it.delete() }
        }
    }
}
