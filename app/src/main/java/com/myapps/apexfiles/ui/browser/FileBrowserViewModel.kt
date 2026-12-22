package com.myapps.apexfiles.ui.browser

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.data.FileItem
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.data.SortField
import com.myapps.apexfiles.data.TransferJob
import com.myapps.apexfiles.data.ViewMode
import com.myapps.apexfiles.engine.ArchiveEngine
import com.myapps.apexfiles.engine.FileOpsEngine
import com.myapps.apexfiles.engine.TrashManager
import com.myapps.apexfiles.engine.VaultCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class Clipboard(val files: List<File>, val isMove: Boolean)

data class PaneState(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val items: List<FileItem> = emptyList(),
    val loading: Boolean = true
)

data class BrowserTab(val id: String = UUID.randomUUID().toString(), val panes: List<PaneState>)

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab(panes = listOf(PaneState(path = Environment.getExternalStorageDirectory().absolutePath)))),
    val activeTabIndex: Int = 0,
    val activePaneIndex: Int = 0,
    val dualPane: Boolean = false,
    val sortField: SortField = SortField.NAME,
    val sortAscending: Boolean = true,
    val viewMode: ViewMode = ViewMode.LIST,
    val showHidden: Boolean = false,
    val selection: Set<String> = emptySet(),
    val clipboard: Clipboard? = null,
    val searchActive: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<FileItem>? = null,
    val searching: Boolean = false,
    val message: String? = null
) {
    val activeTab: BrowserTab? get() = tabs.getOrNull(activeTabIndex)
    val activePane: PaneState? get() = activeTab?.panes?.getOrNull(activePaneIndex)
    val secondPane: PaneState? get() = if (dualPane) activeTab?.panes?.getOrNull(1) else null
    val currentPath: String get() = activePane?.path ?: ""
    val currentItems: List<FileItem> get() = activePane?.items ?: emptyList()
    val currentLoading: Boolean get() = activePane?.loading ?: true
}

class FileBrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = PrefsStore(app)
    private val rootPath = Environment.getExternalStorageDirectory().absolutePath

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            viewMode = prefs.loadSettings().defaultViewMode,
            showHidden = prefs.loadSettings().showHidden
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    val jobs: StateFlow<List<TransferJob>> = FileOpsEngine.jobs

    val currentDir: File get() = File(_uiState.value.currentPath)

    init {
        loadPane(0, 0, rootPath)
    }

    // ---------- Tabs ----------

    fun addTab() {
        _uiState.update { state ->
            val tab = BrowserTab(panes = listOf(PaneState(path = rootPath)))
            state.copy(tabs = state.tabs + tab, activeTabIndex = state.tabs.size, selection = emptySet())
        }
        loadPane(_uiState.value.activeTabIndex, 0, rootPath)
    }

    fun closeTab(index: Int) {
        _uiState.update { state ->
            if (state.tabs.size <= 1) return@update state
            val tabs = state.tabs.toMutableList().apply { removeAt(index) }
            val active = when {
                index < state.activeTabIndex -> state.activeTabIndex - 1
                index == state.activeTabIndex -> (index - 1).coerceAtLeast(0)
                else -> state.activeTabIndex
            }
            state.copy(tabs = tabs, activeTabIndex = active.coerceIn(0, tabs.lastIndex), selection = emptySet())
        }
    }

    fun setActiveTab(index: Int) {
        _uiState.update { it.copy(activeTabIndex = index, activePaneIndex = 0, selection = emptySet()) }
    }

    // ---------- Panes ----------

    fun openPath(path: String) = openPathInPane(_uiState.value.activePaneIndex, path)

    fun openPathInPane(paneIndex: Int, path: String) {
        _uiState.update { it.copy(selection = emptySet(), searchActive = false, searchResults = null, searchQuery = "") }
        loadPane(_uiState.value.activeTabIndex, paneIndex, path)
    }

    fun setActivePane(index: Int) {
        _uiState.update { it.copy(activePaneIndex = index, selection = emptySet()) }
    }

    fun toggleDualPane() {
        _uiState.update { state ->
            val tab = state.activeTab ?: return@update state
            if (state.dualPane) {
                state.copy(dualPane = false, activePaneIndex = 0, selection = emptySet())
            } else {
                val panes = if (tab.panes.size > 1) tab.panes else tab.panes + PaneState(path = rootPath)
                val tabs = state.tabs.toMutableList()
                tabs[state.activeTabIndex] = tab.copy(panes = panes)
                state.copy(tabs = tabs, dualPane = true)
            }
        }
        val state = _uiState.value
        if (state.dualPane && state.secondPane?.items?.isEmpty() == true && state.secondPane?.loading == true) {
            loadPane(state.activeTabIndex, 1, state.secondPane?.path ?: rootPath)
        }
    }

    fun navigateUp() = navigateUpInPane(_uiState.value.activePaneIndex)

    fun navigateUpInPane(paneIndex: Int) {
        val tab = _uiState.value.activeTab ?: return
        val pane = tab.panes.getOrNull(paneIndex) ?: return
        pane.path.let { path -> File(path).parentFile?.let { openPathInPane(paneIndex, it.absolutePath) } }
    }

    fun canNavigateUp(): Boolean = File(_uiState.value.currentPath).absolutePath != rootPath

    fun canNavigateUpInPane(paneIndex: Int): Boolean {
        val pane = _uiState.value.activeTab?.panes?.getOrNull(paneIndex) ?: return false
        return File(pane.path).absolutePath != rootPath
    }

    fun refresh() {
        val state = _uiState.value
        state.activeTab?.panes?.forEachIndexed { index, pane -> loadPane(state.activeTabIndex, index, pane.path) }
    }

    private fun loadPane(tabIndex: Int, paneIndex: Int, path: String) {
        updatePane(tabIndex, paneIndex) { it.copy(path = path, loading = true, items = emptyList()) }
        viewModelScope.launch {
            val state = _uiState.value
            val items = withContext(Dispatchers.IO) {
                FileOpsEngine.listDirectory(File(path), state.showHidden, state.sortField, state.sortAscending)
            }
            updatePane(tabIndex, paneIndex) { it.copy(items = items, loading = false) }
        }
    }

    private fun updatePane(tabIndex: Int, paneIndex: Int, transform: (PaneState) -> PaneState) {
        _uiState.update { state ->
            val tabs = state.tabs.toMutableList()
            val tab = tabs.getOrNull(tabIndex) ?: return@update state
            val panes = tab.panes.toMutableList()
            if (paneIndex !in panes.indices) return@update state
            panes[paneIndex] = transform(panes[paneIndex])
            tabs[tabIndex] = tab.copy(panes = panes)
            state.copy(tabs = tabs)
        }
    }

    // ---------- View options ----------

    fun setSort(field: SortField) {
        _uiState.update { it.copy(sortField = field) }
        refresh()
    }

    fun toggleSortDirection() {
        _uiState.update { it.copy(sortAscending = !it.sortAscending) }
        refresh()
    }

    fun setViewMode(mode: ViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
        prefs.saveSettings(prefs.loadSettings().copy(defaultViewMode = mode))
    }

    fun toggleShowHidden() {
        _uiState.update { it.copy(showHidden = !it.showHidden) }
        prefs.saveSettings(prefs.loadSettings().copy(showHidden = _uiState.value.showHidden))
        refresh()
    }

    // ---------- Selection ----------

    fun toggleSelection(path: String) {
        _uiState.update { state ->
            val selection = state.selection.toMutableSet()
            if (!selection.add(path)) selection.remove(path)
            state.copy(selection = selection)
        }
    }

    fun selectAll() {
        _uiState.update { state ->
            val all = state.activeTab?.panes?.flatMap { it.items } ?: emptyList()
            state.copy(selection = all.map { it.path }.toSet())
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selection = emptySet()) }
    }

    fun selectedFiles(): List<File> {
        val state = _uiState.value
        val all = state.activeTab?.panes?.flatMap { it.items } ?: emptyList()
        return all.filter { it.path in state.selection }.map { it.file }
    }

    fun selectedItems(): List<FileItem> {
        val state = _uiState.value
        val all = state.activeTab?.panes?.flatMap { it.items } ?: emptyList()
        return all.filter { it.path in state.selection }
    }

    // ---------- Clipboard & operations ----------

    fun copySelected() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        _uiState.update { it.copy(clipboard = Clipboard(files, isMove = false), selection = emptySet()) }
        _uiState.update { it.copy(message = "${files.size} item(s) copied") }
    }

    fun cutSelected() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        _uiState.update { it.copy(clipboard = Clipboard(files, isMove = true), selection = emptySet()) }
        _uiState.update { it.copy(message = "${files.size} item(s) cut") }
    }

    fun clearClipboard() {
        _uiState.update { it.copy(clipboard = null) }
    }

    fun paste() = pasteInto(currentDir)

    fun pasteIntoSecondPane() {
        val second = _uiState.value.secondPane ?: return
        pasteInto(File(second.path))
    }

    private fun pasteInto(dest: File) {
        val clipboard = _uiState.value.clipboard ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                FileOpsEngine.runTransfer(clipboard.files, dest, clipboard.isMove)
            }
            if (clipboard.isMove) _uiState.update { it.copy(clipboard = null) }
            _uiState.update { it.copy(message = "Paste complete") }
            refresh()
        }
    }

    fun deleteSelected() {
        val files = selectedFiles()
        if (files.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                files.forEach { TrashManager.moveToTrash(it) }
            }
            _uiState.update { it.copy(selection = emptySet(), message = "${files.size} item(s) moved to trash") }
            refresh()
        }
    }

    fun rename(file: File, newName: String) {
        if (newName.isBlank() || newName == file.name) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val target = File(file.parentFile, newName)
                when {
                    target.exists() -> "A file with that name already exists"
                    !file.renameTo(target) -> "Could not rename"
                    else -> null
                }
            }
            _uiState.update { it.copy(message = result ?: "Renamed") }
            refresh()
        }
    }

    fun createFolder(name: String) = create(name, isDirectory = true)

    fun createFile(name: String) = create(name, isDirectory = false)

    private fun create(name: String, isDirectory: Boolean) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val target = File(currentDir, name)
                when {
                    target.exists() -> "Already exists"
                    isDirectory -> if (target.mkdirs()) null else "Could not create folder"
                    else -> if (target.createNewFile()) null else "Could not create file"
                }
            }
            _uiState.update { it.copy(message = result ?: "Created $name") }
            refresh()
        }
    }

    fun batchRename(files: List<File>, find: String, replace: String, addNumbering: Boolean) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                val pairs = FileOpsEngine.batchRenamePreview(files, "", "", find, replace, false, addNumbering, 0)
                FileOpsEngine.executeBatchRename(pairs)
            }
            _uiState.update { it.copy(selection = emptySet(), message = "Renamed $count item(s)") }
            refresh()
        }
    }

    fun compressSelected(name: String) {
        val files = selectedFiles()
        if (files.isEmpty() || name.isBlank()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = FileOpsEngine.uniqueTarget(currentDir, name)
                    ArchiveEngine.createZip(files, out)
                    "Created ${out.name}"
                }.getOrElse { "Compression failed: ${it.message}" }
            }
            _uiState.update { it.copy(selection = emptySet(), message = result) }
            refresh()
        }
    }

    fun moveToVault(files: List<File>, password: String) {
        val targets = files.filter { it.isFile }
        if (targets.isEmpty() || password.isBlank()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                targets.forEach { VaultCryptoEngine.moveToVault(getApplication(), it, password) }
            }
            _uiState.update { it.copy(selection = emptySet(), message = "Moved ${targets.size} file(s) to vault") }
            refresh()
        }
    }

    // ---------- Search ----------

    fun startSearch() {
        _uiState.update { it.copy(searchActive = true, searchResults = emptyList()) }
    }

    fun closeSearch() {
        _uiState.update { it.copy(searchActive = false, searchQuery = "", searchResults = null, searching = false) }
    }

    private var searchJob: kotlinx.coroutines.Job? = null

    fun search(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), searching = false) }
            return
        }
        _uiState.update { it.copy(searching = true) }
        searchJob = viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                FileOpsEngine.searchFiles(File(rootPath), query, maxResults = 200)
            }
            _uiState.update { it.copy(searchResults = results, searching = false) }
        }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
