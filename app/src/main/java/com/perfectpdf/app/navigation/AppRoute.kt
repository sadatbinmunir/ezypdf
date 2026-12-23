package com.perfectpdf.app.navigation

sealed class AppRoute(val route: String) {
    data object Home : AppRoute("home")
    data object Reader : AppRoute("reader/{documentId}") {
        fun create(documentId: Long): String = "reader/$documentId"
    }
    data object Scanner : AppRoute("scanner")
    data object CameraXFallback : AppRoute("scanner_camerax/{mode}") {
        fun create(mode: String): String = "scanner_camerax/$mode"
    }
    data object ScanReview : AppRoute("scan_review")
    data object Editor : AppRoute("editor/{documentId}/{pageIndex}") {
        fun create(documentId: Long, pageIndex: Int): String = "editor/$documentId/$pageIndex"
    }
    data object SignatureStudio : AppRoute("signature_studio")
    data object ToolsHub : AppRoute("tools")
    data object Organizer : AppRoute("organizer/{documentId}") {
        fun create(documentId: Long): String = "organizer/$documentId"
    }
    data object MergeSplit : AppRoute("merge_split/{startSplit}") {
        fun create(startSplit: Boolean): String = "merge_split/$startSplit"
    }
    data object Compress : AppRoute("tool_compress")
    data object Convert : AppRoute("tool_convert")
    data object Watermark : AppRoute("tool_watermark")
    data object Security : AppRoute("tool_security")
    data object Ocr : AppRoute("tool_ocr")
    data object Settings : AppRoute("settings")
}
