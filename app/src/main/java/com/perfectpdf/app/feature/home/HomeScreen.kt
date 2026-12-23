package com.perfectpdf.app.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.R
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.data.datastore.LibrarySortOrder
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.db.entity.FolderEntity
import com.perfectpdf.app.core.data.files.FileProviderHelper
import com.perfectpdf.app.core.data.files.PdfPrintHelper
import com.perfectpdf.app.core.monetization.AdManager
import com.perfectpdf.app.core.ui.components.PdfThumbnailImage
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    adManager: AdManager,
    onOpenDocument: (DocumentEntity) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectTab: (LibraryTab) -> Unit,
    onOpenFolder: (FolderEntity) -> Unit,
    onCloseFolder: () -> Unit,
    onSetSearchActive: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOrderChange: (LibrarySortOrder) -> Unit,
    onToggleGridView: () -> Unit,
    onToggleSelectDocument: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onImportPdf: (android.net.Uri) -> Unit,
    onCreatePdfFromImages: (List<android.net.Uri>) -> Unit,
    onToggleFavorite: (DocumentEntity) -> Unit,
    onRenameDocument: (Long, String) -> Unit,
    onDeleteDocuments: (List<Long>) -> Unit,
    onMoveDocuments: (List<Long>, Long?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (FolderEntity) -> Unit,
    onConsumeMessage: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var fabExpanded by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var moveTargets by remember { mutableStateOf<List<Long>?>(null) }
    var deleteTargets by remember { mutableStateOf<List<Long>?>(null) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportPdf(uri)
        }
    }

    val pickImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onCreatePdfFromImages(uris)
        }
    }

    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onConsumeMessage()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            when {
                uiState.isSelectionMode -> {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        navigationIcon = {
                            IconButton(onClick = onClearSelection) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                            }
                        },
                        title = { Text("${uiState.selectedDocIds.size} selected") },
                        actions = {
                            IconButton(onClick = onSelectAll) {
                                Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                            }
                            if (uiState.selectedDocIds.size == 1) {
                                val doc = uiState.documents.firstOrNull { it.id in uiState.selectedDocIds }
                                IconButton(
                                    onClick = { renameTarget = doc },
                                    enabled = doc != null
                                ) {
                                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename")
                                }
                            }
                            IconButton(onClick = { moveTargets = uiState.selectedDocIds.toList() }) {
                                Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = "Move to folder")
                            }
                            IconButton(
                                onClick = {
                                    val files = uiState.documents
                                        .filter { it.id in uiState.selectedDocIds }
                                        .map { File(it.localPath) to it.displayName }
                                    FileProviderHelper.sharePdfs(context, files)
                                }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share")
                            }
                            IconButton(onClick = { deleteTargets = uiState.selectedDocIds.toList() }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    )
                }

                uiState.isSearchActive -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onSetSearchActive(false) }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close search")
                            }
                            TextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text("Search filenames & OCR text…") },
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear query")
                                }
                            }
                        }
                    }
                }

                else -> {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        navigationIcon = {
                            if (uiState.selectedFolder != null) {
                                IconButton(onClick = onCloseFolder) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to folders")
                                }
                            }
                        },
                        title = {
                            Text(
                                text = uiState.selectedFolder?.name ?: stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        },
                        actions = {
                            IconButton(onClick = { onSetSearchActive(true) }) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search")
                            }
                            Box {
                                IconButton(onClick = { showSortMenu = true }) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    SortMenuItem("Newest first", uiState.sortOrder == LibrarySortOrder.DATE_DESC) {
                                        onSortOrderChange(LibrarySortOrder.DATE_DESC); showSortMenu = false
                                    }
                                    SortMenuItem("Oldest first", uiState.sortOrder == LibrarySortOrder.DATE_ASC) {
                                        onSortOrderChange(LibrarySortOrder.DATE_ASC); showSortMenu = false
                                    }
                                    SortMenuItem("Name (A–Z)", uiState.sortOrder == LibrarySortOrder.NAME_ASC) {
                                        onSortOrderChange(LibrarySortOrder.NAME_ASC); showSortMenu = false
                                    }
                                    SortMenuItem("Name (Z–A)", uiState.sortOrder == LibrarySortOrder.NAME_DESC) {
                                        onSortOrderChange(LibrarySortOrder.NAME_DESC); showSortMenu = false
                                    }
                                    SortMenuItem("Largest first", uiState.sortOrder == LibrarySortOrder.SIZE_DESC) {
                                        onSortOrderChange(LibrarySortOrder.SIZE_DESC); showSortMenu = false
                                    }
                                }
                            }
                            IconButton(onClick = onToggleGridView) {
                                Icon(
                                    imageVector = if (uiState.isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                    contentDescription = if (uiState.isGridView) "List view" else "Grid view"
                                )
                            }
                            IconButton(onClick = onOpenTools) {
                                Icon(Icons.Rounded.Build, contentDescription = "PDF Tools")
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                            }
                        }
                    )
                }
            }
        },
        floatingActionButton = {
            if (!uiState.isSelectionMode) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedVisibility(
                        visible = fabExpanded,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (uiState.selectedTab == LibraryTab.FOLDERS && uiState.selectedFolder == null) {
                                QuickActionRow(
                                    label = "New Folder",
                                    icon = Icons.Rounded.CreateNewFolder,
                                    onClick = {
                                        fabExpanded = false
                                        showCreateFolderDialog = true
                                    }
                                )
                            }
                            QuickActionRow(
                                label = "Image to PDF",
                                icon = Icons.Rounded.Image,
                                onClick = {
                                    fabExpanded = false
                                    pickImagesLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            QuickActionRow(
                                label = "Import PDF",
                                icon = Icons.Rounded.FileOpen,
                                onClick = {
                                    fabExpanded = false
                                    importPdfLauncher.launch(arrayOf("application/pdf"))
                                }
                            )
                            QuickActionRow(
                                label = "Scan Document",
                                icon = Icons.Rounded.DocumentScanner,
                                onClick = {
                                    fabExpanded = false
                                    onOpenScanner()
                                }
                            )
                        }
                    }

                    FloatingActionButton(
                        onClick = { fabExpanded = !fabExpanded },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(
                            imageVector = if (fabExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = if (fabExpanded) "Close actions" else "Add document"
                        )
                    }
                }
            }
        },
        bottomBar = {
            // Ad banner slot lives strictly at the bottom of Home/Library.
            // With NoOpAdManager in Phases 1 & 2 this renders 0.dp (zero empty gap).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                adManager.BannerAdSlot(modifier = Modifier.fillMaxWidth())
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!uiState.isSearchActive && uiState.selectedFolder == null) {
                PrimaryTabRow(
                    selectedTabIndex = uiState.selectedTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.background,
                    divider = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                ) {
                    LibraryTab.entries.forEach { tab ->
                        Tab(
                            selected = uiState.selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            text = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            if (uiState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            val showingFoldersRoot =
                uiState.selectedTab == LibraryTab.FOLDERS &&
                    uiState.selectedFolder == null &&
                    uiState.searchQuery.isBlank()

            if (showingFoldersRoot) {
                FoldersList(
                    folders = uiState.folders,
                    folderCounts = uiState.folderDocCounts,
                    onOpenFolder = onOpenFolder,
                    onCreateFolder = { showCreateFolderDialog = true },
                    onDeleteFolder = onDeleteFolder
                )
            } else if (uiState.documents.isEmpty()) {
                EmptyLibraryState(
                    tab = uiState.selectedTab,
                    isSearching = uiState.searchQuery.isNotBlank(),
                    onImportClick = { importPdfLauncher.launch(arrayOf("application/pdf")) }
                )
            } else if (uiState.isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.documents, key = { it.id }) { doc ->
                        val selected = doc.id in uiState.selectedDocIds
                        DocumentGridCard(
                            document = doc,
                            isSelected = selected,
                            onClick = {
                                if (uiState.isSelectionMode) onToggleSelectDocument(doc.id) else onOpenDocument(doc)
                            },
                            onLongClick = { onToggleSelectDocument(doc.id) },
                            onToggleFavorite = { onToggleFavorite(doc) },
                            onRename = { renameTarget = doc },
                            onMove = { moveTargets = listOf(doc.id) },
                            onShare = { FileProviderHelper.sharePdfs(context, listOf(File(doc.localPath) to doc.displayName)) },
                            onPrint = { PdfPrintHelper.printPdf(context, File(doc.localPath), doc.displayName) },
                            onDelete = { deleteTargets = listOf(doc.id) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.documents, key = { it.id }) { doc ->
                        val selected = doc.id in uiState.selectedDocIds
                        DocumentListRow(
                            document = doc,
                            isSelected = selected,
                            onClick = {
                                if (uiState.isSelectionMode) onToggleSelectDocument(doc.id) else onOpenDocument(doc)
                            },
                            onLongClick = { onToggleSelectDocument(doc.id) },
                            onToggleFavorite = { onToggleFavorite(doc) },
                            onRename = { renameTarget = doc },
                            onMove = { moveTargets = listOf(doc.id) },
                            onShare = { FileProviderHelper.sharePdfs(context, listOf(File(doc.localPath) to doc.displayName)) },
                            onPrint = { PdfPrintHelper.printPdf(context, File(doc.localPath), doc.displayName) },
                            onDelete = { deleteTargets = listOf(doc.id) }
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        RenameDocumentDialog(
            initialName = target.displayName,
            onConfirm = { newName ->
                onRenameDocument(target.id, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onConfirm = { name ->
                onCreateFolder(name)
                showCreateFolderDialog = false
            },
            onDismiss = { showCreateFolderDialog = false }
        )
    }

    moveTargets?.let { ids ->
        MoveToFolderDialog(
            folders = uiState.folders,
            onSelectFolder = { folderId ->
                onMoveDocuments(ids, folderId)
                moveTargets = null
            },
            onDismiss = { moveTargets = null }
        )
    }

    deleteTargets?.let { ids ->
        ConfirmDeleteDialog(
            count = ids.size,
            onConfirm = {
                onDeleteDocuments(ids)
                deleteTargets = null
            },
            onDismiss = { deleteTargets = null }
        )
    }
}

@Composable
private fun QuickActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Icon(icon, contentDescription = label)
        }
    }
}

@Composable
private fun SortMenuItem(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        },
        onClick = onClick
    )
}

@Composable
private fun FoldersList(
    folders: List<FolderEntity>,
    folderCounts: Map<Long, Int>,
    onOpenFolder: (FolderEntity) -> Unit,
    onCreateFolder: () -> Unit,
    onDeleteFolder: (FolderEntity) -> Unit
) {
    if (folders.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("No folders yet", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Organize PDFs offline into clean local folders.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            ExtendedFloatingActionButton(
                onClick = onCreateFolder,
                icon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                text = { Text("Create folder") }
            )
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(folders, key = { it.id }) { folder ->
                var menuOpen by remember { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .combinedClickable(onClick = { onOpenFolder(folder) })
                        ) {
                            Text(
                                text = folder.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val count = folderCounts[folder.id] ?: 0
                            Text(
                                text = if (count == 1) "1 file" else "$count files",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Folder options")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Delete folder", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        onDeleteFolder(folder)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentGridCard(
    document: DocumentEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.82f)
            ) {
                PdfThumbnailImage(
                    thumbnailPath = document.thumbnailPath,
                    isEncrypted = document.isEncrypted,
                    contentDescription = document.displayName,
                    modifier = Modifier.fillMaxSize()
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(24.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (document.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Toggle favorite",
                        tint = if (document.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildMetaSubtitle(document),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DocumentOverflowMenu(
                        expanded = menuOpen,
                        onDismiss = { menuOpen = false },
                        onRename = { menuOpen = false; onRename() },
                        onMove = { menuOpen = false; onMove() },
                        onShare = { menuOpen = false; onShare() },
                        onPrint = { menuOpen = false; onPrint() },
                        onDelete = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentListRow(
    document: DocumentEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PdfThumbnailImage(
                thumbnailPath = document.thumbnailPath,
                isEncrypted = document.isEncrypted,
                contentDescription = document.displayName,
                modifier = Modifier
                    .size(width = 48.dp, height = 62.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${buildMetaSubtitle(document)} • ${FileFormatters.formatDate(document.updatedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (document.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (document.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
                DocumentOverflowMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    onRename = { menuOpen = false; onRename() },
                    onMove = { menuOpen = false; onMove() },
                    onShare = { menuOpen = false; onShare() },
                    onPrint = { menuOpen = false; onPrint() },
                    onDelete = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun DocumentOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
            onClick = onRename
        )
        DropdownMenuItem(
            text = { Text("Move to folder") },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null) },
            onClick = onMove
        )
        DropdownMenuItem(
            text = { Text("Share") },
            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
            onClick = onShare
        )
        DropdownMenuItem(
            text = { Text("Print") },
            leadingIcon = { Icon(Icons.Rounded.Print, contentDescription = null) },
            onClick = onPrint
        )
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            },
            onClick = onDelete
        )
    }
}

@Composable
private fun EmptyLibraryState(
    tab: LibraryTab,
    isSearching: Boolean,
    onImportClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSearching) Icons.Rounded.Search else Icons.Rounded.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        val title = when {
            isSearching -> "No matching PDFs"
            tab == LibraryTab.FAVORITES -> "No favorites yet"
            tab == LibraryTab.RECENT -> "No recent documents"
            else -> "Your offline library is empty"
        }
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        val subtitle = when {
            isSearching -> "Try another filename or indexed OCR keyword."
            tab == LibraryTab.FAVORITES -> "Tap the heart icon on any PDF to pin it here."
            tab == LibraryTab.RECENT -> "Documents you open appear here for quick access."
            else -> "Import a PDF, scan a page, or convert images — 100% on-device."
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!isSearching && tab == LibraryTab.ALL) {
            Spacer(Modifier.height(20.dp))
            ExtendedFloatingActionButton(
                onClick = onImportClick,
                icon = { Icon(Icons.Rounded.FileOpen, contentDescription = null) },
                text = { Text("Import PDF") }
            )
        }
    }
}

private fun buildMetaSubtitle(document: DocumentEntity): String {
    val size = FileFormatters.formatFileSize(document.fileSizeBytes)
    return if (document.isEncrypted) {
        "Locked • $size"
    } else if (document.pageCount > 0) {
        val pageLabel = if (document.pageCount == 1) "1 pg" else "${document.pageCount} pgs"
        "$pageLabel • $size"
    } else {
        size
    }
}
