package com.myapps.apexfiles.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.myapps.apexfiles.data.AppSettings
import com.myapps.apexfiles.data.PrefsStore
import com.myapps.apexfiles.data.ThemeMode
import com.myapps.apexfiles.data.ViewMode
import com.myapps.apexfiles.ui.theme.AccentPalettes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSettingsChange: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            SectionTitle("Appearance")
            Text("Theme", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            ThemeMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSettingsChange(settings.copy(themeMode = mode)) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = settings.themeMode == mode, onClick = { onSettingsChange(settings.copy(themeMode = mode)) })
                    Spacer(Modifier.width(8.dp))
                    Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dynamic color (Material You)", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.useDynamicColor,
                    onCheckedChange = { onSettingsChange(settings.copy(useDynamicColor = it)) }
                )
            }
            Text("Accent color", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp))
            Row(Modifier.padding(top = 8.dp)) {
                AccentPalettes.forEachIndexed { index, (name, color) ->
                    androidx.compose.material3.Surface(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(36.dp)
                            .clickable { onSettingsChange(settings.copy(accentIndex = index, useDynamicColor = false)) },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = color
                    ) {
                        if (settings.accentIndex == index && !settings.useDynamicColor) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = name,
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle("Browser")
            Text("Default view", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            listOf(ViewMode.LIST to "List", ViewMode.GRID to "Grid").forEach { (mode, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSettingsChange(settings.copy(defaultViewMode = mode)) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = settings.defaultViewMode == mode, onClick = { onSettingsChange(settings.copy(defaultViewMode = mode)) })
                    Spacer(Modifier.width(8.dp))
                    Text(label)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Show hidden files by default", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.showHidden,
                    onCheckedChange = { onSettingsChange(settings.copy(showHidden = it)) }
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle("Security")
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("App lock (PIN)", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.appLockEnabled,
                    onCheckedChange = { requested ->
                        if (requested && settings.pinHash.isEmpty()) {
                            pinInput = ""
                            showPinDialog = true
                        } else {
                            onSettingsChange(
                                settings.copy(
                                    appLockEnabled = requested,
                                    pinHash = if (requested) settings.pinHash else ""
                                )
                            )
                        }
                    }
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle("Privacy")
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Strict offline mode (blocks network features)", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.strictOfflineMode,
                    onCheckedChange = { onSettingsChange(settings.copy(strictOfflineMode = it)) }
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle("About")
            Text(
                text = "Apex File Manager — private, ad-free, works offline. Your files never leave your device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set app lock PIN") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("PIN (digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val store = PrefsStore(context)
                        onSettingsChange(settings.copy(appLockEnabled = true, pinHash = store.hashPin(pinInput)))
                        showPinDialog = false
                    },
                    enabled = pinInput.length >= 4
                ) { Text("Set PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge)
}
