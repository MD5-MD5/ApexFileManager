package com.myapps.apexfiles.ui.analyzer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.data.FileItem
import com.myapps.apexfiles.engine.StorageAnalyzerEngine
import com.myapps.apexfiles.engine.StorageOverview
import com.myapps.apexfiles.engine.TrashManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AnalyzerUiState(
    val loading: Boolean = false,
    val scanned: Boolean = false,
    val overview: StorageOverview? = null,
    val message: String? = null
)

class AnalyzerViewModel(app: Application) : AndroidViewModel(app) {

    private val _uiState = MutableStateFlow(AnalyzerUiState())
    val uiState: StateFlow<AnalyzerUiState> = _uiState.asStateFlow()

    fun scan() {
        if (_uiState.value.loading) return
        _uiState.value = _uiState.value.copy(loading = true)
        viewModelScope.launch {
            val overview = withContext(Dispatchers.IO) {
                runCatching { StorageAnalyzerEngine.analyze() }.getOrNull()
            }
            _uiState.value = AnalyzerUiState(
                loading = false,
                scanned = true,
                overview = overview,
                message = if (overview == null) "Scan failed" else null
            )
        }
    }

    fun deleteFile(item: FileItem) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { TrashManager.moveToTrash(item.file) }
            if (ok) removeFile(item.path)
            _uiState.value = _uiState.value.copy(message = if (ok) "Moved to trash" else "Could not delete")
        }
    }

    fun deleteFolder(folder: File) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { TrashManager.moveToTrash(folder) }
            val overview = _uiState.value.overview
            if (ok && overview != null) {
                _uiState.value = _uiState.value.copy(
                    overview = overview.copy(
                        emptyFolders = overview.emptyFolders.filter { it.absolutePath != folder.absolutePath }
                    )
                )
            }
            _uiState.value = _uiState.value.copy(message = if (ok) "Moved to trash" else "Could not delete")
        }
    }

    private fun removeFile(path: String) {
        val overview = _uiState.value.overview ?: return
        _uiState.value = _uiState.value.copy(
            overview = overview.copy(
                largeFiles = overview.largeFiles.filter { it.path != path },
                oldFiles = overview.oldFiles.filter { it.path != path },
                junkFiles = overview.junkFiles.filter { it.path != path },
                whatsappMedia = overview.whatsappMedia.filter { it.path != path }
            )
        )
    }

    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }
}
