package com.myapps.apexfiles.ui.apps

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myapps.apexfiles.data.InstalledAppInfo
import com.myapps.apexfiles.engine.AppManagerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AppListItem(val info: InstalledAppInfo, val icon: ImageBitmap?)

data class AppManagerUiState(
    val apps: List<AppListItem> = emptyList(),
    val loading: Boolean = true,
    val includeSystem: Boolean = false,
    val query: String = "",
    val message: String? = null
)

class AppManagerViewModel(app: Application) : AndroidViewModel(app) {

    private val _uiState = MutableStateFlow(AppManagerUiState())
    val uiState: StateFlow<AppManagerUiState> = _uiState.asStateFlow()

    val filteredApps: List<AppListItem>
        get() {
            val q = _uiState.value.query.trim().lowercase()
            if (q.isEmpty()) return _uiState.value.apps
            return _uiState.value.apps.filter {
                it.info.appName.lowercase().contains(q) || it.info.packageName.lowercase().contains(q)
            }
        }

    init {
        load(includeSystem = false)
    }

    fun load(includeSystem: Boolean) {
        _uiState.value = _uiState.value.copy(loading = true, includeSystem = includeSystem)
        viewModelScope.launch {
            val context = getApplication<Application>()
            val apps = withContext(Dispatchers.IO) {
                AppManagerEngine.listInstalledApps(context, includeSystem).map { info ->
                    AppListItem(info, loadIcon(context, info))
                }
            }
            _uiState.value = _uiState.value.copy(apps = apps, loading = false)
        }
    }

    private fun loadIcon(context: Application, info: InstalledAppInfo): ImageBitmap? = runCatching {
        val pm = context.packageManager
        val drawable = pm.getApplicationIcon(info.packageName)
        val bitmap = drawableToBitmap(drawable)
        bitmap?.asImageBitmap()
    }.getOrNull()

    private fun drawableToBitmap(drawable: Drawable): Bitmap? = when (drawable) {
        is BitmapDrawable -> drawable.bitmap
        else -> {
            val width = drawable.intrinsicWidth.coerceAtLeast(1)
            val height = drawable.intrinsicHeight.coerceAtLeast(1)
            try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    Canvas(bitmap).also { canvas ->
                        drawable.setBounds(0, 0, canvas.width, canvas.height)
                        drawable.draw(canvas)
                    }
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    fun setQuery(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
    }

    fun backupApk(item: AppListItem) {
        viewModelScope.launch {
            val dest = withContext(Dispatchers.IO) {
                runCatching { AppManagerEngine.backupApk(item.info) }.getOrNull()
            }
            _uiState.value = _uiState.value.copy(
                message = if (dest != null) "APK saved to ${dest.absolutePath}" else "Backup failed"
            )
        }
    }

    fun uninstall(item: AppListItem) {
        AppManagerEngine.uninstallApp(getApplication(), item.info.packageName)
    }

    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }
}
