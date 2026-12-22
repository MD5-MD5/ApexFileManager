package com.myapps.apexfiles.ui.network

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.data.NetworkProfile
import com.myapps.apexfiles.data.NetworkProtocol
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.data.RemoteEntry
import com.myapps.apexfiles.engine.NetworkEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class NetworkUiState(
    val profiles: List<NetworkProfile> = emptyList(),
    val activeProfile: NetworkProfile? = null,
    val currentPath: String = "",
    val initialPath: String = "",
    val entries: List<RemoteEntry> = emptyList(),
    val loading: Boolean = false,
    val message: String? = null,
    val strictOffline: Boolean = false
)

class NetworkViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = PrefsStore(app)

    private val _uiState = MutableStateFlow(NetworkUiState())
    val uiState: StateFlow<NetworkUiState> = _uiState.asStateFlow()

    init {
        loadProfiles()
    }

    fun loadProfiles() {
        viewModelScope.launch {
            val profiles = withContext(Dispatchers.IO) { prefs.getNetworkProfiles() }
            _uiState.value = _uiState.value.copy(
                profiles = profiles,
                strictOffline = prefs.loadSettings().strictOfflineMode
            )
        }
    }

    fun saveProfile(profile: NetworkProfile) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val profiles = prefs.getNetworkProfiles().toMutableList()
                val existing = profiles.indexOfFirst { it.id == profile.id }
                if (existing >= 0) profiles[existing] = profile else profiles.add(profile)
                prefs.saveNetworkProfiles(profiles)
            }
            loadProfiles()
            _uiState.value = _uiState.value.copy(message = "Saved ${profile.name}")
        }
    }

    fun deleteProfile(profile: NetworkProfile) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                prefs.saveNetworkProfiles(prefs.getNetworkProfiles().filter { it.id != profile.id })
            }
            loadProfiles()
        }
    }

    fun newProfile(): NetworkProfile = NetworkProfile(
        id = UUID.randomUUID().toString(),
        name = "",
        protocol = NetworkProtocol.SMB,
        host = "",
        port = 445,
        username = "",
        password = "",
        shareOrPath = "/"
    )

    fun openProfile(profile: NetworkProfile) {
        val initial = when (profile.protocol) {
            NetworkProtocol.SMB -> profile.shareOrPath.substringAfter('/', "")
            else -> "/"
        }
        _uiState.value = _uiState.value.copy(
            activeProfile = profile,
            currentPath = initial,
            initialPath = initial,
            entries = emptyList()
        )
        listRemote()
    }

    fun backToProfiles() {
        _uiState.value = _uiState.value.copy(activeProfile = null, entries = emptyList(), currentPath = "")
    }

    fun navigateTo(path: String) {
        _uiState.value = _uiState.value.copy(currentPath = path)
        listRemote()
    }

    fun navigateUp() {
        val state = _uiState.value
        if (state.currentPath == state.initialPath) return
        val parent = state.currentPath.trim('/').substringBeforeLast('/', "")
        navigateTo(if (parent.isEmpty()) state.initialPath else "$parent/")
    }

    fun canNavigateUp(): Boolean {
        val state = _uiState.value
        return state.currentPath != state.initialPath
    }

    private fun listRemote() {
        val profile = _uiState.value.activeProfile ?: return
        val state = _uiState.value
        _uiState.value = state.copy(loading = true)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { NetworkEngine.listRemote(profile, state.currentPath, state.strictOffline) }
            }
            result.fold(
                onSuccess = { entries ->
                    _uiState.value = _uiState.value.copy(entries = entries, loading = false)
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        message = error.message ?: "Could not list remote location"
                    )
                }
            )
        }
    }

    fun download(entry: RemoteEntry) {
        val profile = _uiState.value.activeProfile ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val destDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
                    val dest = FileOpsUnique(destDir, entry.name)
                    NetworkEngine.downloadRemote(profile, entry.path, dest, _uiState.value.strictOffline)
                    "Downloaded to ${dest.absolutePath}"
                }
            }
            result.fold(
                onSuccess = { message -> _uiState.value = _uiState.value.copy(message = message) },
                onFailure = { error -> _uiState.value = _uiState.value.copy(message = error.message ?: "Download failed") }
            )
        }
    }

    private fun FileOpsUnique(dir: File, name: String): File {
        var file = File(dir, name)
        if (!file.exists()) return file
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (file.exists()) {
            file = File(dir, "${base}_($i)$ext")
            i++
        }
        return file
    }

    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }
}
