package com.myapps.apexfiles

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.ui.screens.*
import com.myapps.apexfiles.ui.theme.ApexTheme
import com.myapps.apexfiles.ui.viewers.BuiltInViewerScreen
import com.myapps.apexfiles.ui.viewers.ViewerType
import java.io.File

class MainActivity : FragmentActivity() {

    private var usbTreeUri by mutableStateOf<Uri?>(null)
    private var hasAllFiles by mutableStateOf(false)

    private val usbPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            usbTreeUri = uri
        }
    }

    override fun onResume() {
        super.onResume()
        hasAllFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = PrefsStore(this)
        val startPath = intent?.getStringExtra("open_path")

        setContent {
            var settings by remember { mutableStateOf(prefs.loadSettings()) }
            var unlocked by remember { mutableStateOf(!settings.appLockEnabled) }
            var activeRoute by remember { mutableStateOf("explorer") }
            var viewerTarget by remember { mutableStateOf<Pair<File, ViewerType>?>(null) }
            var explorerJumpPath by remember { mutableStateOf(startPath) }

            ApexTheme(settings = settings) {
                Surface(Modifier.fillMaxSize()) {
                    when {
                        !hasAllFiles -> PermissionGateScreen {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
                                startActivity(i)
                            }
                        }
                        !unlocked -> AppLockGateScreen(
                            pinHash = settings.pinHash,
                            hashFn = { prefs.hashPin(it) },
                            onBiometric = { launchBiometric { unlocked = true } },
                            onUnlocked = { unlocked = true }
                        )
                        viewerTarget != null -> BuiltInViewerScreen(
                            file = viewerTarget!!.first,
                            type = viewerTarget!!.second,
                            onClose = { viewerTarget = null }
                        )
                        else -> when (activeRoute) {
                            "analyzer" -> StorageAnalyzerScreen(
                                onBack = { activeRoute = "explorer" },
                                onOpenDir = { p -> explorerJumpPath = p; activeRoute = "explorer" }
                            )
                            "vault" -> VaultScreen(onBack = { activeRoute = "explorer" })
                            "apps" -> AppManagerScreen(onBack = { activeRoute = "explorer" })
                            "network" -> NetworkScreen(prefs, settings, onBack = { activeRoute = "explorer" })
                            "trash" -> TrashScreen(onBack = { activeRoute = "explorer" })
                            "sync" -> FolderSyncScreen(onBack = { activeRoute = "explorer" })
                            "system" -> SystemToolsScreen(
                                usbUri = usbTreeUri,
                                onPickUsb = { usbPicker.launch(null) },
                                onBack = { activeRoute = "explorer" }
                            )
                            "settings" -> SettingsScreen(
                                prefs = prefs,
                                settings = settings,
                                onUpdate = { s -> settings = s; prefs.saveSettings(s) },
                                onBack = { activeRoute = "explorer" }
                            )
                            else -> ExplorerScreen(
                                prefs = prefs,
                                settings = settings,
                                initialPath = explorerJumpPath,
                                onOpenViewer = { f, t -> viewerTarget = f to t },
                                onNavigateTool = { route -> activeRoute = route }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun launchBiometric(onSuccess: () -> Unit) {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                Toast.makeText(this@MainActivity, errString, Toast.LENGTH_SHORT).show()
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Apex File Manager")
            .setSubtitle("Authenticate with fingerprint or device credential")
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun PermissionGateScreen(onGrant: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Folder, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("All Files Access Required", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Apex File Manager needs Android's All Files Access permission to manage your local storage, archives, and recycle bin.")
        Spacer(Modifier.height(20.dp))
        Button(onClick = onGrant) { Text("Grant All Files Access") }
    }
}

@Composable
private fun AppLockGateScreen(
    pinHash: String,
    hashFn: (String) -> String,
    onBiometric: () -> Unit,
    onUnlocked: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { onBiometric() }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("Apex File Manager Locked", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = pin, onValueChange = { pin = it; err = false }, label = { Text("Enter PIN") }, singleLine = true)
        if (err) Text("Incorrect PIN", color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                if (pinHash.isEmpty() || hashFn(pin) == pinHash) onUnlocked() else err = true
            }) { Text("Unlock") }
            FilledTonalButton(onClick = onBiometric) { Text("Fingerprint") }
        }
    }
}
