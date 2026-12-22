package com.myapps.apexfiles.ui.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myapps.apexfiles.data.NetworkProfile
import com.myapps.apexfiles.data.NetworkProtocol
import com.myapps.apexfiles.data.RemoteEntry
import com.myapps.apexfiles.ui.core.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkScreen(
    onBack: () -> Unit,
    vm: NetworkViewModel = viewModel()
) {
    val state by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var editingProfile by remember { mutableStateOf<NetworkProfile?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            vm.dismissMessage()
        }
    }

    val profile = state.activeProfile

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(profile?.name ?: "Network") },
                navigationIcon = {
                    IconButton(onClick = { if (profile != null) vm.backToProfiles() else onBack() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (profile != null && vm.canNavigateUp()) {
                        IconButton(onClick = vm::navigateUp) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Up")
                        }
                    }
                    if (profile == null) {
                        IconButton(onClick = { editingProfile = vm.newProfile() }) {
                            Icon(Icons.Filled.Add, contentDescription = "Add profile")
                        }
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.strictOffline -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    "Strict Offline Mode is on. Disable it in Settings to use network locations.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(32.dp)
                )
            }
            profile == null -> ProfileList(state.profiles, vm, { editingProfile = it })
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> RemoteList(state.entries, vm)
        }
    }

    editingProfile?.let { profileToEdit ->
        ProfileFormDialog(
            profile = profileToEdit,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                vm.saveProfile(updated)
                editingProfile = null
            },
            onDelete = {
                vm.deleteProfile(profileToEdit)
                editingProfile = null
            }
        )
    }
}

@Composable
private fun ProfileList(
    profiles: List<NetworkProfile>,
    vm: NetworkViewModel,
    onEdit: (NetworkProfile) -> Unit
) {
    if (profiles.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                Text(
                    text = "No network locations yet. Tap + to add an SMB, FTP, SFTP or WebDAV server.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.padding(16.dp))
                Button(onClick = { onEdit(vm.newProfile()) }) { Text("Add network location") }
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
        items(profiles, key = { it.id }) { profile ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.openProfile(profile) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name.ifEmpty { "Unnamed" }, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "${profile.protocol.name} · ${profile.host}:${profile.port}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onEdit(profile) }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Edit or delete")
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun RemoteList(entries: List<RemoteEntry>, vm: NetworkViewModel) {
    if (entries.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Empty folder", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
        items(entries, key = { it.path }) { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (entry.isDirectory) vm.navigateTo(entry.path) else vm.download(entry)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.InsertDriveFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!entry.isDirectory) {
                        Text(
                            text = Formatters.formatSize(entry.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!entry.isDirectory) {
                    Icon(Icons.Filled.CloudDownload, contentDescription = "Download to Downloads")
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun ProfileFormDialog(
    profile: NetworkProfile,
    onDismiss: () -> Unit,
    onSave: (NetworkProfile) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(profile.name) }
    var protocol by remember { mutableStateOf(profile.protocol) }
    var host by remember { mutableStateOf(profile.host) }
    var port by remember { mutableStateOf(profile.port.toString()) }
    var username by remember { mutableStateOf(profile.username) }
    var password by remember { mutableStateOf(profile.password) }
    var shareOrPath by remember { mutableStateOf(profile.shareOrPath) }
    var protocolMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (profile.name.isEmpty()) "Add network location" else "Edit network location") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedTextField(
                        value = protocol.name,
                        onValueChange = {},
                        modifier = Modifier.fillMaxWidth().clickable { protocolMenu = true },
                        label = { Text("Protocol") },
                        readOnly = true,
                        singleLine = true
                    )
                    DropdownMenu(expanded = protocolMenu, onDismissRequest = { protocolMenu = false }) {
                        NetworkProtocol.entries.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.name) },
                                onClick = { protocol = p; protocolMenu = false }
                            )
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(if (protocol == NetworkProtocol.WEBDAV) "Server URL" else "Host") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Port") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (protocol == NetworkProtocol.SMB) {
                    OutlinedTextField(value = shareOrPath, onValueChange = { shareOrPath = it }, label = { Text("Share / path (e.g. Public or Public/folder)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        profile.copy(
                            name = name.ifBlank { host },
                            protocol = protocol,
                            host = host,
                            port = port.toIntOrNull() ?: profile.port,
                            username = username,
                            password = password,
                            shareOrPath = shareOrPath
                        )
                    )
                },
                enabled = host.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (profile.name.isNotEmpty()) {
                    TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
