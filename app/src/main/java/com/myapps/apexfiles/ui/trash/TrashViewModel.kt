package com.myapps.apexfiles.ui.trash

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.data.TrashEntry
import com.myapps.apexfiles.engine.TrashManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TrashUiState(
    val entries: List<TrashEntry> = emptyList(),
    val loading: Boolean = true
)

class TrashViewModel(app: Application) : AndroidViewModel(app) {

    private val _uiState = MutableStateFlow(TrashUiState())
    val uiState: StateFlow<TrashUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _uiState.value = _uiState.value.copy(loading = true)
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) { TrashManager.listTrash() }
            _uiState.value = TrashUiState(entries = entries, loading = false)
        }
    }

    fun restore(entry: TrashEntry) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { TrashManager.restore(entry) }
            refresh()
        }
    }

    fun deleteForever(entry: TrashEntry) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { TrashManager.deletePermanently(entry) }
            refresh()
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { TrashManager.emptyTrash() }
            refresh()
        }
    }
}
