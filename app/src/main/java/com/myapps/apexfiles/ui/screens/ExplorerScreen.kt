package com.myapps.apexfiles.ui.screens

import android.content.Intent
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.myapps.apexfiles.MainActivity
import com.myapps.apexfiles.R
import com.myapps.apexfiles.data.*
import com.myapps.apexfiles.engine.*
import com.myapps.apexfiles.ui.viewers.ViewerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExplorerScreen(
    prefs: PrefsStore,
    settings: AppSettings,
    initialPath: String?,
    onOpenViewer: (File, ViewerType) -> Unit,
    onNavigateTool: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rootPath = remember { Environment.getExternalStorageDirectory().absolutePath }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var showDashboard by remember { mutableStateOf(initialPath == null) }
    var tabs by remember {
        mutableStateOf(
            listOf(TabState(UUID.randomUUID().toString(), initialPath ?: rootPath, File(initialPath ?: rootPath).name.ifEmpty { "Storage" }))
        )
    }
    var activeTabIdx by remember { mutableIntStateOf(0) }
    var dualPane by remember { mutableStateOf(false) }
    var secondPanePath by remember { mutableStateOf("$rootPath/Download") }

    var viewMode by remember { mutableStateOf(settings.defaultViewMode) }
    var sortField by remember { mutableStateOf(SortField.NAME) }
    var sortAsc by remember { mutableStateOf(true) }
    var showHidden by remember { mutableStateOf(settings.showHidden) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboardFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardIsMove by remember { mutableStateOf(false) }

    var activeCategory by remember { mutableStateOf<SmartCategory?>(null) }
    var categoryItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }

    var showSearchDialog by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<FileItem>?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showBatchRename by remember { mutableStateOf(false) }
    var inspectFile by remember { mutableStateOf<File?>(null) }
    var archiveBrowseFile by remember { mutableStateOf<File?>(null) }
    var cryptoTargetFile by remember { mutableStateOf<File?>(null) }
    var tagTargetFile by remember { mutableStateOf<File?>(null) }

    val jobs by FileOpsEngine.jobs.collectAsState()
    val currentTab = tabs.getOrElse(activeTabIdx) { tabs.first() }
    val currentDir = File(currentTab.currentPath)

    fun navigateTo(path: String) {
        showDashboard = false
        activeCategory = null
        searchResults = null
        selectedPaths = emptySet()
        val f = File(path)
        tabs = tabs.mapIndexed { idx, t ->
            if (idx == activeTabIdx) t.copy(currentPath = path, title = f.name.ifEmpty { "Storage" }) else t
        }
    }

    val filesList = remember(currentTab.currentPath, showHidden, sortField, sortAsc, refreshTick) {
        FileOpsEngine.listDirectory(currentDir, showHidden, sortField, sortAsc)
    }
    val secondFilesList = remember(secondPanePath, showHidden, sortField, sortAsc, refreshTick, dualPane) {
        if (dualPane) FileOpsEngine.listDirectory(File(secondPanePath), showHidden, sortField, sortAsc) else emptyList()
    }

    val displayedItems = when {
        searchResults != null -> searchResults!!
        activeCategory != null -> categoryItems
        else -> filesList
    }

    fun openFileSmart(file: File) {
        val ext = file.extension.lowercase()
        when (ext) {
            "jpg", "jpeg", "png", "webp", "bmp", "gif" -> onOpenViewer(file, ViewerType.IMAGE)
            "mp4", "mkv", "avi", "mov", "webm", "mp3", "wav", "flac", "aac", "ogg", "m4a" -> onOpenViewer(file, ViewerType.MEDIA)
            "pdf" -> onOpenViewer(file, ViewerType.PDF)
            "txt", "md", "json", "xml", "html", "htm", "csv", "log", "kt", "java", "py", "js", "css" -> onOpenViewer(file, ViewerType.TEXT)
            "db", "sqlite", "sqlite3" -> onOpenViewer(file, ViewerType.SQLITE)
            "zip", "7z", "tar", "gz", "tgz" -> archiveBrowseFile = file
            "apk", "apks", "apkm", "xapk" -> {
                val msg = AppManagerEngine.installApkOrSplitBundle(context, file)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            "apexenc" -> cryptoTargetFile = file
            else -> onOpenViewer(file, ViewerType.HEX)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(300.dp)) {
                Text("Apex Tree & Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
                HorizontalDivider()
                LazyColumn {
                    item {
                        NavigationDrawerItem(label = { Text("Home Dashboard") }, icon = { Icon(Icons.Default.Storage, null) }, selected = showDashboard, onClick = {
                            showDashboard = true; scope.launch { drawerState.close() }
                        })
                    }
                    item { Text("Bookmarks", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 16.dp, top = 10.dp)) }
                    items(prefs.getBookmarks()) { bm ->
                        NavigationDrawerItem(
                            label = { Text(File(bm).name.ifEmpty { "Internal Storage" }) },
                            icon = { Icon(Icons.Default.Bookmark, null) },
                            selected = !showDashboard && currentTab.currentPath == bm,
                            onClick = { navigateTo(bm); scope.launch { drawerState.close() } }
                        )
                    }
                    item { Text("Power Tools", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 16.dp, top = 10.dp)) }
                    val tools = listOf(
                        Triple("analyzer", "Storage Analyzer & Cleaner", Icons.Default.PieChart),
                        Triple("vault", "AES-256 Encrypted Vault", Icons.Default.Lock),
                        Triple("apps", "App Manager & APK Backup", Icons.Default.Apps),
                        Triple("network", "Wi-Fi PC Server & LAN/FTP", Icons.Default.Wifi),
                        Triple("trash", "Recycle Bin", Icons.Default.Delete),
                        Triple("sync", "Folder Compare & Sync", Icons.Default.CompareArrows),
                        Triple("system", "USB OTG / Shizuku / Root", Icons.Default.Usb),
                        Triple("settings", "Settings & Themes", Icons.Default.Settings)
                    )
                    items(tools) { (route, label, icon) ->
                        NavigationDrawerItem(
                            label = { Text(label) },
                            icon = { Icon(icon, null) },
                            selected = false,
                            onClick = { scope.launch { drawerState.close() }; onNavigateTool(route) }
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            when {
                                showDashboard -> "Apex File Manager"
                                searchResults != null -> "Search Results (${searchResults!!.size})"
                                activeCategory != null -> activeCategory!!.title
                                else -> currentTab.title
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.AccountTree, "Tree Menu")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSearchDialog = true }) { Icon(Icons.Default.Search, "Search") }
                        if (!showDashboard) {
                            IconButton(onClick = { dualPane = !dualPane }) { Icon(Icons.Default.Splitscreen, "Dual Pane") }
                            IconButton(onClick = {
                                viewMode = when (viewMode) {
                                    ViewMode.LIST -> ViewMode.COMPACT
                                    ViewMode.COMPACT -> ViewMode.GRID
                                    ViewMode.GRID -> ViewMode.LIST
                                }
                            }) { Icon(if (viewMode == ViewMode.GRID) Icons.Default.ViewList else Icons.Default.GridView, "View Mode") }
                            IconButton(onClick = { showHidden = !showHidden }) {
                                Icon(if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Hidden")
                            }
                        }
                        IconButton(onClick = { onNavigateTool("settings") }) { Icon(Icons.Default.Settings, "Settings") }
                    }
                )
            },
            floatingActionButton = {
                if (!showDashboard) {
                    FloatingActionButton(onClick = { showCreateDialog = true }) { Icon(Icons.Default.Add, "New") }
                }
            }
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad)) {
                // Active Transfer Queue Bar
                val activeJobs = jobs.filter { !it.isDone && !it.isCancelled }
                if (activeJobs.isNotEmpty()) {
                    val j = activeJobs.first()
                    Card(Modifier.fillMaxWidth().padding(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${j.label} (${j.completedFiles}/${j.totalFiles})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(j.currentFileName, maxLines = 1, fontSize = 11.sp)
                            }
                            IconButton(onClick = { FileOpsEngine.pauseResumeJob(j.id) }) {
                                Icon(if (j.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause, "Pause/Resume")
                            }
                            IconButton(onClick = { FileOpsEngine.cancelJob(j.id) }) { Icon(Icons.Default.Close, "Cancel") }
                        }
                    }
                }

                if (showDashboard) {
                    DashboardContent(
                        rootPath = rootPath,
                        onOpenStorage = { navigateTo(rootPath) },
                        onOpenCategory = { cat ->
                            showDashboard = false
                            activeCategory = cat
                            scope.launch {
                                categoryItems = withContext(Dispatchers.IO) { FileOpsEngine.scanCategory(File(rootPath), cat) }
                            }
                        },
                        onOpenTool = onNavigateTool
                    )
                } else {
                    // Multi-Tab Bar
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEachIndexed { idx, t ->
                            InputChip(
                                selected = idx == activeTabIdx,
                                onClick = { activeTabIdx = idx; activeCategory = null; searchResults = null },
                                label = { Text(t.title, maxLines = 1) },
                                trailingIcon = if (tabs.size > 1) {
                                    {
                                        Icon(Icons.Default.Close, "Close", Modifier.size(16.dp).clickable {
                                            tabs = tabs.filterIndexed { i, _ -> i != idx }
                                            activeTabIdx = activeTabIdx.coerceAtMost(tabs.lastIndex)
                                        })
                                    }
                                } else null
                            )
                        }
                        AssistChip(onClick = {
                            tabs = tabs + TabState(UUID.randomUUID().toString(), rootPath, "Storage")
                            activeTabIdx = tabs.lastIndex
                        }, label = { Text("+ Tab") })
                    }

                    // Breadcrumb + Sort + Clipboard Bar
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(onClick = {
                            currentDir.parentFile?.let { navigateTo(it.absolutePath) } ?: run { showDashboard = true }
                        }, label = { Text("↑ Up") })
                        Text(currentDir.absolutePath.removePrefix(rootPath).ifEmpty { "/Internal Storage" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        AssistChip(onClick = {
                            sortField = SortField.entries[(sortField.ordinal + 1) % SortField.entries.size]
                        }, label = { Text("Sort: ${sortField.name}") })
                        AssistChip(onClick = { sortAsc = !sortAsc }, label = { Text(if (sortAsc) "Asc" else "Desc") })
                        AssistChip(onClick = {
                            val bm = prefs.getBookmarks().toMutableList()
                            if (!bm.contains(currentDir.absolutePath)) bm.add(currentDir.absolutePath)
                            prefs.saveBookmarks(bm)
                            Toast.makeText(context, "Bookmarked ${currentDir.name}", Toast.LENGTH_SHORT).show()
                        }, label = { Text("★ Bookmark") })
                        AssistChip(onClick = {
                            val pinIntent = Intent(context, MainActivity::class.java).apply {
                                action = Intent.ACTION_VIEW
                                putExtra("open_path", currentDir.absolutePath)
                            }
                            val sc = ShortcutInfoCompat.Builder(context, "dir_${currentDir.absolutePath.hashCode()}")
                                .setShortLabel(currentDir.name.ifEmpty { "Storage" })
                                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                                .setIntent(pinIntent)
                                .build()
                            ShortcutManagerCompat.requestPinShortcut(context, sc, null)
                        }, label = { Text("Pin Home") })
                    }

                    // Selection / Clipboard Action Bar
                    if (selectedPaths.isNotEmpty() || clipboardFiles.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).horizontalScroll(rememberScrollState()).padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selectedPaths.isNotEmpty()) {
                                val selFiles = selectedPaths.map { File(it) }
                                FilledTonalButton(onClick = { clipboardFiles = selFiles; clipboardIsMove = false; selectedPaths = emptySet() }) { Text("Copy (${selFiles.size})") }
                                FilledTonalButton(onClick = { clipboardFiles = selFiles; clipboardIsMove = true; selectedPaths = emptySet() }) { Text("Cut") }
                                FilledTonalButton(onClick = {
                                    selFiles.forEach { TrashManager.moveToTrash(it) }
                                    selectedPaths = emptySet(); refreshTick++
                                    Toast.makeText(context, "Moved to Recycle Bin", Toast.LENGTH_SHORT).show()
                                }) { Text("Trash") }
                                FilledTonalButton(onClick = {
                                    val outZip = FileOpsEngine.uniqueTarget(currentDir, "Archive_${System.currentTimeMillis()}.zip")
                                    scope.launch(Dispatchers.IO) {
                                        ArchiveEngine.createZip(selFiles, outZip)
                                        withContext(Dispatchers.Main) {
                                            selectedPaths = emptySet(); refreshTick++
                                            Toast.makeText(context, "Created ${outZip.name}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }) { Text("ZIP") }
                                FilledTonalButton(onClick = { showBatchRename = true }) { Text("Batch Rename") }
                                TextButton(onClick = { selectedPaths = emptySet() }) { Text("Clear") }
                            }
                            if (clipboardFiles.isNotEmpty()) {
                                Button(onClick = {
                                    val toCopy = clipboardFiles
                                    val isMove = clipboardIsMove
                                    clipboardFiles = emptyList()
                                    scope.launch(Dispatchers.IO) {
                                        FileOpsEngine.runTransfer(toCopy, currentDir, isMove)
                                        withContext(Dispatchers.Main) { refreshTick++ }
                                    }
                                }) { Text("Paste Here (${clipboardFiles.size})") }
                            }
                        }
                    }

                    // File Pane (Single or Dual-Pane)
                    val paneModifier = if (dualPane) Modifier.weight(1f) else Modifier.fillMaxSize()
                    FileListPane(
                        itemsList = displayedItems,
                        viewMode = viewMode,
                        selectedPaths = selectedPaths,
                        fileTags = prefs.getFileTagsMap(),
                        modifier = paneModifier,
                        onTap = { item ->
                            if (selectedPaths.isNotEmpty()) {
                                selectedPaths = if (item.path in selectedPaths) selectedPaths - item.path else selectedPaths + item.path
                            } else if (item.isDirectory) {
                                navigateTo(item.path)
                            } else {
                                openFileSmart(item.file)
                            }
                        },
                        onLongPress = { item ->
                            selectedPaths = if (item.path in selectedPaths) selectedPaths - item.path else selectedPaths + item.path
                        },
                        onInfo = { inspectFile = it.file },
                        onTag = { tagTargetFile = it.file },
                        onEncrypt = { cryptoTargetFile = it.file },
                        onShare = { FileOpsEngine.shareFile(context, it.file) }
                    )

                    if (dualPane) {
                        HorizontalDivider(thickness = 3.dp, color = MaterialTheme.colorScheme.primary)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Pane 2: ${File(secondPanePath).name}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { File(secondPanePath).parentFile?.let { secondPanePath = it.absolutePath } }) { Text("↑ Up") }
                            if (selectedPaths.isNotEmpty()) {
                                Button(onClick = {
                                    val sel = selectedPaths.map { File(it) }
                                    selectedPaths = emptySet()
                                    scope.launch(Dispatchers.IO) {
                                        FileOpsEngine.runTransfer(sel, File(secondPanePath), false)
                                        withContext(Dispatchers.Main) { refreshTick++ }
                                    }
                                }) { Text("Copy → Pane 2") }
                            }
                        }
                        FileListPane(
                            itemsList = secondFilesList,
                            viewMode = ViewMode.COMPACT,
                            selectedPaths = emptySet(),
                            fileTags = emptyMap(),
                            modifier = Modifier.weight(1f),
                            onTap = { if (it.isDirectory) secondPanePath = it.path else openFileSmart(it.file) },
                            onLongPress = {},
                            onInfo = { inspectFile = it.file },
                            onTag = {},
                            onEncrypt = {},
                            onShare = { FileOpsEngine.shareFile(context, it.file) }
                        )
                    }
                }
            }
        }
    }

    // Create Folder / File / .nomedia Dialog
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create in ${currentDir.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    TextButton(onClick = {
                        File(currentDir, ".nomedia").createNewFile()
                        showCreateDialog = false; refreshTick++
                        Toast.makeText(context, "Created .nomedia (hidden from gallery)", Toast.LENGTH_SHORT).show()
                    }) { Text("Create .nomedia file here") }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(enabled = name.isNotBlank(), onClick = {
                        File(currentDir, name.trim()).mkdirs()
                        showCreateDialog = false; refreshTick++
                    }) { Text("Folder") }
                    FilledTonalButton(enabled = name.isNotBlank(), onClick = {
                        File(currentDir, name.trim()).createNewFile()
                        showCreateDialog = false; refreshTick++
                    }) { Text("File") }
                }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    // Global & Full-Text Search Dialog
    if (showSearchDialog) {
        var q by remember { mutableStateOf("") }
        var ext by remember { mutableStateOf("") }
        var minMb by remember { mutableStateOf("0") }
        var contentSearch by remember { mutableStateOf(false) }
        val saved = remember { prefs.getSavedSearches() }

        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Global & Full-Text Search") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("Filename or text inside file") }, singleLine = true)
                    OutlinedTextField(value = ext, onValueChange = { ext = it }, label = { Text("Extension filter (optional, e.g. pdf)") }, singleLine = true)
                    OutlinedTextField(value = minMb, onValueChange = { minMb = it }, label = { Text("Min size in MB") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = contentSearch, onCheckedChange = { contentSearch = it })
                        Text("Search inside text/code files")
                    }
                    if (saved.isNotEmpty()) {
                        Text("Saved Searches:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        saved.take(3).forEach { s ->
                            TextButton(onClick = { q = s.query; ext = s.extensionFilter; minMb = s.minSizeMb.toString(); contentSearch = s.contentSearch }) {
                                Text("★ ${s.name}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        val list = prefs.getSavedSearches() + SavedSearch(q.ifEmpty { ext.ifEmpty { "Filter" } }, q, ext, minMb.toIntOrNull() ?: 0, contentSearch)
                        prefs.saveSavedSearches(list)
                        Toast.makeText(context, "Search saved", Toast.LENGTH_SHORT).show()
                    }) { Text("Save") }
                    Button(onClick = {
                        showSearchDialog = false; showDashboard = false
                        scope.launch {
                            searchResults = withContext(Dispatchers.IO) {
                                FileOpsEngine.searchFiles(File(rootPath), q, ext, (minMb.toLongOrNull() ?: 0L) * 1024 * 1024, contentSearch)
                            }
                        }
                    }) { Text("Search") }
                }
            },
            dismissButton = { TextButton(onClick = { showSearchDialog = false }) { Text("Cancel") } }
        )
    }

    // Batch Rename Dialog
    if (showBatchRename) {
        val selFiles = selectedPaths.map { File(it) }
        var prefix by remember { mutableStateOf("") }
        var suffix by remember { mutableStateOf("") }
        var find by remember { mutableStateOf("") }
        var replace by remember { mutableStateOf("") }
        var useRegex by remember { mutableStateOf(false) }
        var numbering by remember { mutableStateOf(true) }
        var caseMode by remember { mutableIntStateOf(0) }
        val preview = FileOpsEngine.batchRenamePreview(selFiles, prefix, suffix, find, replace, useRegex, numbering, caseMode)

        AlertDialog(
            onDismissRequest = { showBatchRename = false },
            title = { Text("Batch Rename (${selFiles.size} items)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Prefix") }, singleLine = true)
                    OutlinedTextField(value = suffix, onValueChange = { suffix = it }, label = { Text("Suffix") }, singleLine = true)
                    OutlinedTextField(value = find, onValueChange = { find = it }, label = { Text("Find") }, singleLine = true)
                    OutlinedTextField(value = replace, onValueChange = { replace = it }, label = { Text("Replace") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = numbering, onCheckedChange = { numbering = it }); Text("Numbering")
                        Checkbox(checked = useRegex, onCheckedChange = { useRegex = it }); Text("Regex")
                    }
                    Text("Preview: ${preview.firstOrNull()?.second ?: ""}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val count = FileOpsEngine.executeBatchRename(preview)
                    showBatchRename = false; selectedPaths = emptySet(); refreshTick++
                    Toast.makeText(context, "Renamed $count item(s)", Toast.LENGTH_SHORT).show()
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showBatchRename = false }) { Text("Cancel") } }
        )
    }

    // Properties, Checksums, EXIF, Split/Join, Shred Dialog
    inspectFile?.let { file ->
        var hashes by remember(file) { mutableStateOf<Map<String, String>>(emptyMap()) }
        val exif = remember(file) { if (file.isFile) FileOpsEngine.readExif(file) else emptyMap() }
        val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

        AlertDialog(
            onDismissRequest = { inspectFile = null },
            title = { Text(file.name, maxLines = 1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Path: ${file.absolutePath}", fontSize = 12.sp)
                    Text("Size: ${FileOpsEngine.formatSize(file.length())} • Modified: ${fmt.format(Date(file.lastModified()))}", fontSize = 12.sp)
                    if (file.isFile) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(onClick = {
                                scope.launch { hashes = withContext(Dispatchers.IO) { FileOpsEngine.computeHashes(file) } }
                            }) { Text("Hashes") }
                            FilledTonalButton(onClick = {
                                val parts = FileOpsEngine.splitFile(file, 10)
                                Toast.makeText(context, "Split into $parts part(s)", Toast.LENGTH_SHORT).show()
                                refreshTick++
                            }) { Text("Split 10MB") }
                            if (file.name.contains(".part")) {
                                FilledTonalButton(onClick = {
                                    val joined = FileOpsEngine.joinParts(file)
                                    Toast.makeText(context, "Joined: ${joined?.name}", Toast.LENGTH_SHORT).show()
                                    refreshTick++
                                }) { Text("Join") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { onOpenViewer(file, ViewerType.HEX); inspectFile = null }) { Text("Hex View") }
                            TextButton(onClick = {
                                VaultCryptoEngine.secureShred(file)
                                inspectFile = null; refreshTick++
                                Toast.makeText(context, "Securely shredded", Toast.LENGTH_SHORT).show()
                            }) { Text("Shred", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    hashes.forEach { (k, v) -> Text("$k: $v", fontSize = 10.sp) }
                    if (exif.isNotEmpty()) {
                        Text("EXIF Metadata:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        exif.entries.take(5).forEach { (k, v) -> Text("$k: $v", fontSize = 11.sp) }
                        TextButton(onClick = {
                            FileOpsEngine.stripExifGps(file)
                            Toast.makeText(context, "GPS EXIF stripped", Toast.LENGTH_SHORT).show()
                        }) { Text("Strip GPS Metadata") }
                    }
                }
            },
            confirmButton = { Button(onClick = { inspectFile = null }) { Text("Close") } }
        )
    }

    // Archive Browser & Extractor Dialog
    archiveBrowseFile?.let { arch ->
        var entries by remember(arch) { mutableStateOf<List<ArchiveEntryInfo>>(emptyList()) }
        var pass by remember { mutableStateOf("") }
        LaunchedEffect(arch) {
            entries = withContext(Dispatchers.IO) { runCatching { ArchiveEngine.listArchive(arch) }.getOrDefault(emptyList()) }
        }
        AlertDialog(
            onDismissRequest = { archiveBrowseFile = null },
            title = { Text("Archive: ${arch.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password (if encrypted)") }, singleLine = true)
                    Text("${entries.size} entries inside:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    LazyColumn(Modifier.heightIn(max = 220.dp)) {
                        items(entries.take(100)) { e ->
                            Text((if (e.isDirectory) "📁 " else "📄 ") + e.name, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val dest = File(arch.parentFile, arch.nameWithoutExtension)
                    scope.launch(Dispatchers.IO) {
                        val res = runCatching { ArchiveEngine.extractArchive(arch, dest, pass.ifEmpty { null }) }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, if (res.isSuccess) "Extracted to ${dest.name}/" else "Error: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            archiveBrowseFile = null; refreshTick++
                        }
                    }
                }) { Text("Extract Here") }
            },
            dismissButton = { TextButton(onClick = { archiveBrowseFile = null }) { Text("Close") } }
        )
    }

    // Individual File Encrypt / Decrypt Dialog
    cryptoTargetFile?.let { f ->
        var pass by remember { mutableStateOf("") }
        val isEnc = f.extension.equals("apexenc", true)
        AlertDialog(
            onDismissRequest = { cryptoTargetFile = null },
            title = { Text(if (isEnc) "Decrypt ${f.name}" else "AES-256 Encrypt ${f.name}") },
            text = {
                OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password (min 4 chars)") }, singleLine = true)
            },
            confirmButton = {
                Button(enabled = pass.length >= 4, onClick = {
                    scope.launch(Dispatchers.IO) {
                        val res = runCatching {
                            if (isEnc) {
                                val out = FileOpsEngine.uniqueTarget(f.parentFile!!, f.name.removeSuffix(".apexenc"))
                                VaultCryptoEngine.decryptFile(f, out, pass)
                                "Decrypted to ${out.name}"
                            } else {
                                val out = File(f.parentFile, "${f.name}.apexenc")
                                VaultCryptoEngine.encryptFile(f, out, pass)
                                "Encrypted to ${out.name}"
                            }
                        }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, res.getOrElse { "Failed: ${it.message}" }, Toast.LENGTH_LONG).show()
                            cryptoTargetFile = null; refreshTick++
                        }
                    }
                }) { Text(if (isEnc) "Decrypt" else "Encrypt") }
            },
            dismissButton = { TextButton(onClick = { cryptoTargetFile = null }) { Text("Cancel") } }
        )
    }

    // Tag Assignment Dialog
    tagTargetFile?.let { f ->
        val tags = prefs.getTags()
        var currentTags by remember(f) { mutableStateOf(prefs.getFileTagsMap()[f.absolutePath] ?: emptyList()) }
        AlertDialog(
            onDismissRequest = { tagTargetFile = null },
            title = { Text("Tags for ${f.name}") },
            text = {
                Column {
                    tags.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                            prefs.toggleFileTag(f.absolutePath, t.name)
                            currentTags = prefs.getFileTagsMap()[f.absolutePath] ?: emptyList()
                            refreshTick++
                        }) {
                            Checkbox(checked = t.name in currentTags, onCheckedChange = null)
                            Text(t.name, color = Color(t.colorHex), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { tagTargetFile = null }) { Text("Done") } }
        )
    }
}

@Composable
private fun DashboardContent(
    rootPath: String,
    onOpenStorage: () -> Unit,
    onOpenCategory: (SmartCategory) -> Unit,
    onOpenTool: (String) -> Unit
) {
    val (total, free) = remember { StorageAnalyzerEngine.getStatFs() }
    val used = total - free
    val pct = if (total > 0) used.toFloat() / total else 0f

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth().clickable { onOpenStorage() }) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Storage, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Internal Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${(pct * 100).toInt()}% used", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)))
                    Spacer(Modifier.height(8.dp))
                    Text("${FileOpsEngine.formatSize(used)} used • ${FileOpsEngine.formatSize(free)} free of ${FileOpsEngine.formatSize(total)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Text("Smart Categories", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
        item {
            val cats = SmartCategory.entries.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { c ->
                            Card(Modifier.weight(1f).clickable { onOpenCategory(c) }) {
                                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    val ic = when (c) {
                                        SmartCategory.IMAGES, SmartCategory.SCREENSHOTS -> Icons.Default.Image
                                        SmartCategory.VIDEOS -> Icons.Default.VideoFile
                                        SmartCategory.AUDIO -> Icons.Default.AudioFile
                                        SmartCategory.DOCUMENTS -> Icons.Default.Description
                                        SmartCategory.APKS -> Icons.Default.Android
                                        SmartCategory.ARCHIVES -> Icons.Default.FolderZip
                                        SmartCategory.DOWNLOADS -> Icons.Default.Download
                                        SmartCategory.RECENT -> Icons.Default.Refresh
                                    }
                                    Icon(ic, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(4.dp))
                                    Text(c.title, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Text("Pro Suite & Tools", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
        item {
            val tools = listOf(
                Triple("analyzer", "Analyzer & Cleaner", Icons.Default.PieChart),
                Triple("vault", "AES-256 Vault", Icons.Default.Lock),
                Triple("apps", "App Manager", Icons.Default.Apps),
                Triple("network", "Wi-Fi PC & LAN", Icons.Default.Wifi),
                Triple("trash", "Recycle Bin", Icons.Default.Delete),
                Triple("sync", "Folder Sync", Icons.Default.CompareArrows),
                Triple("system", "USB / Root", Icons.Default.Usb),
                Triple("settings", "Themes & Lock", Icons.Default.Palette)
            ).chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tools.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (route, title, ic) ->
                            ElevatedCard(Modifier.weight(1f).clickable { onOpenTool(route) }) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(ic, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Text(title, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1)
                                }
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
private fun FileListPane(
    itemsList: List<FileItem>,
    viewMode: ViewMode,
    selectedPaths: Set<String>,
    fileTags: Map<String, List<String>>,
    modifier: Modifier,
    onTap: (FileItem) -> Unit,
    onLongPress: (FileItem) -> Unit,
    onInfo: (FileItem) -> Unit,
    onTag: (FileItem) -> Unit,
    onEncrypt: (FileItem) -> Unit,
    onShare: (FileItem) -> Unit
) {
    if (itemsList.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("Folder is empty") }
        return
    }
    if (viewMode == ViewMode.GRID) {
        LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(itemsList, key = { it.path }) { item ->
                val sel = item.path in selectedPaths
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.combinedClickable(onClick = { onTap(item) }, onLongClick = { onLongPress(item) })
                ) {
                    Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(fileIcon(item), null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                    }
                }
            }
        }
    } else {
        LazyColumn(modifier) {
            items(itemsList, key = { it.path }) { item ->
                val sel = item.path in selectedPaths
                val tags = fileTags[item.path].orEmpty()
                var menuOpen by remember { mutableStateOf(false) }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .combinedClickable(onClick = { onTap(item) }, onLongClick = { onLongPress(item) })
                        .padding(horizontal = 12.dp, vertical = if (viewMode == ViewMode.COMPACT) 6.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(fileIcon(item), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(if (viewMode == ViewMode.COMPACT) 24.dp else 32.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, fontSize = if (viewMode == ViewMode.COMPACT) 13.sp else 15.sp)
                        val sub = if (item.isDirectory) "${item.childCount} items" else FileOpsEngine.formatSize(item.size)
                        val tagStr = if (tags.isNotEmpty()) " • [${tags.joinToString()}]" else ""
                        Text("$sub$tagStr", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Properties / Hashes / EXIF") }, onClick = { menuOpen = false; onInfo(item) })
                            DropdownMenuItem(text = { Text("Tags & Labels") }, onClick = { menuOpen = false; onTag(item) })
                            if (!item.isDirectory) {
                                DropdownMenuItem(text = { Text("Encrypt / Decrypt (AES-256)") }, onClick = { menuOpen = false; onEncrypt(item) })
                                DropdownMenuItem(text = { Text("Share / Quick Share") }, onClick = { menuOpen = false; onShare(item) })
                            }
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

private fun fileIcon(item: FileItem) = when {
    item.isDirectory -> Icons.Default.Folder
    item.extension in setOf("jpg", "jpeg", "png", "webp", "gif") -> Icons.Default.Image
    item.extension in setOf("mp4", "mkv", "avi", "mov", "webm") -> Icons.Default.VideoFile
    item.extension in setOf("mp3", "wav", "flac", "aac", "ogg") -> Icons.Default.AudioFile
    item.extension == "pdf" -> Icons.Default.PictureAsPdf
    item.extension in setOf("zip", "7z", "tar", "gz", "rar") -> Icons.Default.FolderZip
    item.extension in setOf("apk", "apks", "apkm", "xapk") -> Icons.Default.Android
    item.extension in setOf("db", "sqlite") -> Icons.Default.TableChart
    else -> Icons.Default.InsertDriveFile
}
