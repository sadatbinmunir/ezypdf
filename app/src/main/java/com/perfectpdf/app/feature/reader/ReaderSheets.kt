package com.perfectpdf.app.feature.reader

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.perfectpdf.app.core.data.datastore.DefaultViewMode
import com.perfectpdf.app.core.data.datastore.ReadingTintMode
import com.perfectpdf.app.core.data.db.entity.BookmarkEntity
import com.perfectpdf.app.core.pdf.FormFieldKind
import com.perfectpdf.app.core.pdf.PdfFormField
import com.perfectpdf.app.core.pdf.PdfOutlineEntry
import com.perfectpdf.app.core.pdf.PdfSearchMatch
import com.perfectpdf.app.core.pdf.ReadingColorFilters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThumbnailsSheet(
    pageCount: Int,
    currentPage: Int,
    rendererRevision: Int,
    tintMode: ReadingTintMode,
    renderThumbnail: suspend (Int) -> Bitmap?,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorFilter: ColorFilter? = ReadingColorFilters.colorFilterFor(tintMode)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Pages ($pageCount)",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
            ) {
                items(count = pageCount, key = { it }) { pageIdx ->
                    val bmp by produceState<Bitmap?>(initialValue = null, pageIdx, rendererRevision) {
                        value = renderThumbnail(pageIdx)
                    }
                    val isCurrent = pageIdx == currentPage
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (isCurrent) 2.dp else 1.dp,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectPage(pageIdx) }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center
                            ) {
                                val ready = bmp
                                if (ready != null && !ready.isRecycled) {
                                    Image(
                                        bitmap = ready.asImageBitmap(),
                                        contentDescription = "Page ${pageIdx + 1}",
                                        contentScale = ContentScale.Crop,
                                        colorFilter = colorFilter,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Text(
                                        text = "${pageIdx + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "${pageIdx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutlineSheet(
    entries: List<PdfOutlineEntry>,
    onSelectEntry: (PdfOutlineEntry) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                text = "Table of Contents",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (entries.isEmpty()) {
                Text(
                    text = "This PDF doesn't contain an outline or table of contents.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 460.dp)) {
                    itemsIndexed(entries) { _, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectEntry(entry) }
                                .padding(
                                    start = (20 + (entry.depth.coerceAtMost(4) * 16)).dp,
                                    end = 20.dp,
                                    top = 12.dp,
                                    bottom = 12.dp
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "${entry.pageIndex + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSheet(
    currentPage: Int,
    bookmarks: List<BookmarkEntity>,
    onAddBookmark: (String) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onDeleteBookmark: (BookmarkEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember(currentPage) { mutableStateOf("Page ${currentPage + 1}") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Bookmarks", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    singleLine = true,
                    label = { Text("Bookmark current page (${currentPage + 1})") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { onAddBookmark(label) }) {
                    Icon(
                        Icons.Rounded.BookmarkAdd,
                        contentDescription = "Save bookmark",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            if (bookmarks.isEmpty()) {
                Text(
                    text = "No bookmarks yet. Save your place above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(bookmarks, key = { it.id }) { bm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToPage(bm.pageIndex) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Page ${bm.pageIndex + 1}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeleteBookmark(bm) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete bookmark", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSheet(
    query: String,
    isSearching: Boolean,
    matches: List<PdfSearchMatch>,
    activeMatchIndex: Int,
    onQueryChange: (String) -> Unit,
    onExecuteSearch: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onSelectMatch: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Search document", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Find text…") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onExecuteSearch() }),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = onExecuteSearch, enabled = query.isNotBlank() && !isSearching) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search")
                }
            }

            if (isSearching) {
                Row(
                    modifier = Modifier.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Scanning pages…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (matches.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activeMatchIndex + 1} of ${matches.size} matches",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row {
                        IconButton(onClick = onPrevMatch) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                        }
                        IconButton(onClick = onNextMatch) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                        }
                    }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(matches) { idx, match ->
                        val isActive = idx == activeMatchIndex
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectMatch(idx) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Page ${match.pageIndex + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = match.snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else if (query.isNotBlank()) {
                Text(
                    text = "Tap the search button to scan document text.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplayOptionsSheet(
    viewMode: DefaultViewMode,
    tintMode: ReadingTintMode,
    keepScreenOn: Boolean,
    brightnessOverride: Float?,
    reflowFontSizeSp: Float,
    onViewModeChange: (DefaultViewMode) -> Unit,
    onTintModeChange: (ReadingTintMode) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onBrightnessChange: (Float?) -> Unit,
    onReflowFontSizeDelta: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Reading & Display", style = MaterialTheme.typography.titleLarge)

            Text("View mode", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = viewMode == DefaultViewMode.VERTICAL,
                    onClick = { onViewModeChange(DefaultViewMode.VERTICAL) },
                    label = { Text("Vertical") }
                )
                FilterChip(
                    selected = viewMode == DefaultViewMode.SINGLE_PAGE,
                    onClick = { onViewModeChange(DefaultViewMode.SINGLE_PAGE) },
                    label = { Text("Single") }
                )
                FilterChip(
                    selected = viewMode == DefaultViewMode.HORIZONTAL,
                    onClick = { onViewModeChange(DefaultViewMode.HORIZONTAL) },
                    label = { Text("Horiz.") }
                )
                FilterChip(
                    selected = viewMode == DefaultViewMode.REFLOW,
                    onClick = { onViewModeChange(DefaultViewMode.REFLOW) },
                    label = { Text("Reflow") }
                )
            }

            if (viewMode == DefaultViewMode.REFLOW) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Reflow text size (${reflowFontSizeSp.toInt()} sp)", style = MaterialTheme.typography.bodyLarge)
                    Row {
                        OutlinedButton(onClick = { onReflowFontSizeDelta(-2f) }) { Text("A−") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { onReflowFontSizeDelta(2f) }) { Text("A+") }
                    }
                }
            }

            Text("Page color", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tintMode == ReadingTintMode.ORIGINAL,
                    onClick = { onTintModeChange(ReadingTintMode.ORIGINAL) },
                    label = { Text("Original") }
                )
                FilterChip(
                    selected = tintMode == ReadingTintMode.NIGHT,
                    onClick = { onTintModeChange(ReadingTintMode.NIGHT) },
                    label = { Text("Night") }
                )
                FilterChip(
                    selected = tintMode == ReadingTintMode.SEPIA,
                    onClick = { onTintModeChange(ReadingTintMode.SEPIA) },
                    label = { Text("Sepia") }
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reader brightness", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (brightnessOverride != null) {
                        TextButton(onClick = { onBrightnessChange(null) }) { Text("Auto") }
                    }
                }
                Slider(
                    value = brightnessOverride ?: 0.5f,
                    onValueChange = { onBrightnessChange(it) },
                    valueRange = 0.05f..1.0f
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Keep screen on", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Prevent display sleep while reading",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = keepScreenOn, onCheckedChange = onKeepScreenOnChange)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormsSheet(
    fields: List<PdfFormField>,
    isLoading: Boolean,
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val editedValues = remember(fields) {
        mutableStateMapOf<String, String>().apply {
            fields.forEach { field ->
                put(
                    field.fullyQualifiedName,
                    if (field.kind == FormFieldKind.CHECKBOX) field.isChecked.toString() else field.value
                )
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Interactive Form Fields", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                fields.isEmpty() -> {
                    Text(
                        text = "No interactive AcroForm fields were detected in this PDF.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(fields, key = { it.fullyQualifiedName }) { field ->
                            val currentVal = editedValues[field.fullyQualifiedName] ?: ""
                            when (field.kind) {
                                FormFieldKind.TEXT -> {
                                    OutlinedTextField(
                                        value = currentVal,
                                        onValueChange = { editedValues[field.fullyQualifiedName] = it },
                                        label = { Text(field.label) },
                                        enabled = !field.isReadOnly,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                FormFieldKind.CHECKBOX -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Checkbox(
                                            checked = currentVal.equals("true", ignoreCase = true),
                                            enabled = !field.isReadOnly,
                                            onCheckedChange = { checked ->
                                                editedValues[field.fullyQualifiedName] = checked.toString()
                                            }
                                        )
                                        Text(field.label, style = MaterialTheme.typography.bodyLarge)
                                    }
                                }
                                FormFieldKind.RADIO -> {
                                    Column {
                                        Text(field.label, style = MaterialTheme.typography.labelLarge)
                                        field.options.forEach { option ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(
                                                    selected = currentVal == option,
                                                    enabled = !field.isReadOnly,
                                                    onClick = { editedValues[field.fullyQualifiedName] = option }
                                                )
                                                Text(option, style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }
                                FormFieldKind.CHOICE -> {
                                    var expanded by remember { mutableStateOf(false) }
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { if (!field.isReadOnly) expanded = true },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("${field.label}: ${currentVal.ifEmpty { "Select…" }}")
                                        }
                                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                            field.options.forEach { opt ->
                                                DropdownMenuItem(
                                                    text = { Text(opt) },
                                                    onClick = {
                                                        editedValues[field.fullyQualifiedName] = opt
                                                        expanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { onSave(editedValues.toMap()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Form Changes")
                    }
                }
            }
        }
    }
}
