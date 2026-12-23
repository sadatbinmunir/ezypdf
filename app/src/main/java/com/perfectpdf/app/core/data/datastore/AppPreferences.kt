package com.perfectpdf.app.core.data.datastore

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class LibrarySortOrder {
    DATE_DESC,
    DATE_ASC,
    NAME_ASC,
    NAME_DESC,
    SIZE_DESC
}

enum class DefaultViewMode {
    VERTICAL,
    SINGLE_PAGE,
    HORIZONTAL,
    REFLOW
}

enum class ReadingTintMode {
    ORIGINAL,
    NIGHT,
    SEPIA
}

enum class CompressionLevel {
    LOW,
    MEDIUM,
    HIGH
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val defaultViewMode: DefaultViewMode = DefaultViewMode.VERTICAL,
    val defaultReadingTint: ReadingTintMode = ReadingTintMode.ORIGINAL,
    val keepScreenOn: Boolean = false,
    val defaultCompression: CompressionLevel = CompressionLevel.MEDIUM,
    val librarySortOrder: LibrarySortOrder = LibrarySortOrder.DATE_DESC,
    val libraryIsGrid: Boolean = true,
    val appLockEnabled: Boolean = false,
    val appLockTimeoutMs: Long = 0L,
    val adSessionCount: Int = 0,
    val adLastInterstitialMs: Long = 0L
)
