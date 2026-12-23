package com.perfectpdf.app.feature.reader

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DynamicForm
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.perfectpdf.app.core.data.datastore.DefaultViewMode
import com.perfectpdf.app.core.data.datastore.ReadingTintMode
import com.perfectpdf.app.core.data.files.FileProviderHelper
import com.perfectpdf.app.core.data.files.PdfPrintHelper
import com.perfectpdf.app.core.pdf.ReadingColorFilters
import com.perfectpdf.app.core.pdf.TtsUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File
import kotlin.math.roundToInt

/**
 * Clamps pan offset smoothly based on current zoom scale so zoomed pages never drift off-screen.
 */
object ZoomMath {
    fun clampOffset(offset: Offset, scale: Float, maxDimensionPx: Float = 1600f): Offset {
        if (scale <= 1.01f) return Offset.Zero
        val maxPan = (scale - 1f) * maxDimensionPx * 0.5f
        return Offset(
            x = offset.x.coerceIn(-maxPan, maxPan),
            y = offset.y.coerceIn(-maxPan, maxPan)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    uiState: ReaderUiState,
    ttsState: TtsUiState,
    jumpToPageEvent: Int?,
    renderPage: suspend (pageIndex: Int, targetWidthPx: Int, isThumbnail: Boolean) -> Bitmap?,
    getAspectRatio: (pageIndex: Int) -> Float,
    onBack: () -> Unit,
    onOpenEditor: (Int) -> Unit,
    onOpenOrganizer: () -> Unit,
    onPageVisible: (Int) -> Unit,
    onGoToPage: (Int) -> Unit,
    onConsumeJumpEvent: () -> Unit,
    onToggleChrome: () -> Unit,
    onOpenSheet: (ReaderSheet) -> Unit,
    onCloseSheet: () -> Unit,
    onViewModeChange: (DefaultViewMode) -> Unit,
    onTintModeChange: (ReadingTintMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onBrightnessChange: (Float?) -> Unit,
    onReflowFontSizeDelta: (Float) -> Unit,
    onToggleBookmark: () -> Unit,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (com.perfectpdf.app.core.data.db.entity.BookmarkEntity) -> Unit,
    onToggleFavorite: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onExecuteSearch: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onSelectMatch: (Int) -> Unit,
    onToggleTts: () -> Unit,
    onTtsSkipPage: (Int) -> Unit,
    onTtsSpeedChange: (Float) -> Unit,
    onTtsClose: () -> Unit,
    onSaveForms: (Map<String, String>) -> Unit,
    onConsumeMessage: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }
    var overflowOpen by remember { mutableStateOf(false) }

    val screenWidthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.roundToPx().coerceIn(720, 1600)
    }

    // Apply keep-screen-on & optional brightness override cleanly
    DisposableEffect(activity, uiState.keepScreenOn, uiState.brightnessOverride) {
        val window = activity?.window
        if (window != null) {
            if (uiState.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val attrs = window.attributes
            attrs.screenBrightness = uiState.brightnessOverride ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = attrs
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = window.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attrs
            }
        }
    }

    LaunchedEffect(uiState.userMessage) {
        val msg = uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeMessage()
    }

    val canvasBackground = when (uiState.tintMode) {
        ReadingTintMode.ORIGINAL -> MaterialTheme.colorScheme.background
        ReadingTintMode.NIGHT -> Color(0xFF0E1012)
        ReadingTintMode.SEPIA -> Color(0xFF2B251C)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = canvasBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                uiState.isEncrypted -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Password-protected PDF", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "This document is encrypted. Unlock support arrives in Milestone 5.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                uiState.errorMessage != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = uiState.errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }

                uiState.pageCount > 0 -> {
                    ReaderViewport(
                        uiState = uiState,
                        screenWidthPx = screenWidthPx,
                        jumpToPageEvent = jumpToPageEvent,
                        renderPage = renderPage,
                        getAspectRatio = getAspectRatio,
                        onPageVisible = onPageVisible,
                        onConsumeJumpEvent = onConsumeJumpEvent,
                        onToggleChrome = onToggleChrome
                    )
                }
            }

            // Floating Top App Bar
            AnimatedVisibility(
                visible = uiState.chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = uiState.document?.displayName ?: "Document",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (uiState.pageCount > 0) {
                                Text(
                                    text = "Page ${uiState.currentPage + 1} of ${uiState.pageCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { onOpenEditor(uiState.currentPage) },
                            enabled = uiState.pageCount > 0
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit & annotate")
                        }
                        IconButton(onClick = onToggleBookmark, enabled = uiState.pageCount > 0) {
                            Icon(
                                imageVector = if (uiState.isCurrentPageBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Toggle bookmark",
                                tint = if (uiState.isCurrentPageBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { onOpenSheet(ReaderSheet.SEARCH) }, enabled = uiState.pageCount > 0) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = onToggleTts, enabled = uiState.pageCount > 0) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = "Read aloud",
                                tint = if (ttsState.isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box {
                            IconButton(onClick = { overflowOpen = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                                val doc = uiState.document
                                if (doc != null) {
                                    DropdownMenuItem(
                                        text = { Text(if (doc.isFavorite) "Remove favorite" else "Add to favorites") },
                                        leadingIcon = {
                                            Icon(
                                                if (doc.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            overflowOpen = false
                                            onToggleFavorite()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Organize pages") },
                                        leadingIcon = { Icon(Icons.Rounded.DashboardCustomize, contentDescription = null) },
                                        onClick = {
                                            overflowOpen = false
                                            onOpenOrganizer()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share PDF") },
                                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                        onClick = {
                                            overflowOpen = false
                                            FileProviderHelper.sharePdfs(context, listOf(File(doc.localPath) to doc.displayName))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Print") },
                                        leadingIcon = { Icon(Icons.Rounded.Print, contentDescription = null) },
                                        onClick = {
                                            overflowOpen = false
                                            PdfPrintHelper.printPdf(context, File(doc.localPath), doc.displayName)
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }

            // Bottom area: TTS bar + Interactive Scrubber & Tool Bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                AnimatedVisibility(visible = ttsState.isVisible, enter = fadeIn(), exit = fadeOut()) {
                    TtsPlaybackBar(
                        state = ttsState,
                        onPlayPause = onToggleTts,
                        onPrevPage = { onTtsSkipPage(-1) },
                        onNextPage = { onTtsSkipPage(1) },
                        onSpeedChange = onTtsSpeedChange,
                        onClose = onTtsClose
                    )
                }

                AnimatedVisibility(
                    visible = uiState.chromeVisible && uiState.pageCount > 0,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            if (uiState.pageCount > 1) {
                                var sliderPos by remember(uiState.currentPage) {
                                    mutableFloatStateOf(uiState.currentPage.toFloat())
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${sliderPos.roundToInt() + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(34.dp)
                                    )
                                    Slider(
                                        value = sliderPos,
                                        onValueChange = { sliderPos = it },
                                        onValueChangeFinished = { onGoToPage(sliderPos.roundToInt()) },
                                        valueRange = 0f..(uiState.pageCount - 1).toFloat(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${uiState.pageCount}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(34.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { onOpenSheet(ReaderSheet.THUMBNAILS) }) {
                                    Icon(Icons.Rounded.GridView, contentDescription = "Thumbnails")
                                }
                                IconButton(onClick = { onOpenSheet(ReaderSheet.OUTLINE) }) {
                                    Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Contents")
                                }
                                IconButton(onClick = { onOpenSheet(ReaderSheet.BOOKMARKS) }) {
                                    Icon(Icons.Rounded.Bookmarks, contentDescription = "Bookmarks")
                                }
                                IconButton(onClick = { onOpenSheet(ReaderSheet.FORMS) }) {
                                    if (uiState.formFields.isNotEmpty()) {
                                        BadgedBox(
                                            badge = { Badge { Text("${uiState.formFields.size}") } }
                                        ) {
                                            Icon(Icons.Rounded.DynamicForm, contentDescription = "Forms")
                                        }
                                    } else {
                                        Icon(Icons.Rounded.DynamicForm, contentDescription = "Forms")
                                    }
                                }
                                IconButton(onClick = { onOpenSheet(ReaderSheet.DISPLAY) }) {
                                    Icon(Icons.Rounded.Tune, contentDescription = "Display options")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Contextual Modal Sheets
    when (uiState.activeSheet) {
        ReaderSheet.NONE -> Unit
        ReaderSheet.THUMBNAILS -> ThumbnailsSheet(
            pageCount = uiState.pageCount,
            currentPage = uiState.currentPage,
            rendererRevision = uiState.rendererRevision,
            tintMode = uiState.tintMode,
            renderThumbnail = { pageIdx -> renderPage(pageIdx, 260, true) },
            onSelectPage = { pageIdx ->
                onGoToPage(pageIdx)
                onCloseSheet()
            },
            onDismiss = onCloseSheet
        )
        ReaderSheet.OUTLINE -> OutlineSheet(
            entries = uiState.outline,
            onSelectEntry = { entry ->
                onGoToPage(entry.pageIndex)
                onCloseSheet()
            },
            onDismiss = onCloseSheet
        )
        ReaderSheet.BOOKMARKS -> BookmarksSheet(
            currentPage = uiState.currentPage,
            bookmarks = uiState.bookmarks,
            onAddBookmark = onAddBookmark,
            onJumpToPage = { pageIdx ->
                onGoToPage(pageIdx)
                onCloseSheet()
            },
            onDeleteBookmark = onDeleteBookmark,
            onDismiss = onCloseSheet
        )
        ReaderSheet.SEARCH -> SearchSheet(
            query = uiState.searchQuery,
            isSearching = uiState.isSearching,
            matches = uiState.searchMatches,
            activeMatchIndex = uiState.activeMatchIndex,
            onQueryChange = onSearchQueryChange,
            onExecuteSearch = onExecuteSearch,
            onPrevMatch = onPrevMatch,
            onNextMatch = onNextMatch,
            onSelectMatch = { idx ->
                onSelectMatch(idx)
                onCloseSheet()
            },
            onDismiss = onCloseSheet
        )
        ReaderSheet.DISPLAY -> DisplayOptionsSheet(
            viewMode = uiState.viewMode,
            tintMode = uiState.tintMode,
            keepScreenOn = uiState.keepScreenOn,
            brightnessOverride = uiState.brightnessOverride,
            reflowFontSizeSp = uiState.reflowFontSizeSp,
            onViewModeChange = onViewModeChange,
            onTintModeChange = onTintModeChange,
            onKeepScreenOnChange = onKeepScreenOnChange,
            onBrightnessChange = onBrightnessChange,
            onReflowFontSizeDelta = onReflowFontSizeDelta,
            onDismiss = onCloseSheet
        )
        ReaderSheet.FORMS -> FormsSheet(
            fields = uiState.formFields,
            isLoading = uiState.isFormsLoading,
            onSave = onSaveForms,
            onDismiss = onCloseSheet
        )
    }
}

@Composable
private fun ReaderViewport(
    uiState: ReaderUiState,
    screenWidthPx: Int,
    jumpToPageEvent: Int?,
    renderPage: suspend (pageIndex: Int, targetWidthPx: Int, isThumbnail: Boolean) -> Bitmap?,
    getAspectRatio: (pageIndex: Int) -> Float,
    onPageVisible: (Int) -> Unit,
    onConsumeJumpEvent: () -> Unit,
    onToggleChrome: () -> Unit
) {
    val colorFilter: ColorFilter? = ReadingColorFilters.colorFilterFor(uiState.tintMode)

    if (uiState.viewMode == DefaultViewMode.REFLOW) {
        ReflowReadingSurface(
            pageIndex = uiState.currentPage,
            pageCount = uiState.pageCount,
            text = uiState.reflowPageText,
            isLoading = uiState.isReflowLoading,
            fontSizeSp = uiState.reflowFontSizeSp,
            tintMode = uiState.tintMode,
            onToggleChrome = onToggleChrome
        )
        return
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val zoomModifier = Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { onToggleChrome() },
                onDoubleTap = {
                    if (scale > 1.2f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        scale = 2.4f
                    }
                }
            )
        }
        .pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
                if (zoom != 1f || scale > 1.01f) {
                    val newScale = (scale * zoom).coerceIn(1f, 4f)
                    val newOffset = if (newScale <= 1.01f) {
                        Offset.Zero
                    } else {
                        ZoomMath.clampOffset(offset + pan, newScale)
                    }
                    scale = newScale
                    offset = newOffset
                }
            }
        }

    val graphicsModifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x
            translationY = offset.y
        }

    Box(modifier = zoomModifier) {
        when (uiState.viewMode) {
            DefaultViewMode.VERTICAL -> {
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = uiState.currentPage)
                LaunchedEffect(jumpToPageEvent) {
                    val target = jumpToPageEvent ?: return@LaunchedEffect
                    listState.scrollToItem(target)
                    onConsumeJumpEvent()
                }
                LaunchedEffect(listState) {
                    snapshotFlow { listState.firstVisibleItemIndex }
                        .distinctUntilChanged()
                        .collect { onPageVisible(it) }
                }
                LazyColumn(
                    state = listState,
                    userScrollEnabled = scale <= 1.05f,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = graphicsModifier
                ) {
                    items(count = uiState.pageCount, key = { it }) { pageIdx ->
                        PdfRenderedPageItem(
                            pageIndex = pageIdx,
                            revision = uiState.rendererRevision,
                            targetWidthPx = screenWidthPx,
                            aspectRatio = getAspectRatio(pageIdx),
                            colorFilter = colorFilter,
                            renderPage = renderPage,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            DefaultViewMode.HORIZONTAL -> {
                val rowState = rememberLazyListState(initialFirstVisibleItemIndex = uiState.currentPage)
                LaunchedEffect(jumpToPageEvent) {
                    val target = jumpToPageEvent ?: return@LaunchedEffect
                    rowState.scrollToItem(target)
                    onConsumeJumpEvent()
                }
                LaunchedEffect(rowState) {
                    snapshotFlow { rowState.firstVisibleItemIndex }
                        .distinctUntilChanged()
                        .collect { onPageVisible(it) }
                }
                LazyRow(
                    state = rowState,
                    userScrollEnabled = scale <= 1.05f,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = graphicsModifier
                ) {
                    items(count = uiState.pageCount, key = { it }) { pageIdx ->
                        PdfRenderedPageItem(
                            pageIndex = pageIdx,
                            revision = uiState.rendererRevision,
                            targetWidthPx = screenWidthPx,
                            aspectRatio = getAspectRatio(pageIdx),
                            colorFilter = colorFilter,
                            renderPage = renderPage,
                            modifier = Modifier
                                .fillParentMaxWidth(0.94f)
                                .fillMaxHeight()
                        )
                    }
                }
            }

            DefaultViewMode.SINGLE_PAGE -> {
                val pagerState = rememberPagerState(
                    initialPage = uiState.currentPage,
                    pageCount = { uiState.pageCount }
                )
                LaunchedEffect(jumpToPageEvent) {
                    val target = jumpToPageEvent ?: return@LaunchedEffect
                    pagerState.scrollToPage(target)
                    onConsumeJumpEvent()
                }
                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.currentPage }
                        .distinctUntilChanged()
                        .collect { onPageVisible(it) }
                }
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = scale <= 1.05f,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                    modifier = graphicsModifier
                ) { pageIdx ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        PdfRenderedPageItem(
                            pageIndex = pageIdx,
                            revision = uiState.rendererRevision,
                            targetWidthPx = screenWidthPx,
                            aspectRatio = getAspectRatio(pageIdx),
                            colorFilter = colorFilter,
                            renderPage = renderPage,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            DefaultViewMode.REFLOW -> Unit
        }
    }
}

@Composable
private fun PdfRenderedPageItem(
    pageIndex: Int,
    revision: Int,
    targetWidthPx: Int,
    aspectRatio: Float,
    colorFilter: ColorFilter?,
    renderPage: suspend (pageIndex: Int, targetWidthPx: Int, isThumbnail: Boolean) -> Bitmap?,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, pageIndex, revision, targetWidthPx) {
        value = renderPage(pageIndex, targetWidthPx, false)
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f / aspectRatio.coerceIn(0.4f, 2.5f))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun ReflowReadingSurface(
    pageIndex: Int,
    pageCount: Int,
    text: String,
    isLoading: Boolean,
    fontSizeSp: Float,
    tintMode: ReadingTintMode,
    onToggleChrome: () -> Unit
) {
    val bgColor = when (tintMode) {
        ReadingTintMode.ORIGINAL -> MaterialTheme.colorScheme.background
        ReadingTintMode.NIGHT -> Color(0xFF111315)
        ReadingTintMode.SEPIA -> Color(0xFFF4ECD8)
    }
    val textColor = when (tintMode) {
        ReadingTintMode.ORIGINAL -> MaterialTheme.colorScheme.onBackground
        ReadingTintMode.NIGHT -> Color(0xFFE3E6EA)
        ReadingTintMode.SEPIA -> Color(0xFF3E3426)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggleChrome() })
            }
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 76.dp)
            ) {
                Text(
                    text = "Page ${pageIndex + 1} of $pageCount • Reflow",
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor.copy(alpha = 0.6f)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = text.ifBlank { "No selectable text found on this page. Use OCR on scanned documents." },
                    color = textColor,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.55f).sp
                )
            }
        }
    }
}

@Composable
private fun TtsPlaybackBar(
    state: TtsUiState,
    onPlayPause: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onClose: () -> Unit
) {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onPrevPage) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous page")
                }
                IconButton(onClick = onPlayPause) {
                    Icon(
                        imageVector = if (state.isSpeaking) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isSpeaking) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onNextPage) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next page")
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = state.statusMessage ?: "Reading p.${state.currentPageIndex + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close read aloud")
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                speeds.forEach { spd ->
                    val active = state.speechRate == spd
                    TextButton(
                        onClick = { onSpeedChange(spd) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "${spd}x",
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}
