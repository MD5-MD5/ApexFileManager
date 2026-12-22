package com.myapps.apexfiles

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle.Event.ON_RESUME
import androidx.lifecycle.LifecycleEventObserver
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.ui.ApexApp
import com.myapps.apexfiles.ui.core.PermissionGateScreen
import com.myapps.apexfiles.ui.lock.AppLockGateScreen
import com.myapps.apexfiles.ui.theme.ApexTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = PrefsStore(this)
        setContent {
            var settings by remember { mutableStateOf(prefs.loadSettings()) }
            var unlocked by remember { mutableStateOf(!settings.appLockEnabled || settings.pinHash.isEmpty()) }
            LaunchedEffect(settings.appLockEnabled, settings.pinHash) {
                if (!settings.appLockEnabled || settings.pinHash.isEmpty()) unlocked = true
            }
            ApexTheme(settings = settings) {
                val context = LocalContext.current
                var hasAccess by remember { mutableStateOf(hasAllFilesAccess()) }
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == ON_RESUME) hasAccess = hasAllFilesAccess()
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                if (!hasAccess) {
                    PermissionGateScreen(onAccessReady = { hasAccess = true })
                } else if (!unlocked) {
                    AppLockGateScreen(
                        pinHash = settings.pinHash,
                        hashPin = prefs::hashPin,
                        onUnlocked = { unlocked = true }
                    )
                } else {
                    ApexApp(
                        settings = settings,
                        openPath = intent.getStringExtra("open_path"),
                        onOpenPathConsumed = { intent.removeExtra("open_path") },
                        onSettingsChange = { newSettings ->
                            prefs.saveSettings(newSettings)
                            settings = newSettings
                        }
                    )
                }
            }
        }
    }

    private fun hasAllFilesAccess(): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        else -> ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}
