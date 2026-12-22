package com.myapps.apexfiles.ui.network

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.engine.WifiHttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WifiServerUiState(
    val running: Boolean = false,
    val url: String = "",
    val port: Int = 8080,
    val password: String = "",
    val qrCode: ImageBitmap? = null,
    val message: String? = null
)

class WifiServerViewModel(app: Application) : AndroidViewModel(app) {

    private val _uiState = MutableStateFlow(WifiServerUiState())
    val uiState: StateFlow<WifiServerUiState> = _uiState.asStateFlow()

    fun setPort(port: Int) {
        _uiState.value = _uiState.value.copy(port = port)
    }

    fun setPassword(password: String) {
        _uiState.value = _uiState.value.copy(password = password)
    }

    fun start() {
        val state = _uiState.value
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val url = WifiHttpServer.start(state.port, state.password)
                    val qr = WifiHttpServer.generateQrBitmap(url, 512).asImageBitmap()
                    url to qr
                }
            }
            result.fold(
                onSuccess = { (url, qr) ->
                    _uiState.value = _uiState.value.copy(running = true, url = url, qrCode = qr)
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(message = "Could not start server: ${error.message}")
                }
            )
        }
    }

    fun stop() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { WifiHttpServer.stop() }
            _uiState.value = _uiState.value.copy(running = false, url = "", qrCode = null)
        }
    }

    override fun onCleared() {
        WifiHttpServer.stop()
        super.onCleared()
    }

    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }
}
