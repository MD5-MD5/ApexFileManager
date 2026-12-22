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

data class Clipboard(val files: List<File>, val isMove: Boolean)

data class BrowserUiState(
    val path: String = Environment.getExternalStorageDirectory().absolutePath,
    val items: List<FileItem> = emptyList(),
    val loading: Boolean = true,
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
)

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

    val currentDir: File get() = File(_uiState.value.path)

    init {
        loadDirectory(_uiState.value.path)
    }

    fun openPath(path: String) {
        _uiState.update { it.copy(selection = emptySet(), searchActive = false, searchResults = null, searchQuery = "") }
        loadDirectory(path)
    }

    fun navigateUp() {
        val parent = currentDir.parentFile ?: return
        openPath(parent.absolutePath)
    }

    fun canNavigateUp(): Boolean = currentDir.absolutePath != rootPath

    fun refresh() = loadDirectory(_uiState.value.path)

    private fun loadDirectory(path: String) {
        _uiState.update { it.copy(loading = true, path = path) }
        viewModelScope.launch {
            val state = _uiState.value
            val items = withContext(Dispatchers.IO) {
                FileOpsEngine.listDirectory(File(path), state.showHidden, state.sortField, state.sortAscending)
            }
            _uiState.update { it.copy(items = items, loading = false) }
        }
    }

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

    fun toggleSelection(path: String) {
        _uiState.update { state ->
            val selection = state.selection.toMutableSet()
            if (!selection.add(path)) selection.remove(path)
            state.copy(selection = selection)
        }
    }

    fun selectAll() {
        _uiState.update { it.copy(selection = it.items.map { item -> item.path }.toSet()) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selection = emptySet()) }
    }

    fun selectedFiles(): List<File> =
        _uiState.value.items.filter { it.path in _uiState.value.selection }.map { it.file }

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

    fun paste() {
        val clipboard = _uiState.value.clipboard ?: return
        val dest = currentDir
        _uiState.update { it.copy(loading = true) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                FileOpsEngine.runTransfer(clipboard.files, dest, clipboard.isMove)
            }
            if (clipboard.isMove) _uiState.update { it.copy(clipboard = null) }
            val state = _uiState.value
            val items = withContext(Dispatchers.IO) {
                FileOpsEngine.listDirectory(dest, state.showHidden, state.sortField, state.sortAscending)
            }
            _uiState.update { it.copy(items = items, loading = false, message = "Paste complete") }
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

    fun dismissMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
