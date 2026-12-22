package com.myapps.apexfiles.ui.vault

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.engine.VaultCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class VaultUiState(
    val locked: Boolean = true,
    val entries: List<File> = emptyList(),
    val loading: Boolean = false,
    val message: String? = null
)

class VaultViewModel(app: Application) : AndroidViewModel(app) {

    private var password: String? = null

    private val _uiState = MutableStateFlow(VaultUiState())
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    fun unlock(pwd: String) {
        if (pwd.isBlank()) return
        password = pwd
        loadEntries()
        _uiState.value = _uiState.value.copy(locked = false)
    }

    fun lock() {
        password = null
        _uiState.value = VaultUiState()
    }

    private fun loadEntries() {
        _uiState.value = _uiState.value.copy(loading = true)
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                VaultCryptoEngine.vaultDir(getApplication()).listFiles()
                    ?.filter { it.isFile && it.name.endsWith(".apexvault") }
                    ?.sortedByDescending { it.lastModified() }
                    ?: emptyList()
            }
            _uiState.value = _uiState.value.copy(entries = entries, loading = false)
        }
    }

    fun restore(file: File) {
        val pwd = password ?: return
        viewModelScope.launch {
            val destDir = withContext(Dispatchers.IO) {
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { VaultCryptoEngine.restoreFromVault(file, destDir, pwd) }.getOrNull()
            }
            _uiState.value = _uiState.value.copy(
                message = if (result != null) "Restored to ${result.absolutePath}" else "Restore failed — wrong password?"
            )
            loadEntries()
        }
    }

    fun deleteForever(file: File) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { VaultCryptoEngine.secureShred(file) }
            _uiState.value = _uiState.value.copy(message = "Securely deleted")
            loadEntries()
        }
    }

    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }
}
