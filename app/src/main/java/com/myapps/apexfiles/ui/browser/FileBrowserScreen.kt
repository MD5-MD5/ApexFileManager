@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.myapps.apexfiles.ui.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.myapps.apexfiles.data.FileItem
import com.myapps.apexfiles.data.SortField
import com.myapps.apexfiles.data.TransferJob
import com.myapps.apexfiles.data.ViewMode
import com.myapps.apexfiles.ui.core.FileIntents
import com.myapps.apexfiles.ui.core.FileVisuals
import com.myapps.apexfiles.ui.core.Formatters
import java.io.File

private enum class DialogMode { CREATE_FOLDER, CREATE_FILE, RENAME, DELETE, DETAILS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    path: String?,
    onOpenFile: (File) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: FileBrowserViewModel = viewModel()
) {
    val state by vm.uiState.collectAsState()
    val jobs by vm.jobs.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var dialogMode by remember { mutableStateOf<DialogMode?>(null) }
    var dialogTarget by remember { mutableStateOf<FileItem?>(null) }
    var dialogInput by remember { mutableStateOf("") }
    var showSortSheet by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var showVaultDialog by remember { mutableStateOf(false) }
    var vaultPassword by remember { mutableStateOf("") }
    var showBatchRename by remember { mutableStateOf(false) }
    var renameFind by remember { mutableStateOf("") }
    var renameReplace by remember { mutableStateOf("") }
    var renameNumbering by remember { mutableStateOf(false) }
    var showCompress by remember { mutableStateOf(false) }
    var compressName by remember { mutableStateOf("archive.zip") }

    LaunchedEffect(path) {
        if (!path.isNullOrEmpty() && path != state.currentPath) vm.openPath(path)
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            vm.dismissMessage()
        }
    }

    val selectionMode = state.selection.isNotEmpty() && !state.searchActive
    val selectedItems = vm.selectedItems()
    val activeJobs = jobs.filter { !it.isDone && !it.isCancelled }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (state.searchActive) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = vm::search,
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Search this device") },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp)
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = vm::closeSearch) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Back to folder")
                        }
                    }
                )
            } else if (selectionMode) {
                TopAppBar(
                    title = { Text("${state.selection.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = vm::clearSelection) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = { FileIntents.share(context, selectedItems.filter { !it.isDirectory }.map { it.file }) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = vm::copySelected) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
                        }
                        IconButton(onClick = vm::cutSelected) {
                            Icon(Icons.Filled.ContentCut, contentDescription = "Cut")
                        }
                        IconButton(onClick = { dialogMode = DialogMode.DELETE }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete")
                        }
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = File(state.currentPath).name.ifEmpty { "Storage" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (vm.canNavigateUp()) {
                            IconButton(onClick = vm::navigateUp) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = "Up one level")
                            }
                        } else {
                            IconButton(onClick = onOpenDrawer) {
                                Icon(Icons.Filled.Menu, contentDescription = "Open menu")
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = vm::startSearch) {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = {
                            vm.setViewMode(if (state.viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST)
                        }) {
                            Icon(
                                if (state.viewMode == ViewMode.LIST) Icons.Filled.GridView else Icons.Filled.List,
                                contentDescription = "Toggle view mode"
                            )
                        }
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                    }
                )
            }
        },
        bottomBar = {
            Column {
                if (activeJobs.isNotEmpty()) {
                    Surface {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            activeJobs.forEach { job -> TransferProgress(job) }
                        }
                    }
                }
                state.clipboard?.let { clipboard ->
                    Surface {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (clipboard.isMove) Icons.Filled.ContentCut else Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "${clipboard.files.size} item(s) ${if (clipboard.isMove) "cut" else "copied"}",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = vm::paste) { Text("Paste here") }
                            if (state.dualPane && state.secondPane != null) {
                                TextButton(onClick = vm::pasteIntoSecondPane) { Text("Other pane") }
                            }
                            IconButton(onClick = vm::clearClipboard) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear clipboard")
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!state.searchActive) {
                TabStrip(
                    tabs = state.tabs,
                    activeTabIndex = state.activeTabIndex,
                    onSelect = vm::setActiveTab,
                    onAdd = vm::addTab,
                    onClose = vm::closeTab
                )
                HorizontalDivider()
            }
            if (!state.searchActive && !selectionMode && !state.dualPane) {
                Breadcrumbs(path = state.currentPath, onNavigate = vm::openPath)
                HorizontalDivider()
            }
            when {
                state.searchActive -> SearchResults(
                    state = state,
                    onOpenFolder = { item ->
                        vm.closeSearch()
                        vm.openPath(item.path)
                    },
                    onOpenFile = { item -> onOpenFile(item.file) }
                )
                state.dualPane -> DualPaneContent(state = state, onOpenFile = onOpenFile, vm = vm)
                state.currentLoading && state.currentItems.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.currentItems.isEmpty() -> EmptyState()
                state.viewMode == ViewMode.GRID -> FileGrid(
                    items = state.currentItems,
                    selection = state.selection,
                    onOpen = { item ->
                        if (item.isDirectory) vm.openPath(item.path) else onOpenFile(item.file)
                    },
                    onToggleSelect = vm::toggleSelection
                )
                else -> FileList(
                    items = state.currentItems,
                    selection = state.selection,
                    selectionMode = selectionMode,
                    onOpen = { item ->
                        if (item.isDirectory) vm.openPath(item.path) else onOpenFile(item.file)
                    },
                    onToggleSelect = vm::toggleSelection,
                    onLongPress = { item -> vm.toggleSelection(item.path) }
                )
            }
        }
    }

    if (showOverflow && !selectionMode && !state.searchActive) {
        androidx.compose.material3.DropdownMenu(
            expanded = true,
            onDismissRequest = { showOverflow = false }
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Sort by…") },
                leadingIcon = { Icon(Icons.Filled.Sort, contentDescription = null) },
                onClick = { showOverflow = false; showSortSheet = true }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(if (state.dualPane) "Single pane" else "Dual pane") },
                leadingIcon = { Icon(Icons.Filled.GridView, contentDescription = null) },
                onClick = { showOverflow = false; vm.toggleDualPane() }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(if (state.showHidden) "Hide hidden files" else "Show hidden files") },
                onClick = { showOverflow = false; vm.toggleShowHidden() }
            )
            if (!selectionMode) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Select all") },
                    onClick = { showOverflow = false; vm.selectAll() }
                )
            }
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("New folder") },
                leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                onClick = {
                    showOverflow = false
                    dialogInput = ""
                    dialogMode = DialogMode.CREATE_FOLDER
                }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("New file") },
                leadingIcon = { Icon(Icons.Filled.NoteAdd, contentDescription = null) },
                onClick = {
                    showOverflow = false
                    dialogInput = ""
                    dialogMode = DialogMode.CREATE_FILE
                }
            )
            HorizontalDivider()
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Trash") },
                onClick = { showOverflow = false; onOpenTrash() }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Settings") },
                onClick = { showOverflow = false; onOpenSettings() }
            )
        }
    }

    if (selectionMode && showOverflow) {
        androidx.compose.material3.DropdownMenu(
            expanded = true,
            onDismissRequest = { showOverflow = false }
        ) {
            if (selectedItems.size == 1) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Rename") },
                    onClick = {
                        showOverflow = false
                        dialogTarget = selectedItems.first()
                        dialogInput = selectedItems.first().name
                        dialogMode = DialogMode.RENAME
                    }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Details") },
                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                    onClick = {
                        showOverflow = false
                        dialogTarget = selectedItems.first()
                        dialogMode = DialogMode.DETAILS
                    }
                )
            }
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Batch rename…") },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = {
                    showOverflow = false
                    renameFind = ""
                    renameReplace = ""
                    renameNumbering = false
                    showBatchRename = true
                }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Compress to ZIP…") },
                leadingIcon = { Icon(Icons.Filled.Archive, contentDescription = null) },
                onClick = {
                    showOverflow = false
                    compressName = "archive.zip"
                    showCompress = true
                }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Move to vault") },
                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                onClick = {
                    showOverflow = false
                    vaultPassword = ""
                    showVaultDialog = true
                }
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Select all") },
                onClick = { showOverflow = false; vm.selectAll() }
            )
        }
    }

    if (showBatchRename) {
        AlertDialog(
            onDismissRequest = { showBatchRename = false },
            title = { Text("Batch rename (${state.selection.size} items)") },
            text = {
                Column {
                    OutlinedTextField(
                        value = renameFind,
                        onValueChange = { renameFind = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Find") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = renameReplace,
                        onValueChange = { renameReplace = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Replace with") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Add numbering", modifier = Modifier.weight(1f))
                        Switch(checked = renameNumbering, onCheckedChange = { renameNumbering = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.batchRename(vm.selectedFiles(), renameFind, renameReplace, renameNumbering)
                    showBatchRename = false
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchRename = false }) { Text("Cancel") }
            }
        )
    }

    if (showCompress) {
        AlertDialog(
            onDismissRequest = { showCompress = false },
            title = { Text("Compress to ZIP (${state.selection.size} items)") },
            text = {
                OutlinedTextField(
                    value = compressName,
                    onValueChange = { compressName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ZIP file name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.compressSelected(compressName)
                    showCompress = false
                }) { Text("Compress") }
            },
            dismissButton = {
                TextButton(onClick = { showCompress = false }) { Text("Cancel") }
            }
        )
    }

    if (showVaultDialog) {
        AlertDialog(
            onDismissRequest = { showVaultDialog = false },
            title = { Text("Move to vault") },
            text = {
                Column {
                    Text("Selected files will be encrypted with AES-256 and removed from their current location.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = vaultPassword,
                        onValueChange = { vaultPassword = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.moveToVault(vm.selectedFiles(), vaultPassword)
                        showVaultDialog = false
                        vaultPassword = ""
                    },
                    enabled = vaultPassword.isNotBlank()
                ) { Text("Encrypt & move") }
            },
            dismissButton = {
                TextButton(onClick = { showVaultDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSortSheet) {
        ModalBottomSheet(onDismissRequest = { showSortSheet = false }) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text("Sort by", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
                SortField.entries.forEach { field ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = state.sortField == field, onClick = { vm.setSort(field) })
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (field) {
                                SortField.NAME -> "Name"
                                SortField.DATE -> "Date modified"
                                SortField.SIZE -> "Size"
                                SortField.TYPE -> "Type"
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ascending", modifier = Modifier.weight(1f))
                    Text(if (state.sortAscending) "A → Z / oldest first" else "Z → A / newest first", style = MaterialTheme.typography.bodySmall)
                    IconButton(onClick = vm::toggleSortDirection) {
                        Icon(Icons.Filled.Sort, contentDescription = "Toggle direction")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    dialogTarget?.let { target ->
        if (dialogMode == DialogMode.DETAILS) {
            AlertDialog(
                onDismissRequest = { dialogMode = null; dialogTarget = null },
                title = { Text(target.name) },
                text = {
                    Column {
                        DetailRow("Location", target.file.parent ?: "—")
                        DetailRow("Type", if (target.isDirectory) "Folder" else target.extension.uppercase() + " file")
                        if (!target.isDirectory) DetailRow("Size", Formatters.formatSize(target.size))
                        DetailRow("Modified", Formatters.formatDateTime(target.lastModified))
                    }
                },
                confirmButton = {
                    TextButton(onClick = { dialogMode = null; dialogTarget = null }) { Text("Close") }
                }
            )
        }
    }

    when (dialogMode) {
        DialogMode.CREATE_FOLDER, DialogMode.CREATE_FILE -> NameDialog(
            title = if (dialogMode == DialogMode.CREATE_FOLDER) "New folder" else "New file",
            value = dialogInput,
            onValueChange = { dialogInput = it },
            onDismiss = { dialogMode = null },
            onConfirm = {
                if (dialogMode == DialogMode.CREATE_FOLDER) vm.createFolder(dialogInput) else vm.createFile(dialogInput)
                dialogMode = null
            }
        )
        DialogMode.RENAME -> NameDialog(
            title = "Rename",
            value = dialogInput,
            onValueChange = { dialogInput = it },
            onDismiss = { dialogMode = null; dialogTarget = null },
            onConfirm = {
                dialogTarget?.let { vm.rename(it.file, dialogInput) }
                dialogMode = null
                dialogTarget = null
            }
        )
        DialogMode.DELETE -> AlertDialog(
            onDismissRequest = { dialogMode = null },
            title = { Text("Move to trash?") },
            text = { Text("${state.selection.size} item(s) will be moved to the trash. You can restore them later.") },
            confirmButton = {
                TextButton(onClick = { dialogMode = null; vm.deleteSelected() }) { Text("Move to trash") }
            },
            dismissButton = {
                TextButton(onClick = { dialogMode = null }) { Text("Cancel") }
            }
        )
        else -> Unit
    }
}

@Composable
private fun NameDialog(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = value.isNotBlank()) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Breadcrumbs(path: String, onNavigate: (String) -> Unit) {
    val segments = remember(path) {
        val result = mutableListOf<Pair<String, String>>()
        var current = File(path)
        val chain = mutableListOf<File>()
        while (current != null) {
            chain.add(0, current)
            current = current.parentFile
        }
        chain.forEach { f ->
            result.add(f.name.ifEmpty { "Storage" } to f.absolutePath)
        }
        result
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        items(segments.size) { index ->
            val (name, target) = segments[index]
            TextButton(onClick = { onNavigate(target) }) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (index == segments.lastIndex) FontWeight.Bold else FontWeight.Normal,
                    color = if (index == segments.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (index < segments.lastIndex) Text("/", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun FileList(
    items: List<FileItem>,
    selection: Set<String>,
    selectionMode: Boolean,
    onOpen: (FileItem) -> Unit,
    onToggleSelect: (String) -> Unit,
    onLongPress: (FileItem) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
        items(items, key = { it.path }) { item ->
            FileRow(
                item = item,
                selected = item.path in selection,
                selectionMode = selectionMode,
                onClick = { onOpen(item) },
                onLongClick = { onLongPress(item) },
                onToggleSelect = { onToggleSelect(item.path) }
            )
        }
    }
}

@Composable
private fun FileGrid(
    items: List<FileItem>,
    selection: Set<String>,
    onOpen: (FileItem) -> Unit,
    onToggleSelect: (String) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(8.dp)
    ) {
        items(items, key = { it.path }) { item ->
            FileGridCell(
                item = item,
                selected = item.path in selection,
                onClick = { onOpen(item) },
                onLongClick = { onToggleSelect(item.path) }
            )
        }
    }
}

@Composable
private fun FileRow(
    item: FileItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileThumbnail(item, size = 40.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
            Text(
                text = if (item.isDirectory) "Folder" else "${Formatters.formatSize(item.size)} · ${Formatters.formatDate(item.lastModified)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
        }
    }
}

@Composable
private fun FileGridCell(
    item: FileItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .padding(4.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FileThumbnail(item, size = 48.dp)
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun FileThumbnail(item: FileItem, size: androidx.compose.ui.unit.Dp) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        if (!item.isDirectory && FileVisuals.isImage(item.extension)) {
            AsyncImage(
                model = item.file,
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                imageVector = FileVisuals.iconFor(item.extension, item.isDirectory),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(0.7f),
                tint = if (item.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SearchResults(
    state: BrowserUiState,
    onOpenFolder: (FileItem) -> Unit,
    onOpenFile: (FileItem) -> Unit
) {
    when {
        state.searching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        state.searchQuery.isBlank() -> EmptyState(text = "Start typing to search your device")
        state.searchResults.isNullOrEmpty() -> EmptyState(text = "No results found")
        else -> LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
            items(state.searchResults, key = { it.path }) { item ->
                FileRow(
                    item = item,
                    selected = false,
                    selectionMode = false,
                    onClick = { if (item.isDirectory) onOpenFolder(item) else onOpenFile(item) },
                    onLongClick = {},
                    onToggleSelect = {}
                )
            }
        }
    }
}

@Composable
private fun EmptyState(text: String = "This folder is empty") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TransferProgress(job: TransferJob) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = "${job.label}: ${job.currentFileName} (${job.completedFiles}/${job.totalFiles})",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { if (job.totalFiles == 0) 0f else job.completedFiles.toFloat() / job.totalFiles },
            modifier = Modifier.fillMaxWidth()
        )
    }
}


@Composable
private fun TabStrip(
    tabs: List<BrowserTab>,
    activeTabIndex: Int,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    onClose: (Int) -> Unit
) {
    LazyRow(contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
        items(tabs.size) { index ->
            val tab = tabs[index]
            val title = File(tab.panes.firstOrNull()?.path ?: "").name.ifEmpty { "Storage" }
            Surface(
                onClick = { onSelect(index) },
                shape = RoundedCornerShape(16.dp),
                color = if (index == activeTabIndex) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tabs.size > 1) {
                        IconButton(onClick = { onClose(index) }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Close tab", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
        }
        item {
            IconButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = "New tab")
            }
        }
    }
}

@Composable
private fun DualPaneContent(
    state: BrowserUiState,
    onOpenFile: (File) -> Unit,
    vm: FileBrowserViewModel
) {
    Row(Modifier.fillMaxSize()) {
        PaneColumn(
            pane = state.activeTab?.panes?.getOrNull(0),
            paneIndex = 0,
            active = state.activePaneIndex == 0,
            selection = state.selection,
            selectionMode = state.selection.isNotEmpty(),
            viewMode = state.viewMode,
            onOpenFile = onOpenFile,
            vm = vm,
            modifier = Modifier.weight(1f)
        )
        VerticalDivider()
        PaneColumn(
            pane = state.activeTab?.panes?.getOrNull(1),
            paneIndex = 1,
            active = state.activePaneIndex == 1,
            selection = state.selection,
            selectionMode = state.selection.isNotEmpty(),
            viewMode = state.viewMode,
            onOpenFile = onOpenFile,
            vm = vm,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PaneColumn(
    pane: PaneState?,
    paneIndex: Int,
    active: Boolean,
    selection: Set<String>,
    selectionMode: Boolean,
    viewMode: ViewMode,
    onOpenFile: (File) -> Unit,
    vm: FileBrowserViewModel,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { vm.setActivePane(paneIndex) }
                .background(if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = File(pane?.path ?: "").name.ifEmpty { "Storage" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (vm.canNavigateUpInPane(paneIndex)) {
                IconButton(onClick = { vm.navigateUpInPane(paneIndex) }) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Up one level", modifier = Modifier.size(20.dp))
                }
            }
        }
        HorizontalDivider()
        when {
            pane == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No pane", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            pane.loading && pane.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            pane.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState()
            }
            viewMode == ViewMode.GRID -> FileGrid(
                items = pane.items,
                selection = selection,
                onOpen = { item ->
                    if (item.isDirectory) vm.openPathInPane(paneIndex, item.path) else onOpenFile(item.file)
                },
                onToggleSelect = vm::toggleSelection
            )
            else -> FileList(
                items = pane.items,
                selection = selection,
                selectionMode = selectionMode,
                onOpen = { item ->
                    if (item.isDirectory) vm.openPathInPane(paneIndex, item.path) else onOpenFile(item.file)
                },
                onToggleSelect = vm::toggleSelection,
                onLongPress = { item ->
                    vm.setActivePane(paneIndex)
                    vm.toggleSelection(item.path)
                }
            )
        }
    }
}
