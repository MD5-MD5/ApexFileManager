package com.myapps.apexfiles.ui.archive

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.engine.ArchiveEngine
import com.myapps.apexfiles.engine.ArchiveEntryInfo
import com.myapps.apexfiles.engine.FileOpsEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ArchiveUiState(
    val archiveName: String = "",
    val entries: List<ArchiveEntryInfo> = emptyList(),
    val loading: Boolean = true,
    val message: String? = null
)

class ArchiveBrowserViewModel(app: Application) : AndroidViewModel(app) {

    private var archiveFile: File? = null

    private val _uiState = MutableStateFlow(ArchiveUiState())
    val uiState: StateFlow<ArchiveUiState> = _uiState.asStateFlow()

    fun open(path: String) {
        val file = File(path)
        archiveFile = file
        _uiState.value = _uiState.value.copy(archiveName = file.name, loading = true)
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                runCatching { ArchiveEngine.listArchive(file) }.getOrDefault(emptyList())
            }
            _uiState.value = _uiState.value.copy(entries = entries, loading = false)
        }
    }

    fun extractAll(password: String) {
        val file = archiveFile ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = FileOpsEngine.uniqueTarget(
                        file.parentFile,
                        file.nameWithoutExtension + "_extracted"
                    )
                    ArchiveEngine.extractArchive(file, dest, password.ifEmpty { null })
                    "Extracted to ${dest.absolutePath}"
                }.getOrElse { "Extraction failed: ${it.message}" }
            }
            _uiState.value = _uiState.value.copy(message = result)
        }
    }

    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }
}
