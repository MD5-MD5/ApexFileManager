package com.myapps.apexfiles

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.data.ThemeMode
import com.myapps.apexfiles.ui.screens.*
import com.myapps.apexfiles.ui.theme.ApexTheme
import com.myapps.apexfiles.ui.theme.EsColors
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
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = PrefsStore(this)
        val startPath = intent?.getStringExtra("open_path")

        setContent {
            var settings by remember { mutableStateOf(prefs.loadSettings()) }
            var unlocked by remember { mutableStateOf(!settings.appLockEnabled) }
            var activeRoute by remember { mutableStateOf("explorer") }
            var viewerTarget by remember { mutableStateOf<Pair<File, ViewerType>?>(null) }
            var explorerJumpPath by remember { mutableStateOf(startPath) }
            val isDark = settings.themeMode != ThemeMode.LIGHT

            ApexTheme(settings = settings) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
                            darkTheme = isDark,
                            onClose = { viewerTarget = null }
                        )
                        else -> when (activeRoute) {
                            "analyzer" -> StorageAnalyzerScreen(
                                darkTheme = isDark,
                                onBack = { activeRoute = "explorer" },
                                onOpenDir = { p -> explorerJumpPath = p; activeRoute = "explorer" }
                            )
                            "vault" -> VaultScreen(darkTheme = isDark, onBack = { activeRoute = "explorer" })
                            "apps" -> AppManagerScreen(darkTheme = isDark, onBack = { activeRoute = "explorer" })
                            "network" -> NetworkScreen(prefs, settings, darkTheme = isDark, onBack = { activeRoute = "explorer" })
                            "trash" -> TrashScreen(darkTheme = isDark, onBack = { activeRoute = "explorer" })
                            "sync" -> FolderSyncScreen(darkTheme = isDark, onBack = { activeRoute = "explorer" })
                            "system" -> SystemToolsScreen(
                                usbUri = usbTreeUri,
                                onPickUsb = { usbPicker.launch(null) },
                                darkTheme = isDark,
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
                                onNavigateTool = { route -> activeRoute = route },
                                onUpdateSettings = { s -> settings = s; prefs.saveSettings(s) }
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
            .setTitle("Unlock Apex ES Pro")
            .setSubtitle("Authenticate with fingerprint or device credential")
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun PermissionGateScreen(onGrant: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(EsColors.ClassicBlueDark, EsColors.ClassicBlue, MaterialTheme.colorScheme.background))
            )
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp
        ) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(EsColors.ClassicBlue, EsColors.ClassicBlueLight))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.FolderSpecial, null, modifier = Modifier.size(40.dp), tint = Color.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Apex ES", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    ProBadge("PRO")
                }
                Text(
                    "All Files Access Required",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Grant storage access to unlock dual-pane browsing, Space Analyzer, AES-256 Vault, Recycle Bin, Wi-Fi PC transfer, and archive extraction.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PermissionFeatureRow("Dual-pane & multi-tab file explorer")
                    PermissionFeatureRow("Space analyzer, duplicates & junk cleaner")
                    PermissionFeatureRow("Wi-Fi PC server, SMB, FTP, SFTP & WebDAV")
                    PermissionFeatureRow("ZIP/7Z/TAR.GZ, AES-256 Vault & App Manager")
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onGrant,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Security, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Grant All Files Access", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PermissionFeatureRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.CheckCircle, null, tint = EsColors.AudioColor, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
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
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(74.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Fingerprint, null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Apex ES Locked", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            ProBadge("PRO")
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it; err = false },
            label = { Text("Enter PIN") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp)
        )
        if (err) Text("Incorrect PIN", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = {
                if (pinHash.isEmpty() || hashFn(pin) == pinHash) onUnlocked() else err = true
            }) { Text("Unlock") }
            FilledTonalButton(onClick = onBiometric) { Text("Fingerprint") }
        }
    }
}
