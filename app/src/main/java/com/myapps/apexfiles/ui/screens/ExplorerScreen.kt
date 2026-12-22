package com.myapps.apexfiles.ui.screens

import android.content.Intent
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.myapps.apexfiles.ui.theme.EsColors
import com.myapps.apexfiles.ui.viewers.ViewerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(
    prefs: PrefsStore,
    settings: AppSettings,
    initialPath: String?,
    onOpenViewer: (File, ViewerType) -> Unit,
    onNavigateTool: (String) -> Unit,
    onUpdateSettings: (AppSettings) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rootPath = remember { Environment.getExternalStorageDirectory().absolutePath }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var showDashboard by remember { mutableStateOf(initialPath == null) }
    var tabs by remember {
        mutableStateOf(
            listOf(
                TabState(
                    UUID.randomUUID().toString(),
                    initialPath ?: rootPath,
                    File(initialPath ?: rootPath).name.ifEmpty { "Storage" }
                )
            )
        )
    }
    var activeTabIdx by remember { mutableIntStateOf(0) }
    var dualPane by remember { mutableStateOf(false) }
    var secondPanePath by remember { mutableStateOf("$rootPath/Download") }

    var viewMode by remember { mutableStateOf(settings.defaultViewMode) }
    var sortField by remember { mutableStateOf(SortField.NAME) }
    var sortAsc by remember { mutableStateOf(true) }
    var foldersFirst by remember { mutableStateOf(settings.foldersFirst) }
    var showHidden by remember { mutableStateOf(settings.showHidden) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboardFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardIsMove by remember { mutableStateOf(false) }

    var activeCategory by remember { mutableStateOf<SmartCategory?>(null) }
    var categoryItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var categoryLoading by remember { mutableStateOf(false) }

    var searchResults by remember { mutableStateOf<List<FileItem>?>(null) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameSingle by remember { mutableStateOf<File?>(null) }
    var showBatchRename by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf<List<File>?>(null) }
    var showSelectionMore by remember { mutableStateOf(false) }
    var showViewSortDialog by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }

    var inspectFile by remember { mutableStateOf<File?>(null) }
    var archiveBrowseFile by remember { mutableStateOf<File?>(null) }
    var cryptoTargetFile by remember { mutableStateOf<File?>(null) }
    var tagTargetFile by remember { mutableStateOf<File?>(null) }

    val jobs by FileOpsEngine.jobs.collectAsState()
    val currentTab = tabs.getOrElse(activeTabIdx) { tabs.first() }
    val currentDir = File(currentTab.currentPath)
    val bookmarks = remember(refreshTick) { prefs.getBookmarks() }
    val recentFiles = remember(refreshTick) {
        prefs.getRecentFiles().map { File(it) }.filter { it.exists() && it.isFile }.map { FileItem(it) }
    }

    fun navigateTo(path: String) {
        showDashboard = false
        activeCategory = null
        searchResults = null
        selectedPaths = emptySet()
        val f = File(path)
        val label = if (path == rootPath) "Storage" else f.name.ifEmpty { "/" }
        tabs = tabs.mapIndexed { idx, t ->
            if (idx == activeTabIdx) t.copy(currentPath = path, title = label) else t
        }
    }

    fun openCategory(cat: SmartCategory) {
        showDashboard = false
        searchResults = null
        selectedPaths = emptySet()
        activeCategory = cat
        categoryLoading = true
        scope.launch {
            categoryItems = withContext(Dispatchers.IO) { FileOpsEngine.scanCategory(File(rootPath), cat) }
            categoryLoading = false
        }
    }

    fun openFileSmart(file: File) {
        prefs.addRecentFile(file.absolutePath)
        refreshTick++
        when (file.extension.lowercase()) {
            "jpg", "jpeg", "png", "webp", "bmp", "gif" -> onOpenViewer(file, ViewerType.IMAGE)
            "mp4", "mkv", "avi", "mov", "webm", "mp3", "wav", "flac", "aac", "ogg", "m4a" -> onOpenViewer(file, ViewerType.MEDIA)
            "pdf" -> onOpenViewer(file, ViewerType.PDF)
            "txt", "md", "json", "xml", "html", "htm", "csv", "log", "kt", "java", "py", "js", "css", "sh", "yaml", "yml" -> onOpenViewer(file, ViewerType.TEXT)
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

    BackHandler(
        enabled = drawerState.isOpen || selectedPaths.isNotEmpty() || searchResults != null || activeCategory != null || !showDashboard
    ) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            selectedPaths.isNotEmpty() -> selectedPaths = emptySet()
            searchResults != null -> searchResults = null
            activeCategory != null -> { activeCategory = null; showDashboard = true }
            !showDashboard -> {
                val parent = currentDir.parentFile
                if (currentDir.absolutePath == rootPath || parent == null) {
                    showDashboard = true
                } else {
                    navigateTo(parent.absolutePath)
                }
            }
        }
    }

    val filesList = remember(currentTab.currentPath, showHidden, sortField, sortAsc, foldersFirst, refreshTick) {
        FileOpsEngine.listDirectory(currentDir, showHidden, sortField, sortAsc, foldersFirst)
    }
    val secondFilesList = remember(secondPanePath, showHidden, sortField, sortAsc, foldersFirst, refreshTick, dualPane) {
        if (dualPane) FileOpsEngine.listDirectory(File(secondPanePath), showHidden, sortField, sortAsc, foldersFirst) else emptyList()
    }
    val displayedItems = when {
        searchResults != null -> searchResults!!
        activeCategory != null -> categoryItems
        else -> filesList
    }
    val isDarkBar = settings.themeMode != ThemeMode.LIGHT
    val barBg = if (isDarkBar) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary
    val barFg = if (isDarkBar) MaterialTheme.colorScheme.onSurface else Color.White

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            EsDrawerContent(
                showDashboard = showDashboard,
                currentPath = currentTab.currentPath,
                rootPath = rootPath,
                bookmarks = bookmarks,
                showHidden = showHidden,
                dualPane = dualPane,
                settings = settings,
                onHome = { showDashboard = true; activeCategory = null; searchResults = null; scope.launch { drawerState.close() } },
                onNavigate = { navigateTo(it); scope.launch { drawerState.close() } },
                onOpenCategory = { openCategory(it); scope.launch { drawerState.close() } },
                onOpenTool = { scope.launch { drawerState.close() }; onNavigateTool(it) },
                onRemoveBookmark = { prefs.removeBookmark(it); refreshTick++ },
                onToggleHidden = { showHidden = !showHidden; onUpdateSettings(settings.copy(showHidden = showHidden)) },
                onToggleDualPane = { dualPane = !dualPane; if (showDashboard) navigateTo(rootPath); scope.launch { drawerState.close() } },
                onToggleTheme = {
                    val next = if (settings.themeMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
                    onUpdateSettings(settings.copy(themeMode = next))
                }
            )
        }
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barBg,
                        titleContentColor = barFg,
                        navigationIconContentColor = barFg,
                        actionIconContentColor = barFg
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("drawer_menu_button")
                        ) {
                            Icon(Icons.Filled.Menu, "Menu")
                        }
                    },
                    title = {
                        if (selectedPaths.isNotEmpty()) {
                            Text("${selectedPaths.size} Selected", fontWeight = FontWeight.Bold, maxLines = 1)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    when {
                                        showDashboard -> "Apex ES"
                                        searchResults != null -> "Search (${searchResults!!.size})"
                                        activeCategory != null -> activeCategory!!.title
                                        else -> currentTab.title
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (showDashboard) ProBadge("PRO")
                            }
                        }
                    },
                    actions = {
                        if (selectedPaths.isNotEmpty()) {
                            IconButton(onClick = {
                                val all = displayedItems.map { it.path }.toSet()
                                selectedPaths = if (selectedPaths.size == all.size) emptySet() else all
                            }) {
                                Icon(Icons.Filled.SelectAll, "Select all")
                            }
                            IconButton(onClick = { selectedPaths = emptySet() }) {
                                Icon(Icons.Filled.Close, "Clear selection")
                            }
                        } else {
                            // Iconic ES Window Count Button
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clickable { showTabsSheet = true }
                                    .testTag("window_count_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .border(1.8.dp, barFg, RoundedCornerShape(5.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${tabs.size}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = barFg
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showSearchDialog = true },
                                modifier = Modifier.testTag("top_search_button")
                            ) {
                                Icon(Icons.Filled.Search, "Search")
                            }
                            if (!showDashboard) {
                                IconButton(
                                    onClick = { showViewSortDialog = true },
                                    modifier = Modifier.testTag("view_sort_button")
                                ) {
                                    Icon(
                                        if (viewMode == ViewMode.GRID) Icons.Filled.GridView else Icons.Filled.ViewList,
                                        "View & Sort"
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { showHeaderMenu = true }) {
                                    Icon(Icons.Filled.MoreVert, "More")
                                }
                                DropdownMenu(expanded = showHeaderMenu, onDismissRequest = { showHeaderMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (dualPane) "Exit Dual-Pane" else "Dual-Pane Split View") },
                                        leadingIcon = { Icon(Icons.Filled.Splitscreen, null) },
                                        onClick = { showHeaderMenu = false; dualPane = !dualPane; if (showDashboard) navigateTo(rootPath) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (showHidden) "Hide Hidden Files" else "Show Hidden Files") },
                                        leadingIcon = { Icon(if (showHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null) },
                                        onClick = { showHeaderMenu = false; showHidden = !showHidden }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Refresh") },
                                        leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                                        onClick = { showHeaderMenu = false; refreshTick++ }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Settings & Themes") },
                                        leadingIcon = { Icon(Icons.Filled.Settings, null) },
                                        onClick = { showHeaderMenu = false; onNavigateTool("settings") }
                                    )
                                }
                            }
                        }
                    }
                )
            },
            bottomBar = {
                EsBottomToolbar(
                    showDashboard = showDashboard,
                    selectedCount = selectedPaths.size,
                    clipboardCount = clipboardFiles.size,
                    clipboardIsMove = clipboardIsMove,
                    tabCount = tabs.size,
                    onNew = { if (showDashboard) navigateTo(rootPath) else showCreateDialog = true },
                    onSearch = { showSearchDialog = true },
                    onAnalyze = { onNavigateTool("analyzer") },
                    onTabs = { showTabsSheet = true },
                    onTools = { scope.launch { drawerState.open() } },
                    onCopy = {
                        clipboardFiles = selectedPaths.map { File(it) }
                        clipboardIsMove = false
                        selectedPaths = emptySet()
                    },
                    onCut = {
                        clipboardFiles = selectedPaths.map { File(it) }
                        clipboardIsMove = true
                        selectedPaths = emptySet()
                    },
                    onDelete = {
                        val sel = selectedPaths.map { File(it) }
                        sel.forEach { TrashManager.moveToTrash(it) }
                        selectedPaths = emptySet()
                        refreshTick++
                        Toast.makeText(context, "Moved ${sel.size} item(s) to Recycle Bin", Toast.LENGTH_SHORT).show()
                    },
                    onRename = {
                        val sel = selectedPaths.map { File(it) }
                        if (sel.size == 1) showRenameSingle = sel.first() else showBatchRename = true
                    },
                    onSelectionMore = { showSelectionMore = true },
                    onPaste = {
                        val toTransfer = clipboardFiles
                        val isMove = clipboardIsMove
                        clipboardFiles = emptyList()
                        scope.launch(Dispatchers.IO) {
                            FileOpsEngine.runTransfer(toTransfer, currentDir, isMove)
                            withContext(Dispatchers.Main) { refreshTick++ }
                        }
                    },
                    onCancelClipboard = { clipboardFiles = emptyList() }
                )
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
            ) {
                // Iconic ES Multi-Window Tab Strip
                Surface(
                    color = if (isDarkBar) MaterialTheme.colorScheme.surface else EsColors.ClassicBlueDark.copy(alpha = 0.92f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tabTextColor = if (isDarkBar) MaterialTheme.colorScheme.onSurface else Color.White
                        EsWindowPill(
                            title = "Home",
                            icon = Icons.Filled.Home,
                            active = showDashboard,
                            activeBg = if (isDarkBar) MaterialTheme.colorScheme.primaryContainer else Color.White,
                            activeFg = if (isDarkBar) MaterialTheme.colorScheme.primary else EsColors.ClassicBlueDark,
                            inactiveFg = tabTextColor.copy(alpha = 0.85f),
                            onClick = { showDashboard = true; activeCategory = null; searchResults = null },
                            onClose = null
                        )
                        tabs.forEachIndexed { idx, t ->
                            val isActive = !showDashboard && activeCategory == null && searchResults == null && idx == activeTabIdx
                            EsWindowPill(
                                title = t.title,
                                icon = Icons.Filled.Folder,
                                active = isActive,
                                activeBg = if (isDarkBar) MaterialTheme.colorScheme.primaryContainer else Color.White,
                                activeFg = if (isDarkBar) MaterialTheme.colorScheme.primary else EsColors.ClassicBlueDark,
                                inactiveFg = tabTextColor.copy(alpha = 0.85f),
                                onClick = {
                                    activeTabIdx = idx
                                    showDashboard = false
                                    activeCategory = null
                                    searchResults = null
                                },
                                onClose = if (tabs.size > 1) {
                                    {
                                        tabs = tabs.filterIndexed { i, _ -> i != idx }
                                        activeTabIdx = activeTabIdx.coerceAtMost(tabs.lastIndex)
                                    }
                                } else null
                            )
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(tabTextColor.copy(alpha = 0.16f))
                                .clickable {
                                    tabs = tabs + TabState(UUID.randomUUID().toString(), rootPath, "Storage")
                                    activeTabIdx = tabs.lastIndex
                                    showDashboard = false
                                    activeCategory = null
                                    searchResults = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Add, "New Tab", tint = tabTextColor, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Active Transfer Queue Banner
                val activeJobs = jobs.filter { !it.isDone && !it.isCancelled }
                AnimatedVisibility(visible = activeJobs.isNotEmpty()) {
                    activeJobs.firstOrNull()?.let { j ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    progress = { if (j.totalFiles > 0) j.completedFiles.toFloat() / j.totalFiles else 0f },
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${j.label} (${j.completedFiles}/${j.totalFiles})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(j.currentFileName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { FileOpsEngine.pauseResumeJob(j.id) }) {
                                    Icon(if (j.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause, "Pause or Resume")
                                }
                                IconButton(onClick = { FileOpsEngine.cancelJob(j.id) }) {
                                    Icon(Icons.Filled.Close, "Cancel transfer")
                                }
                            }
                        }
                    }
                }

                if (showDashboard) {
                    EsHomeDashboard(
                        rootPath = rootPath,
                        bookmarks = bookmarks,
                        recentFiles = recentFiles,
                        showThumbnails = settings.showThumbnails,
                        onOpenStorage = { navigateTo(rootPath) },
                        onOpenPath = { navigateTo(it) },
                        onOpenCategory = { openCategory(it) },
                        onOpenFile = { openFileSmart(it) },
                        onOpenTool = onNavigateTool
                    )
                } else {
                    // Breadcrumb Path Strip
                    if (activeCategory == null && searchResults == null) {
                        EsBreadcrumbBar(
                            currentDir = currentDir,
                            rootPath = rootPath,
                            isBookmarked = bookmarks.contains(currentDir.absolutePath),
                            onNavigate = { navigateTo(it) },
                            onToggleBookmark = {
                                val bm = prefs.getBookmarks().toMutableList()
                                if (bm.contains(currentDir.absolutePath)) {
                                    bm.remove(currentDir.absolutePath)
                                    Toast.makeText(context, "Removed bookmark", Toast.LENGTH_SHORT).show()
                                } else {
                                    bm.add(currentDir.absolutePath)
                                    Toast.makeText(context, "Bookmarked ${currentDir.name.ifEmpty { "Storage" }}", Toast.LENGTH_SHORT).show()
                                }
                                prefs.saveBookmarks(bm)
                                refreshTick++
                            },
                            onPinHome = {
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
                            }
                        )
                    } else {
                        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (searchResults != null) "Search found ${searchResults!!.size} items" else "${activeCategory!!.title} • ${categoryItems.size} items",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { searchResults = null; activeCategory = null; showDashboard = true }) {
                                    Text("Home")
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    if (categoryLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(10.dp))
                                Text("Scanning ${activeCategory?.title ?: "files"}...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val wide = maxWidth >= 600.dp && dualPane
                            if (wide) {
                                Row(Modifier.fillMaxSize()) {
                                    FileListPane(
                                        itemsList = displayedItems,
                                        viewMode = viewMode,
                                        selectedPaths = selectedPaths,
                                        fileTags = prefs.getFileTagsMap(),
                                        showThumbnails = settings.showThumbnails,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        onTap = { item ->
                                            if (selectedPaths.isNotEmpty()) {
                                                selectedPaths = if (item.path in selectedPaths) selectedPaths - item.path else selectedPaths + item.path
                                            } else if (item.isDirectory) navigateTo(item.path) else openFileSmart(item.file)
                                        },
                                        onLongPress = { item ->
                                            selectedPaths = if (item.path in selectedPaths) selectedPaths - item.path else selectedPaths + item.path
                                        },
                                        onRename = { showRenameSingle = it.file },
                                        onCompress = { showCompressDialog = listOf(it.file) },
                                        onInfo = { inspectFile = it.file },
                                        onTag = { tagTargetFile = it.file },
                                        onEncrypt = { cryptoTargetFile = it.file },
                                        onShare = { FileOpsEngine.shareFile(context, it.file) },
                                        onOpenWith = { FileOpsEngine.openWithExternalApp(context, it.file) },
                                        onDelete = { TrashManager.moveToTrash(it.file); refreshTick++ }
                                    )
                                    VerticalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f).fillMaxHeight()) {
                                        DualPaneHeader(
                                            secondPanePath = secondPanePath,
                                            selectedCount = selectedPaths.size,
                                            onUp = { File(secondPanePath).parentFile?.let { secondPanePath = it.absolutePath } },
                                            onCopyToPane2 = {
                                                val sel = selectedPaths.map { File(it) }
                                                selectedPaths = emptySet()
                                                scope.launch(Dispatchers.IO) {
                                                    FileOpsEngine.runTransfer(sel, File(secondPanePath), false)
                                                    withContext(Dispatchers.Main) { refreshTick++ }
                                                }
                                            },
                                            onMoveToPane2 = {
                                                val sel = selectedPaths.map { File(it) }
                                                selectedPaths = emptySet()
                                                scope.launch(Dispatchers.IO) {
                                                    FileOpsEngine.runTransfer(sel, File(secondPanePath), true)
                                                    withContext(Dispatchers.Main) { refreshTick++ }
                                                }
                                            }
                                        )
                                        FileListPane(
                                            itemsList = secondFilesList,
                                            viewMode = ViewMode.COMPACT,
                                            selectedPaths = emptySet(),
                                            fileTags = emptyMap(),
                                            showThumbnails = settings.showThumbnails,
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            onTap = { if (it.isDirectory) secondPanePath = it.path else openFileSmart(it.file) },
                                            onLongPress = {},
                                            onRename = { showRenameSingle = it.file },
                                            onCompress = { showCompressDialog = listOf(it.file) },
                                            onInfo = { inspectFile = it.file },
                                            onTag = {},
                                            onEncrypt = {},
                                            onShare = { FileOpsEngine.shareFile(context, it.file) },
                                            onOpenWith = { FileOpsEngine.openWithExternalApp(context, it.file) },
                                            onDelete = { TrashManager.moveToTrash(it.file); refreshTick++ }
                                        )
                                    }
                                }
                            } else {
                                Column(Modifier.fillMaxSize()) {
                                    FileListPane(
                                        itemsList = displayedItems,
                                        viewMode = viewMode,
                                        selectedPaths = selectedPaths,
                                        fileTags = prefs.getFileTagsMap(),
                                        showThumbnails = settings.showThumbnails,
                                        modifier = if (dualPane) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxSize(),
                                        onTap = { item ->
                                            if (selectedPaths.isNotEmpty()) {
                                                selectedPaths = if (item.path in selectedPaths) selectedPaths - item.path else selectedPaths + item.path
                                            } else if (item.isDirectory) navigateTo(item.path) else openFileSmart(item.file)
                                        },
                                        onLongPress = { item ->
                                            selectedPaths = if (item.path in selectedPaths) selectedPaths - item.path else selectedPaths + item.path
                                        },
                                        onRename = { showRenameSingle = it.file },
                                        onCompress = { showCompressDialog = listOf(it.file) },
                                        onInfo = { inspectFile = it.file },
                                        onTag = { tagTargetFile = it.file },
                                        onEncrypt = { cryptoTargetFile = it.file },
                                        onShare = { FileOpsEngine.shareFile(context, it.file) },
                                        onOpenWith = { FileOpsEngine.openWithExternalApp(context, it.file) },
                                        onDelete = { TrashManager.moveToTrash(it.file); refreshTick++ }
                                    )
                                    if (dualPane) {
                                        HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                                        DualPaneHeader(
                                            secondPanePath = secondPanePath,
                                            selectedCount = selectedPaths.size,
                                            onUp = { File(secondPanePath).parentFile?.let { secondPanePath = it.absolutePath } },
                                            onCopyToPane2 = {
                                                val sel = selectedPaths.map { File(it) }
                                                selectedPaths = emptySet()
                                                scope.launch(Dispatchers.IO) {
                                                    FileOpsEngine.runTransfer(sel, File(secondPanePath), false)
                                                    withContext(Dispatchers.Main) { refreshTick++ }
                                                }
                                            },
                                            onMoveToPane2 = {
                                                val sel = selectedPaths.map { File(it) }
                                                selectedPaths = emptySet()
                                                scope.launch(Dispatchers.IO) {
                                                    FileOpsEngine.runTransfer(sel, File(secondPanePath), true)
                                                    withContext(Dispatchers.Main) { refreshTick++ }
                                                }
                                            }
                                        )
                                        FileListPane(
                                            itemsList = secondFilesList,
                                            viewMode = ViewMode.COMPACT,
                                            selectedPaths = emptySet(),
                                            fileTags = emptyMap(),
                                            showThumbnails = settings.showThumbnails,
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            onTap = { if (it.isDirectory) secondPanePath = it.path else openFileSmart(it.file) },
                                            onLongPress = {},
                                            onRename = { showRenameSingle = it.file },
                                            onCompress = { showCompressDialog = listOf(it.file) },
                                            onInfo = { inspectFile = it.file },
                                            onTag = {},
                                            onEncrypt = {},
                                            onShare = { FileOpsEngine.shareFile(context, it.file) },
                                            onOpenWith = { FileOpsEngine.openWithExternalApp(context, it.file) },
                                            onDelete = { TrashManager.moveToTrash(it.file); refreshTick++ }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    if (showCreateDialog) {
        CreateItemDialog(currentDir, { showCreateDialog = false }) { showCreateDialog = false; refreshTick++ }
    }
    showRenameSingle?.let { f ->
        SingleRenameDialog(f, { showRenameSingle = null }) { showRenameSingle = null; selectedPaths = emptySet(); refreshTick++ }
    }
    showCompressDialog?.let { files ->
        CompressArchiveDialog(files, currentDir, scope, { showCompressDialog = null }) { showCompressDialog = null; selectedPaths = emptySet(); refreshTick++ }
    }
    if (showBatchRename) {
        BatchRenameDialog(selectedPaths.map { File(it) }, { showBatchRename = false }) { showBatchRename = false; selectedPaths = emptySet(); refreshTick++ }
    }
    if (showSearchDialog) {
        GlobalSearchDialog(prefs, rootPath, scope, { showSearchDialog = false }) { found ->
            showDashboard = false
            searchResults = found
        }
    }
    if (showSelectionMore && selectedPaths.isNotEmpty()) {
        val selFiles = selectedPaths.map { File(it) }
        AlertDialog(
            onDismissRequest = { showSelectionMore = false },
            title = { Text("${selFiles.size} item(s) actions") },
            text = {
                Column {
                    SelectionActionItem("Compress (ZIP / TAR.GZ)", Icons.Filled.FolderZip, EsColors.ArchiveColor) {
                        showSelectionMore = false; showCompressDialog = selFiles
                    }
                    SelectionActionItem("Batch Rename", Icons.Filled.DriveFileRenameOutline, EsColors.ClassicBlue) {
                        showSelectionMore = false; showBatchRename = true
                    }
                    if (selFiles.size == 1) {
                        val single = selFiles.first()
                        SelectionActionItem("Properties / Hashes / EXIF", Icons.Filled.Info, EsColors.DownloadColor) {
                            showSelectionMore = false; inspectFile = single
                        }
                        SelectionActionItem("Tags & Labels", Icons.Filled.Label, EsColors.ProGoldDark) {
                            showSelectionMore = false; tagTargetFile = single
                        }
                        if (single.isFile) {
                            SelectionActionItem("Encrypt / Decrypt (AES-256)", Icons.Filled.Lock, EsColors.VaultColor) {
                                showSelectionMore = false; cryptoTargetFile = single
                            }
                            SelectionActionItem("Share", Icons.Filled.Share, EsColors.AudioColor) {
                                showSelectionMore = false; FileOpsEngine.shareFile(context, single)
                            }
                        }
                    }
                    SelectionActionItem("Shred Permanently", Icons.Filled.DeleteForever, EsColors.TrashColor) {
                        selFiles.forEach { VaultCryptoEngine.secureShred(it) }
                        showSelectionMore = false; selectedPaths = emptySet(); refreshTick++
                        Toast.makeText(context, "Securely shredded ${selFiles.size} item(s)", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSelectionMore = false }) { Text("Close") } }
        )
    }
    if (showViewSortDialog) {
        ViewAndSortDialog(
            viewMode = viewMode,
            sortField = sortField,
            sortAsc = sortAsc,
            foldersFirst = foldersFirst,
            showHidden = showHidden,
            onViewMode = { viewMode = it; onUpdateSettings(settings.copy(defaultViewMode = it)) },
            onSortField = { sortField = it },
            onSortAsc = { sortAsc = it },
            onFoldersFirst = { foldersFirst = !foldersFirst; onUpdateSettings(settings.copy(foldersFirst = foldersFirst)) },
            onShowHidden = { showHidden = !showHidden; onUpdateSettings(settings.copy(showHidden = showHidden)) },
            onDismiss = { showViewSortDialog = false }
        )
    }
    if (showTabsSheet) {
        TabsManagerSheet(
            tabs = tabs,
            activeIdx = activeTabIdx,
            onSelect = { idx -> activeTabIdx = idx; showDashboard = false; activeCategory = null; searchResults = null },
            onClose = { idx ->
                tabs = tabs.filterIndexed { i, _ -> i != idx }
                activeTabIdx = activeTabIdx.coerceAtMost(tabs.lastIndex)
            },
            onNewTab = {
                tabs = tabs + TabState(UUID.randomUUID().toString(), rootPath, "Storage")
                activeTabIdx = tabs.lastIndex
                showDashboard = false
                activeCategory = null
                searchResults = null
            },
            onHome = { showDashboard = true; activeCategory = null; searchResults = null },
            onDismiss = { showTabsSheet = false }
        )
    }
    inspectFile?.let { f ->
        FilePropertiesDialog(f, scope, onOpenViewer, { inspectFile = null }) { refreshTick++ }
    }
    archiveBrowseFile?.let { arch ->
        ArchiveBrowserDialog(arch, scope, { archiveBrowseFile = null }) { archiveBrowseFile = null; refreshTick++ }
    }
    cryptoTargetFile?.let { f ->
        CryptoFileDialog(f, scope, { cryptoTargetFile = null }) { cryptoTargetFile = null; refreshTick++ }
    }
    tagTargetFile?.let { f ->
        TagAssignDialog(f, prefs, { tagTargetFile = null }) { refreshTick++ }
    }
}

@Composable
private fun SelectionActionItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EsWindowPill(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeBg: Color,
    activeFg: Color,
    inactiveFg: Color,
    onClick: () -> Unit,
    onClose: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) activeBg else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 34.dp)
            .padding(start = 10.dp, end = if (onClose != null) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, null, tint = if (active) activeFg else inactiveFg, modifier = Modifier.size(15.dp))
        Text(
            title,
            color = if (active) activeFg else inactiveFg,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        if (onClose != null) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Close tab",
                tint = (if (active) activeFg else inactiveFg).copy(alpha = 0.8f),
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(2.dp)
            )
        }
    }
}

@Composable
private fun EsBreadcrumbBar(
    currentDir: File,
    rootPath: String,
    isBookmarked: Boolean,
    onNavigate: (String) -> Unit,
    onToggleBookmark: () -> Unit,
    onPinHome: () -> Unit
) {
    val rel = if (currentDir.absolutePath.startsWith(rootPath)) {
        currentDir.absolutePath.removePrefix(rootPath).trim('/')
    } else {
        currentDir.absolutePath.trim('/')
    }
    val isInternal = currentDir.absolutePath.startsWith(rootPath)
    val parts = if (rel.isEmpty()) emptyList() else rel.split("/")

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onNavigate(if (isInternal) rootPath else "/") },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.PhoneAndroid, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isInternal) "Internal" else "Root", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                var acc = if (isInternal) rootPath else ""
                parts.forEachIndexed { idx, p ->
                    acc = "$acc/$p"
                    val target = acc
                    Icon(Icons.Filled.ChevronRight, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(
                        onClick = { onNavigate(target) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            p,
                            fontSize = 12.sp,
                            fontWeight = if (idx == parts.lastIndex) FontWeight.Bold else FontWeight.Normal,
                            color = if (idx == parts.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            IconButton(onClick = onToggleBookmark) {
                Icon(
                    if (isBookmarked) Icons.Filled.Star else Icons.Filled.StarBorder,
                    "Bookmark folder",
                    tint = if (isBookmarked) EsColors.ProGold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPinHome) {
                Icon(Icons.Filled.PushPin, "Pin to Home", modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun DualPaneHeader(
    secondPanePath: String,
    selectedCount: Int,
    onUp: () -> Unit,
    onCopyToPane2: () -> Unit,
    onMoveToPane2: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onUp) { Icon(Icons.Filled.ArrowUpward, "Pane 2 Up") }
            Text(
                "Pane 2: ${File(secondPanePath).name.ifEmpty { "Root" }}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selectedCount > 0) {
                TextButton(onClick = onCopyToPane2) { Text("Copy") }
                Button(onClick = onMoveToPane2, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("Move", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun EsHomeDashboard(
    rootPath: String,
    bookmarks: List<String>,
    recentFiles: List<FileItem>,
    showThumbnails: Boolean,
    onOpenStorage: () -> Unit,
    onOpenPath: (String) -> Unit,
    onOpenCategory: (SmartCategory) -> Unit,
    onOpenFile: (File) -> Unit,
    onOpenTool: (String) -> Unit
) {
    val (total, free) = remember { StorageAnalyzerEngine.getStatFs() }
    val used = total - free
    val pct = if (total > 0) used.toFloat() / total else 0f

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Signature ES Storage Gauge Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenStorage)
                    .testTag("internal_storage_card"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        EsStorageRingGauge(usedRatio = pct, size = 86.dp, strokeWidth = 9.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Internal Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                "${FileOpsEngine.formatSize(used)} / ${FileOpsEngine.formatSize(total)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${FileOpsEngine.formatSize(free)} available",
                                style = MaterialTheme.typography.labelLarge,
                                color = EsColors.AudioColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenStorage,
                            modifier = Modifier.weight(1f).testTag("browse_storage_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.FolderOpen, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Browse Files")
                        }
                        FilledTonalButton(
                            onClick = { onOpenTool("analyzer") },
                            modifier = Modifier.weight(1f).testTag("clean_analyze_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.CleaningServices, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Analyze")
                        }
                    }
                }
            }
        }

        // Signature ES Colorful 3x3 Category Grid
        item {
            SectionHeader("LIBRARY", "Tap to filter storage")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmartCategory.entries.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { cat ->
                            EsCategoryTile(
                                category = cat,
                                onClick = { onOpenCategory(cat) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Quick Bookmarks Strip
        if (bookmarks.isNotEmpty()) {
            item {
                SectionHeader("QUICK ACCESS", "Pinned folders")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(bookmarks) { bm ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onOpenPath(bm) }
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Folder, null, tint = EsColors.FolderAmber, modifier = Modifier.size(18.dp))
                                Text(File(bm).name.ifEmpty { "Internal" }, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // Premium Tools Suite (2-col)
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("PREMIUM SUITE", null)
                ProBadge("ALL UNLOCKED")
            }
            Spacer(Modifier.height(8.dp))
            val tools = listOf(
                ToolEntry("analyzer", "Space Analyzer", "Duplicates & junk", Icons.Filled.PieChart, EsColors.ArchiveColor, true),
                ToolEntry("vault", "AES-256 Vault", "Encrypted locker", Icons.Filled.Lock, EsColors.VaultColor, true),
                ToolEntry("apps", "App Manager", "Backup & APK", Icons.Filled.Apps, EsColors.ApkColor, true),
                ToolEntry("network", "Remote / Wi-Fi", "PC, SMB, FTP", Icons.Filled.Wifi, EsColors.NetworkColor, true),
                ToolEntry("trash", "Recycle Bin", "30-day restore", Icons.Filled.Delete, EsColors.TrashColor, false),
                ToolEntry("sync", "Folder Sync", "Compare & mirror", Icons.Filled.CompareArrows, EsColors.SyncColor, true),
                ToolEntry("system", "USB / Root", "OTG & shell", Icons.Filled.Usb, EsColors.RootColor, true),
                ToolEntry("settings", "Themes & Lock", "Customize ES", Icons.Filled.Palette, EsColors.ClassicBlue, false)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tools.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { t ->
                            EsToolShortcutTile(
                                title = t.title,
                                subtitle = t.subtitle,
                                icon = t.icon,
                                tint = t.tint,
                                isPro = t.isPro,
                                onClick = { onOpenTool(t.route) },
                                modifier = Modifier.weight(1f).testTag("tool_${t.route}")
                            )
                        }
                    }
                }
            }
        }

        // Logger / Recently Opened Files
        if (recentFiles.isNotEmpty()) {
            item {
                SectionHeader("RECENT ACTIVITY", "Logger")
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                ) {
                    Column {
                        recentFiles.take(5).forEachIndexed { i, f ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenFile(f.file) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FileThumbnail(f, showThumbnails, size = 38.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(f.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${FileOpsEngine.formatSize(f.size)} • ${f.file.parentFile?.name ?: ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (i < minOf(recentFiles.size, 5) - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

private data class ToolEntry(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
    val isPro: Boolean
)

@Composable
private fun SectionHeader(title: String, meta: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 0.8.sp
        )
        if (!meta.isNullOrEmpty()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
    showThumbnails: Boolean,
    modifier: Modifier,
    onTap: (FileItem) -> Unit,
    onLongPress: (FileItem) -> Unit,
    onRename: (FileItem) -> Unit,
    onCompress: (FileItem) -> Unit,
    onInfo: (FileItem) -> Unit,
    onTag: (FileItem) -> Unit,
    onEncrypt: (FileItem) -> Unit,
    onShare: (FileItem) -> Unit,
    onOpenWith: (FileItem) -> Unit,
    onDelete: (FileItem) -> Unit
) {
    if (itemsList.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("This folder is empty", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Tap New in the toolbar to create a folder or file", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val fmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    if (viewMode == ViewMode.GRID) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(itemsList, key = { it.path }) { item ->
                val sel = item.path in selectedPaths
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        if (sel) 1.5.dp else 1.dp,
                        if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(onClick = { onTap(item) }, onLongClick = { onLongPress(item) })
                ) {
                    Box {
                        Column(
                            Modifier.fillMaxWidth().padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FileThumbnail(item, showThumbnails, size = 54.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                item.name,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                if (item.isDirectory) "${item.childCount} items" else FileOpsEngine.formatSize(item.size),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        if (sel) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    } else {
        LazyColumn(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
            items(itemsList, key = { it.path }) { item ->
                val sel = item.path in selectedPaths
                val tags = fileTags[item.path].orEmpty()
                var menuOpen by remember { mutableStateOf(false) }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else Color.Transparent)
                        .combinedClickable(onClick = { onTap(item) }, onLongClick = { onLongPress(item) })
                        .padding(start = 12.dp, end = 2.dp, top = if (viewMode == ViewMode.COMPACT) 6.dp else 9.dp, bottom = if (viewMode == ViewMode.COMPACT) 6.dp else 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        FileThumbnail(item, showThumbnails, size = if (viewMode == ViewMode.COMPACT) 32.dp else 44.dp)
                        if (sel) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Check, "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = if (viewMode == ViewMode.COMPACT) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        val subLeft = if (item.isDirectory) "${item.childCount} items" else FileOpsEngine.formatSize(item.size)
                        val dateStr = fmt.format(Date(item.lastModified))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "$subLeft  •  $dateStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            if (tags.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        tags.first(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, "More actions", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) }, onClick = { menuOpen = false; onRename(item) })
                            DropdownMenuItem(text = { Text("Compress (ZIP / TAR.GZ)") }, leadingIcon = { Icon(Icons.Filled.FolderZip, null) }, onClick = { menuOpen = false; onCompress(item) })
                            DropdownMenuItem(text = { Text("Properties / Hashes / EXIF") }, leadingIcon = { Icon(Icons.Filled.Info, null) }, onClick = { menuOpen = false; onInfo(item) })
                            DropdownMenuItem(text = { Text("Tags & Labels") }, leadingIcon = { Icon(Icons.Filled.Label, null) }, onClick = { menuOpen = false; onTag(item) })
                            if (!item.isDirectory) {
                                DropdownMenuItem(text = { Text("Encrypt / Decrypt") }, leadingIcon = { Icon(Icons.Filled.Lock, null) }, onClick = { menuOpen = false; onEncrypt(item) })
                                DropdownMenuItem(text = { Text("Open With...") }, leadingIcon = { Icon(Icons.Filled.OpenInNew, null) }, onClick = { menuOpen = false; onOpenWith(item) })
                                DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Filled.Share, null) }, onClick = { menuOpen = false; onShare(item) })
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Move to Recycle Bin", color = EsColors.TrashColor) },
                                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = EsColors.TrashColor) },
                                onClick = { menuOpen = false; onDelete(item) }
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(start = 68.dp))
            }
        }
    }
}
