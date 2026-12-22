package com.myapps.apexfiles.ui.home

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.engine.StorageAnalyzerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class HomeUiState(
    val totalBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val bookmarks: List<String> = emptyList(),
    val categories: List<CategoryShortcut> = emptyList()
)

data class CategoryShortcut(val label: String, val folderName: String)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = PrefsStore(app)
    private val root = Environment.getExternalStorageDirectory()

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val categories = listOf(
        CategoryShortcut("Downloads", "Download"),
        CategoryShortcut("Images", "DCIM"),
        CategoryShortcut("Videos", "Movies"),
        CategoryShortcut("Audio", "Music"),
        CategoryShortcut("Documents", "Documents"),
        CategoryShortcut("Pictures", "Pictures")
    )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val (total, free) = withContext(Dispatchers.IO) { StorageAnalyzerEngine.getStatFs() }
            _uiState.value = HomeUiState(
                totalBytes = total,
                freeBytes = free,
                bookmarks = withContext(Dispatchers.IO) { prefs.getBookmarks() },
                categories = categories
            )
        }
    }

    fun bookmarkPath(index: Int): String = _uiState.value.bookmarks.getOrElse(index) { root.absolutePath }

    fun categoryPath(category: CategoryShortcut): String = File(root, category.folderName).absolutePath
}
