package com.perfectpdf.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.perfectpdf.app.core.data.datastore.AppPreferences
import com.perfectpdf.app.core.di.AppContainer
import com.perfectpdf.app.core.di.viewModelFactory
import com.perfectpdf.app.core.scanner.ScanImageProcessor
import com.perfectpdf.app.core.scanner.ScanMode
import com.perfectpdf.app.core.scanner.ScanPageItem
import com.perfectpdf.app.feature.editor.EditorScreen
import com.perfectpdf.app.feature.editor.EditorViewModel
import com.perfectpdf.app.feature.editor.SignatureStudioScreen
import com.perfectpdf.app.feature.home.HomeScreen
import com.perfectpdf.app.feature.home.HomeViewModel
import com.perfectpdf.app.feature.reader.ReaderScreen
import com.perfectpdf.app.feature.reader.ReaderViewModel
import com.perfectpdf.app.feature.scanner.CameraXFallbackScreen
import com.perfectpdf.app.feature.scanner.ScanReviewScreen
import com.perfectpdf.app.feature.scanner.ScannerHubScreen
import com.perfectpdf.app.feature.settings.SettingsScreen
import com.perfectpdf.app.feature.tools.CompressScreen
import com.perfectpdf.app.feature.tools.ConvertScreen
import com.perfectpdf.app.feature.tools.MergeSplitScreen
import com.perfectpdf.app.feature.tools.OcrScreen
import com.perfectpdf.app.feature.tools.PageOrganizerScreen
import com.perfectpdf.app.feature.tools.SecurityScreen
import com.perfectpdf.app.feature.tools.ToolsHubScreen
import com.perfectpdf.app.feature.tools.WatermarkStampScreen
import kotlinx.coroutines.launch

@Composable
fun PerfectPdfNavHost(
    navController: NavHostController,
    container: AppContainer,
    preferences: AppPreferences,
    homeViewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            HomeViewModel(
                documentRepository = container.documentRepository,
                preferencesRepository = container.preferencesRepository,
                adManager = container.adManager
            )
        }
    )
) {
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext

    NavHost(
        navController = navController,
        startDestination = AppRoute.Home.route
    ) {
        composable(AppRoute.Home.route) {
            val uiState by homeViewModel.uiState.collectAsState()
            HomeScreen(
                uiState = uiState,
                adManager = container.adManager,
                onOpenDocument = { doc ->
                    homeViewModel.recordDocumentOpened(doc)
                    navController.navigate(AppRoute.Reader.create(doc.id))
                },
                onOpenScanner = { navController.navigate(AppRoute.Scanner.route) },
                onOpenTools = { navController.navigate(AppRoute.ToolsHub.route) },
                onOpenSettings = { navController.navigate(AppRoute.Settings.route) },
                onSelectTab = homeViewModel::selectTab,
                onOpenFolder = homeViewModel::openFolder,
                onCloseFolder = homeViewModel::closeFolder,
                onSetSearchActive = homeViewModel::setSearchActive,
                onSearchQueryChange = homeViewModel::updateSearchQuery,
                onSortOrderChange = homeViewModel::setSortOrder,
                onToggleGridView = homeViewModel::toggleGridView,
                onToggleSelectDocument = homeViewModel::toggleSelectDocument,
                onSelectAll = homeViewModel::selectAllVisible,
                onClearSelection = homeViewModel::clearSelection,
                onImportPdf = { uri -> homeViewModel.importPdf(uri) },
                onCreatePdfFromImages = { uris ->
                    scope.launch {
                        val staged = uris.mapNotNull { uri ->
                            ScanImageProcessor.copyUriToStaging(
                                context = appContext,
                                uri = uri,
                                stagingDir = container.scannerSessionHolder.stagingDir
                            )
                        }
                        if (staged.isNotEmpty()) {
                            container.scannerSessionHolder.setMode(ScanMode.DOCUMENT)
                            container.scannerSessionHolder.replacePages(staged)
                            navController.navigate(AppRoute.ScanReview.route)
                        }
                    }
                },
                onToggleFavorite = homeViewModel::toggleFavorite,
                onRenameDocument = homeViewModel::renameDocument,
                onDeleteDocuments = homeViewModel::deleteDocuments,
                onMoveDocuments = homeViewModel::moveDocumentsToFolder,
                onCreateFolder = homeViewModel::createFolder,
                onDeleteFolder = homeViewModel::deleteFolder,
                onConsumeMessage = homeViewModel::consumeMessage
            )
        }

        composable(AppRoute.Scanner.route) {
            ScannerHubScreen(
                sessionHolder = container.scannerSessionHolder,
                onOpenCameraXFallback = { mode ->
                    navController.navigate(AppRoute.CameraXFallback.create(mode.name))
                },
                onOpenReviewStudio = {
                    navController.navigate(AppRoute.ScanReview.route)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = AppRoute.CameraXFallback.route,
            arguments = listOf(navArgument("mode") { type = NavType.StringType })
        ) { backStackEntry ->
            val modeName = backStackEntry.arguments?.getString("mode") ?: ScanMode.DOCUMENT.name
            val mode = runCatching { ScanMode.valueOf(modeName) }.getOrDefault(ScanMode.DOCUMENT)
            val stagedCount = container.scannerSessionHolder.pages.collectAsState().value.size
            val hint = when {
                mode == ScanMode.ID_CARD && stagedCount == 0 -> "Capture ID Front"
                mode == ScanMode.ID_CARD -> "Capture ID Back"
                mode == ScanMode.BOOK_SPLIT -> "Capture 2-Page Spread"
                else -> "Capture Document Page"
            }
            CameraXFallbackScreen(
                stagingDir = container.scannerSessionHolder.stagingDir,
                captureHint = hint,
                onImageCropped = { croppedFile ->
                    scope.launch {
                        val pageItem = ScanPageItem(imagePath = croppedFile.absolutePath)
                        if (mode == ScanMode.BOOK_SPLIT) {
                            val split = ScanImageProcessor.splitBookSpread(
                                pageItem,
                                container.scannerSessionHolder.stagingDir
                            )
                            container.scannerSessionHolder.addPages(split)
                        } else {
                            container.scannerSessionHolder.addPages(listOf(pageItem))
                        }
                        if (mode == ScanMode.ID_CARD && stagedCount == 0) {
                            // Prompt user cleanly to capture back side next in same flow
                            navController.navigate(AppRoute.CameraXFallback.create(ScanMode.ID_CARD.name)) {
                                popUpTo(AppRoute.CameraXFallback.route) { inclusive = true }
                            }
                        } else {
                            navController.navigate(AppRoute.ScanReview.route) {
                                popUpTo(AppRoute.CameraXFallback.route) { inclusive = true }
                            }
                        }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.ScanReview.route) {
            ScanReviewScreen(
                sessionHolder = container.scannerSessionHolder,
                documentRepository = container.documentRepository,
                adManager = container.adManager,
                onExportedOpenReader = { docId ->
                    navController.navigate(AppRoute.Reader.create(docId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = AppRoute.Reader.route,
            arguments = listOf(navArgument("documentId") { type = NavType.LongType })
        ) { backStackEntry ->
            val docId = backStackEntry.arguments?.getLong("documentId") ?: return@composable
            val appContext = LocalContext.current.applicationContext
            val readerViewModel: ReaderViewModel = viewModel(
                key = "reader_$docId",
                factory = viewModelFactory {
                    ReaderViewModel(
                        documentId = docId,
                        appContext = appContext,
                        documentRepository = container.documentRepository,
                        preferencesRepository = container.preferencesRepository,
                        bitmapCache = container.pdfBitmapCache
                    )
                }
            )
            val uiState by readerViewModel.uiState.collectAsState()
            val ttsState by readerViewModel.ttsState.collectAsState()
            val jumpEvent by readerViewModel.jumpToPageEvent.collectAsState()
            ReaderScreen(
                uiState = uiState,
                ttsState = ttsState,
                jumpToPageEvent = jumpEvent,
                renderPage = readerViewModel::renderPage,
                getAspectRatio = readerViewModel::getAspectRatio,
                onBack = { navController.popBackStack() },
                onOpenEditor = { pageIdx ->
                    navController.navigate(AppRoute.Editor.create(docId, pageIdx))
                },
                onOpenOrganizer = {
                    navController.navigate(AppRoute.Organizer.create(docId))
                },
                onPageVisible = readerViewModel::onPageVisible,
                onGoToPage = readerViewModel::goToPage,
                onConsumeJumpEvent = readerViewModel::consumeJumpEvent,
                onToggleChrome = readerViewModel::toggleChrome,
                onOpenSheet = readerViewModel::openSheet,
                onCloseSheet = readerViewModel::closeSheet,
                onViewModeChange = readerViewModel::setViewMode,
                onTintModeChange = readerViewModel::setTintMode,
                onKeepScreenOnChange = readerViewModel::setKeepScreenOn,
                onBrightnessChange = readerViewModel::setBrightnessOverride,
                onReflowFontSizeDelta = readerViewModel::adjustReflowFontSize,
                onToggleBookmark = readerViewModel::toggleBookmarkCurrentPage,
                onAddBookmark = readerViewModel::addBookmarkWithLabel,
                onDeleteBookmark = readerViewModel::deleteBookmark,
                onToggleFavorite = readerViewModel::toggleFavorite,
                onSearchQueryChange = readerViewModel::updateSearchQuery,
                onExecuteSearch = readerViewModel::executeSearch,
                onPrevMatch = readerViewModel::jumpToPreviousMatch,
                onNextMatch = readerViewModel::jumpToNextMatch,
                onSelectMatch = readerViewModel::jumpToMatch,
                onToggleTts = readerViewModel::startOrToggleTts,
                onTtsSkipPage = readerViewModel::ttsSkipPage,
                onTtsSpeedChange = { readerViewModel.ttsController.setSpeechRate(it) },
                onTtsClose = { readerViewModel.ttsController.hideAndStop() },
                onSaveForms = readerViewModel::saveFormFields,
                onConsumeMessage = readerViewModel::consumeMessage
            )
        }

        composable(
            route = AppRoute.Editor.route,
            arguments = listOf(
                navArgument("documentId") { type = NavType.LongType },
                navArgument("pageIndex") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val docId = backStackEntry.arguments?.getLong("documentId") ?: return@composable
            val pageIndex = backStackEntry.arguments?.getInt("pageIndex") ?: 0
            val editorViewModel: EditorViewModel = viewModel(
                key = "editor_${docId}_$pageIndex",
                factory = viewModelFactory {
                    EditorViewModel(
                        documentId = docId,
                        initialPage = pageIndex,
                        documentRepository = container.documentRepository,
                        bitmapCache = container.pdfBitmapCache
                    )
                }
            )
            val uiState by editorViewModel.uiState.collectAsState()
            val ctx = LocalContext.current
            EditorScreen(
                uiState = uiState,
                renderPage = editorViewModel::renderPage,
                getAspectRatio = editorViewModel::getAspectRatio,
                onBack = { navController.popBackStack() },
                onOpenSignatureStudio = { navController.navigate(AppRoute.SignatureStudio.route) },
                onSelectTool = editorViewModel::setTool,
                onColorChange = editorViewModel::setColor,
                onStrokeWidthChange = editorViewModel::setStrokeWidth,
                onGoToPage = editorViewModel::goToPage,
                onSelectAnnotation = editorViewModel::selectAnnotation,
                onAddAnnotation = editorViewModel::addAnnotation,
                onUpdateAnnotation = editorViewModel::updateAnnotation,
                onDeleteAnnotation = editorViewModel::deleteAnnotation,
                onUndo = editorViewModel::undo,
                onRedo = editorViewModel::redo,
                onInsertImage = { uri -> editorViewModel.insertImageFromUri(ctx, uri) },
                onPlaceSignature = editorViewModel::placeSignature,
                onFlattenAll = editorViewModel::flattenAll,
                onConsumeMessage = editorViewModel::consumeMessage
            )
        }

        composable(AppRoute.SignatureStudio.route) {
            SignatureStudioScreen(
                documentRepository = container.documentRepository,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.ToolsHub.route) {
            ToolsHubScreen(
                onBack = { navController.popBackStack() },
                onOpenOrganizer = { navController.navigate(AppRoute.Organizer.create(0L)) },
                onOpenMerge = { navController.navigate(AppRoute.MergeSplit.create(false)) },
                onOpenSplit = { navController.navigate(AppRoute.MergeSplit.create(true)) },
                onOpenCompress = { navController.navigate(AppRoute.Compress.route) },
                onOpenConvert = { navController.navigate(AppRoute.Convert.route) },
                onOpenWatermark = { navController.navigate(AppRoute.Watermark.route) },
                onOpenSecurity = { navController.navigate(AppRoute.Security.route) },
                onOpenOcr = { navController.navigate(AppRoute.Ocr.route) },
                onOpenScanner = { navController.navigate(AppRoute.Scanner.route) },
                onOpenSignatureStudio = { navController.navigate(AppRoute.SignatureStudio.route) }
            )
        }

        composable(
            route = AppRoute.Organizer.route,
            arguments = listOf(navArgument("documentId") { type = NavType.LongType })
        ) { backStackEntry ->
            val docId = backStackEntry.arguments?.getLong("documentId") ?: 0L
            PageOrganizerScreen(
                initialDocumentId = if (docId > 0L) docId else null,
                documentRepository = container.documentRepository,
                bitmapCache = container.pdfBitmapCache,
                onSavedOpenReader = { newDocId ->
                    navController.navigate(AppRoute.Reader.create(newDocId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = AppRoute.MergeSplit.route,
            arguments = listOf(navArgument("startSplit") { type = NavType.BoolType })
        ) { backStackEntry ->
            val startSplit = backStackEntry.arguments?.getBoolean("startSplit") ?: false
            MergeSplitScreen(
                startOnSplit = startSplit,
                documentRepository = container.documentRepository,
                adManager = container.adManager,
                onOpenReader = { newDocId ->
                    navController.navigate(AppRoute.Reader.create(newDocId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.Compress.route) {
            CompressScreen(
                defaultLevel = preferences.defaultCompression,
                documentRepository = container.documentRepository,
                adManager = container.adManager,
                onOpenReader = { newDocId ->
                    navController.navigate(AppRoute.Reader.create(newDocId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.Convert.route) {
            ConvertScreen(
                documentRepository = container.documentRepository,
                adManager = container.adManager,
                onOpenReader = { newDocId ->
                    navController.navigate(AppRoute.Reader.create(newDocId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.Watermark.route) {
            WatermarkStampScreen(
                documentRepository = container.documentRepository,
                onOpenReader = { newDocId ->
                    navController.navigate(AppRoute.Reader.create(newDocId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.Security.route) {
            SecurityScreen(
                documentRepository = container.documentRepository,
                onOpenReader = { newDocId ->
                    navController.navigate(AppRoute.Reader.create(newDocId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.Ocr.route) {
            OcrScreen(
                documentRepository = container.documentRepository,
                onOpenReader = { newDocId ->
                    navController.navigate(AppRoute.Reader.create(newDocId)) {
                        popUpTo(AppRoute.Home.route)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoute.Settings.route) {
            SettingsScreen(
                preferences = preferences,
                onBack = { navController.popBackStack() },
                onThemeModeChange = { mode ->
                    scope.launch { container.preferencesRepository.setThemeMode(mode) }
                },
                onDynamicColorChange = { enabled ->
                    scope.launch { container.preferencesRepository.setDynamicColor(enabled) }
                },
                onDefaultViewModeChange = { mode ->
                    scope.launch { container.preferencesRepository.setDefaultViewMode(mode) }
                },
                onDefaultTintChange = { tint ->
                    scope.launch { container.preferencesRepository.setDefaultReadingTint(tint) }
                },
                onKeepScreenOnChange = { keep ->
                    scope.launch { container.preferencesRepository.setKeepScreenOn(keep) }
                },
                onDefaultCompressionChange = { level ->
                    scope.launch { container.preferencesRepository.setDefaultCompression(level) }
                },
                onAppLockChange = { enabled, timeoutMs ->
                    scope.launch { container.preferencesRepository.setAppLock(enabled, timeoutMs) }
                },
                onClearCaches = {
                    val thumbs = container.storageManager.clearThumbnailsCache()
                    var stagingFreed = 0L
                    container.scannerSessionHolder.stagingDir.listFiles()?.forEach { f ->
                        stagingFreed += f.length()
                        f.delete()
                    }
                    container.pdfBitmapCache.clear()
                    thumbs + stagingFreed
                }
            )
        }
    }
}
