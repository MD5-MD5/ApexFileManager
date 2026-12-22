package com.myapps.apexfiles.ui.screens

import android.app.Activity
import android.net.Uri
import android.os.Environment
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapps.apexfiles.data.*
import com.myapps.apexfiles.engine.*
import com.myapps.apexfiles.ui.theme.AccentPalettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageAnalyzerScreen(onBack: () -> Unit, onOpenDir: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var overview by remember { mutableStateOf<StorageOverview?>(null) }
    var duplicates by remember { mutableStateOf<List<List<FileItem>>>(emptyList()) }
    var scanning by remember { mutableStateOf(true) }

    fun refresh() {
        scope.launch {
            scanning = true
            overview = withContext(Dispatchers.IO) { StorageAnalyzerEngine.analyze() }
            scanning = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Storage Analyzer & Cleaner") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { refresh() }) { Icon(Icons.Default.Refresh, "Refresh") } }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            ScrollableTabRow(selectedTabIndex = tab) {
                listOf("Overview", "Duplicates", "Large", "Old", "Empty & Junk", "WhatsApp/TG").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = {
                        tab = i
                        if (i == 1 && duplicates.isEmpty()) {
                            scope.launch {
                                scanning = true
                                duplicates = withContext(Dispatchers.IO) { StorageAnalyzerEngine.findDuplicates() }
                                scanning = false
                            }
                        }
                    }, text = { Text(t) })
                }
            }

            if (scanning) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Scanning storage...")
                    }
                }
            } else {
                val ov = overview
                when (tab) {
                    0 -> if (ov != null) {
                        val pct = if (ov.totalBytes > 0) ov.usedBytes.toFloat() / ov.totalBytes else 0f
                        LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp)) {
                                        Text("Internal Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)))
                                        Spacer(Modifier.height(8.dp))
                                        Text("${FileOpsEngine.formatSize(ov.usedBytes)} used / ${FileOpsEngine.formatSize(ov.totalBytes)} (${FileOpsEngine.formatSize(ov.freeBytes)} free)")
                                    }
                                }
                            }
                            item { Text("Largest Folders", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                            items(ov.topFolders) { f ->
                                val bar = if (ov.usedBytes > 0) (f.sizeBytes.toFloat() / ov.usedBytes).coerceIn(0.02f, 1f) else 0.05f
                                Card(Modifier.fillMaxWidth().clickable { onOpenDir(f.path) }) {
                                    Column(Modifier.padding(12.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(f.name, fontWeight = FontWeight.Medium)
                                            Text(FileOpsEngine.formatSize(f.sizeBytes))
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        LinearProgressIndicator(progress = { bar }, modifier = Modifier.fillMaxWidth().height(6.dp))
                                    }
                                }
                            }
                        }
                    }
                    1 -> LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (duplicates.isEmpty()) item { Text("No duplicate files found.") }
                        items(duplicates) { group ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("Duplicate Set (${group.size} copies • ${FileOpsEngine.formatSize(group.first().size)} each)", fontWeight = FontWeight.Bold)
                                    group.forEachIndexed { idx, f ->
                                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(f.path, modifier = Modifier.weight(1f), fontSize = 12.sp)
                                            if (idx > 0) {
                                                TextButton(onClick = {
                                                    TrashManager.moveToTrash(f.file)
                                                    Toast.makeText(context, "Moved to Trash", Toast.LENGTH_SHORT).show()
                                                    duplicates = duplicates.map { g -> g.filter { it.path != f.path } }.filter { it.size > 1 }
                                                }) { Text("Trash") }
                                            } else {
                                                Text("Keep", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> CleanerFileList(ov?.largeFiles ?: emptyList()) { TrashManager.moveToTrash(it.file); refresh() }
                    3 -> CleanerFileList(ov?.oldFiles ?: emptyList()) { TrashManager.moveToTrash(it.file); refresh() }
                    4 -> LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val c = ov?.emptyFolders?.count { it.delete() } ?: 0
                                    Toast.makeText(context, "Removed $c empty folders", Toast.LENGTH_SHORT).show()
                                    refresh()
                                }) { Text("Delete ${ov?.emptyFolders?.size ?: 0} Empty Folders") }
                                FilledTonalButton(onClick = {
                                    val c = ov?.junkFiles?.count { it.file.delete() } ?: 0
                                    Toast.makeText(context, "Deleted $c junk files", Toast.LENGTH_SHORT).show()
                                    refresh()
                                }) { Text("Clean ${ov?.junkFiles?.size ?: 0} Junk") }
                            }
                        }
                        items(ov?.junkFiles ?: emptyList()) { f ->
                            ListItem(headlineContent = { Text(f.name) }, supportingContent = { Text(FileOpsEngine.formatSize(f.size)) })
                        }
                    }
                    5 -> CleanerFileList(ov?.whatsappMedia ?: emptyList()) { TrashManager.moveToTrash(it.file); refresh() }
                }
            }
        }
    }
}

@Composable
private fun CleanerFileList(itemsList: List<FileItem>, onTrash: (FileItem) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
        if (itemsList.isEmpty()) item { Text("Nothing found here.", modifier = Modifier.padding(16.dp)) }
        items(itemsList) { item ->
            ListItem(
                headlineContent = { Text(item.name, maxLines = 1) },
                supportingContent = { Text("${FileOpsEngine.formatSize(item.size)} • ${item.path}", maxLines = 1) },
                trailingContent = {
                    IconButton(onClick = { onTrash(item) }) { Icon(Icons.Default.Delete, "Trash") }
                }
            )
            HorizontalDivider()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    var password by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }
    var vaultFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var importPath by remember { mutableStateOf("") }

    fun reload() {
        vaultFiles = VaultCryptoEngine.vaultDir(context).listFiles()?.toList() ?: emptyList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AES-256 Encrypted Vault") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!unlocked) {
                Icon(Icons.Default.Lock, null, modifier = Modifier.size(56.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.colorScheme.primary)
                Text("Screenshots are blocked inside Vault. Enter your Vault passphrase to encrypt or unlock files.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Vault Passphrase") }, modifier = Modifier.fillMaxWidth())
                Button(enabled = password.length >= 4, onClick = { unlocked = true; reload() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Vault")
                }
            } else {
                Text("Vault Open (${vaultFiles.size} encrypted items)", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = importPath,
                        onValueChange = { importPath = it },
                        label = { Text("Path of file to lock") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(onClick = {
                        val f = File(importPath.trim())
                        if (f.isFile) {
                            runCatching { VaultCryptoEngine.moveToVault(context, f, password) }
                                .onSuccess {
                                    Toast.makeText(context, "Encrypted into Vault", Toast.LENGTH_SHORT).show()
                                    importPath = ""
                                    reload()
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
                        } else {
                            Toast.makeText(context, "File not found (tip: you can also Lock any file from the Explorer menu)", Toast.LENGTH_LONG).show()
                        }
                    }) { Text("Lock") }
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(vaultFiles) { vf ->
                        ListItem(
                            headlineContent = { Text(vf.name.removeSuffix(".apexvault")) },
                            supportingContent = { Text("Encrypted • ${FileOpsEngine.formatSize(vf.length())}") },
                            trailingContent = {
                                Row {
                                    TextButton(onClick = {
                                        val dest = File(Environment.getExternalStorageDirectory(), "Download")
                                        runCatching { VaultCryptoEngine.restoreFromVault(vf, dest, password) }
                                            .onSuccess {
                                                Toast.makeText(context, "Decrypted to Download/${it.name}", Toast.LENGTH_SHORT).show()
                                                reload()
                                            }
                                            .onFailure { Toast.makeText(context, "Wrong passphrase or error", Toast.LENGTH_SHORT).show() }
                                    }) { Text("Unlock") }
                                    IconButton(onClick = { VaultCryptoEngine.secureShred(vf); reload() }) {
                                        Icon(Icons.Default.DeleteForever, "Shred")
                                    }
                                }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSystem by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(showSystem) {
        loading = true
        apps = withContext(Dispatchers.IO) { AppManagerEngine.listInstalledApps(context, showSystem) }
        loading = false
    }

    val filtered = apps.filter { query.isBlank() || it.appName.contains(query, true) || it.packageName.contains(query, true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("App Manager (${filtered.size})") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = {
                    FilterChip(selected = showSystem, onClick = { showSystem = !showSystem }, label = { Text("System") })
                }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search apps...") },
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                singleLine = true
            )
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered) { app ->
                        ListItem(
                            headlineContent = { Text(app.appName, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("${app.packageName} • v${app.versionName} • ${FileOpsEngine.formatSize(app.apkSize)}") },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val out = AppManagerEngine.backupApk(app)
                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(context, "Backed up to ApexBackups/APKs/${out.name}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }) { Icon(Icons.Default.FileDownload, "Backup APK") }
                                    if (!app.isSystem) {
                                        IconButton(onClick = { AppManagerEngine.uninstallApp(context, app.packageName) }) {
                                            Icon(Icons.Default.Delete, "Uninstall")
                                        }
                                    }
                                }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkScreen(prefs: PrefsStore, settings: AppSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var serverRunning by remember { mutableStateOf(WifiHttpServer.isRunning) }
    var serverUrl by remember { mutableStateOf(WifiHttpServer.currentUrl) }
    var serverPass by remember { mutableStateOf("") }
    var profiles by remember { mutableStateOf(prefs.getNetworkProfiles()) }
    var showAddDialog by remember { mutableStateOf(false) }

    var activeProfile by remember { mutableStateOf<NetworkProfile?>(null) }
    var remotePath by remember { mutableStateOf("/") }
    var remoteEntries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var remoteError by remember { mutableStateOf<String?>(null) }

    fun loadRemote(p: NetworkProfile, path: String) {
        scope.launch {
            remoteError = null
            val res = withContext(Dispatchers.IO) {
                runCatching { NetworkEngine.listRemote(p, path, settings.strictOfflineMode) }
            }
            res.onSuccess {
                activeProfile = p
                remotePath = path
                remoteEntries = it
            }.onFailure {
                remoteError = it.message
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Wi-Fi Server & Network") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = {
                    if (tab == 1) IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Default.Add, "Add Server") }
                }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (settings.strictOfflineMode) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                    Text("Strict Offline Mode is ON. Turn it off in Settings to use Wi-Fi Server or LAN/FTP/SFTP.", Modifier.padding(12.dp))
                }
            }
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("View on PC (Wi-Fi)") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("LAN / FTP / SFTP / WebDAV") })
            }
            if (tab == 0) {
                Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Browse & transfer files (including whole folders as ZIP) from any PC or phone on the same Wi-Fi.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(value = serverPass, onValueChange = { serverPass = it }, label = { Text("Optional Password (user: apex)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(
                        enabled = !settings.strictOfflineMode,
                        onClick = {
                            if (serverRunning) {
                                WifiHttpServer.stop()
                                serverRunning = false
                                serverUrl = ""
                            } else {
                                serverUrl = WifiHttpServer.start(8080, serverPass)
                                serverRunning = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(if (serverRunning) Icons.Default.Pause else Icons.Default.Wifi, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (serverRunning) "Stop Wi-Fi File Server" else "Start Wi-Fi File Server")
                    }
                    if (serverRunning && serverUrl.isNotEmpty()) {
                        Text(serverUrl, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        val qr = remember(serverUrl) { WifiHttpServer.generateQrBitmap(serverUrl) }
                        Image(qr.asImageBitmap(), "QR Code", modifier = Modifier.size(220.dp))
                        Text("Scan QR code or open the link above in your PC browser.")
                    }
                }
            } else {
                if (activeProfile == null) {
                    LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (profiles.isEmpty()) item { Text("Tap + to add an SMB (Windows/NAS), FTP, FTPS, SFTP, or WebDAV server.", Modifier.padding(12.dp)) }
                        items(profiles) { p ->
                            Card(Modifier.fillMaxWidth().clickable { loadRemote(p, p.shareOrPath) }) {
                                ListItem(
                                    headlineContent = { Text("${p.name} (${p.protocol.name})") },
                                    supportingContent = { Text("${p.host}:${p.port} • ${p.shareOrPath}") },
                                    trailingContent = {
                                        IconButton(onClick = {
                                            profiles = profiles.filter { it.id != p.id }
                                            prefs.saveNetworkProfiles(profiles)
                                        }) { Icon(Icons.Default.Delete, "Remove") }
                                    }
                                )
                            }
                        }
                        remoteError?.let { err -> item { Text("Error: $err", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) } }
                    }
                } else {
                    val p = activeProfile!!
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { activeProfile = null }) { Text("← Servers") }
                        Text("${p.name}: $remotePath", maxLines = 1, modifier = Modifier.weight(1f))
                    }
                    remoteError?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(remoteEntries) { e ->
                            ListItem(
                                leadingContent = { Icon(if (e.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile, null) },
                                headlineContent = { Text(e.name) },
                                supportingContent = { Text(if (e.isDirectory) "Folder" else FileOpsEngine.formatSize(e.size)) },
                                modifier = Modifier.clickable {
                                    if (e.isDirectory) {
                                        loadRemote(p, e.path)
                                    } else {
                                        scope.launch(Dispatchers.IO) {
                                            val dl = File(Environment.getExternalStorageDirectory(), "Download/${e.name}")
                                            val res = runCatching { NetworkEngine.downloadRemote(p, e.path, dl, settings.strictOfflineMode) }
                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(context, if (res.isSuccess) "Downloaded to Download/${e.name}" else "Failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("My PC / NAS") }
        var proto by remember { mutableStateOf(NetworkProtocol.SMB) }
        var host by remember { mutableStateOf("192.168.1.10") }
        var port by remember { mutableStateOf("445") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var share by remember { mutableStateOf("Shared") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Network Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        NetworkProtocol.entries.forEach { pr ->
                            FilterChip(selected = proto == pr, onClick = {
                                proto = pr
                                port = when (pr) {
                                    NetworkProtocol.SMB -> "445"
                                    NetworkProtocol.FTP, NetworkProtocol.FTPS -> "21"
                                    NetworkProtocol.SFTP -> "22"
                                    NetworkProtocol.WEBDAV -> "443"
                                }
                            }, label = { Text(pr.name, fontSize = 10.sp) })
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(if (proto == NetworkProtocol.WEBDAV) "Base URL" else "Host / IP") }, singleLine = true)
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, singleLine = true)
                    OutlinedTextField(value = share, onValueChange = { share = it }, label = { Text("Share Name / Path") }, singleLine = true)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val np = NetworkProfile(UUID.randomUUID().toString(), name, proto, host, port.toIntOrNull() ?: 445, user, pass, share)
                    profiles = profiles + np
                    prefs.saveNetworkProfiles(profiles)
                    showAddDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(TrashManager.listTrash()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recycle Bin (${entries.size})") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = {
                    TextButton(onClick = {
                        TrashManager.emptyTrash()
                        entries = emptyList()
                        Toast.makeText(context, "Trash emptied", Toast.LENGTH_SHORT).show()
                    }) { Text("Empty All") }
                }
            )
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            if (entries.isEmpty()) item { Text("Recycle Bin is empty. Items stay here for 30 days.", Modifier.padding(16.dp)) }
            items(entries) { e ->
                ListItem(
                    headlineContent = { Text(e.originalName) },
                    supportingContent = { Text("From: ${e.originalPath} • ${FileOpsEngine.formatSize(e.size)}") },
                    trailingContent = {
                        Row {
                            IconButton(onClick = {
                                TrashManager.restore(e)
                                entries = TrashManager.listTrash()
                                Toast.makeText(context, "Restored ${e.originalName}", Toast.LENGTH_SHORT).show()
                            }) { Icon(Icons.Default.RestoreFromTrash, "Restore") }
                            IconButton(onClick = {
                                TrashManager.deletePermanently(e)
                                entries = TrashManager.listTrash()
                            }) { Icon(Icons.Default.DeleteForever, "Delete") }
                        }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSyncScreen(onBack: () -> Unit) {
    val root = Environment.getExternalStorageDirectory().absolutePath
    var dirA by remember { mutableStateOf("$root/Download") }
    var dirB by remember { mutableStateOf("$root/Documents") }
    var resultText by remember { mutableStateOf("Pick two folders to compare or sync A -> B.") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Folder Compare & Local Sync") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = dirA, onValueChange = { dirA = it }, label = { Text("Folder A (Source)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = dirB, onValueChange = { dirB = it }, label = { Text("Folder B (Target)") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val (a, b, diff) = FileOpsEngine.compareFolders(File(dirA), File(dirB))
                    resultText = "Only in A (${a.size}): ${a.take(15).joinToString()}\n\nOnly in B (${b.size}): ${b.take(15).joinToString()}\n\nDifferent sizes (${diff.size}): ${diff.take(15).joinToString()}"
                }) { Text("Compare") }
                FilledTonalButton(onClick = {
                    val count = FileOpsEngine.syncFolderAtoB(File(dirA), File(dirB))
                    resultText = "Synced $count new/updated file(s) from Folder A to Folder B."
                }) { Text("Sync A → B") }
            }
            Card(Modifier.fillMaxWidth().weight(1f)) {
                Text(resultText, Modifier.padding(12.dp), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemToolsScreen(
    usbUri: Uri?,
    onPickUsb: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasRoot = remember { SystemToolsEngine.isRootAvailable() }
    val hasShizuku = remember { SystemToolsEngine.isShizukuInstalled(context) }
    var rootCmd by remember { mutableStateOf("ls -la /data") }
    var rootOutput by remember { mutableStateOf("") }
    var safItems by remember(usbUri) { mutableStateOf(if (usbUri != null) SystemToolsEngine.listSafTree(context, usbUri) else emptyList()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("USB OTG, Shizuku & Root") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("USB OTG / External Drive", fontWeight = FontWeight.Bold)
                        Button(onClick = onPickUsb) { Icon(Icons.Default.Usb, null); Spacer(Modifier.width(6.dp)); Text("Grant / Browse USB Drive") }
                        if (safItems.isNotEmpty()) {
                            Text("Mounted Items (${safItems.size}):")
                            safItems.take(25).forEach { s ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text((if (s.isDirectory) "📁 " else "📄 ") + s.name, maxLines = 1, modifier = Modifier.weight(1f))
                                    if (!s.isDirectory) {
                                        TextButton(onClick = {
                                            val dl = File(Environment.getExternalStorageDirectory(), "Download")
                                            val out = SystemToolsEngine.copySafToLocal(context, s.uri, s.name, dl)
                                            Toast.makeText(context, if (out != null) "Copied to Download/${out.name}" else "Copy failed", Toast.LENGTH_SHORT).show()
                                        }) { Text("Copy") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Shizuku (/Android/data & /Android/obb)", fontWeight = FontWeight.Bold)
                        Text(if (hasShizuku) "Shizuku app detected on this device." else "Shizuku not installed. Install Shizuku to grant restricted /Android/data access without root.")
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Root Explorer (${if (hasRoot) "Root Available" else "Device Not Rooted"})", fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = rootCmd, onValueChange = { rootCmd = it }, label = { Text("Root shell command") }, modifier = Modifier.fillMaxWidth())
                        Button(enabled = hasRoot, onClick = {
                            scope.launch {
                                rootOutput = withContext(Dispatchers.IO) { SystemToolsEngine.runRootCommand(rootCmd) }
                            }
                        }) { Text("Run Root Command") }
                        if (rootOutput.isNotBlank()) {
                            Text(rootOutput, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: PrefsStore,
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var rules by remember { mutableStateOf(prefs.getAutoSortRules()) }
    var ruleExt by remember { mutableStateOf("pdf") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Personalization") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Theme Mode", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeMode.entries.forEach { m ->
                        FilterChip(selected = settings.themeMode == m, onClick = { onUpdate(settings.copy(themeMode = m)) }, label = { Text(m.name) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Material You Dynamic Colors")
                    Switch(checked = settings.useDynamicColor, onCheckedChange = { onUpdate(settings.copy(useDynamicColor = it)) })
                }
                Text("Custom Accent / Folder Color", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                    AccentPalettes.forEachIndexed { idx, (_, color) ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(color).clickable {
                                onUpdate(settings.copy(useDynamicColor = false, accentIndex = idx))
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!settings.useDynamicColor && settings.accentIndex == idx) Icon(Icons.Default.Check, null, tint = Color.White)
                        }
                    }
                }
            }

            item {
                HorizontalDivider()
                Text("Privacy & Security", fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Strict Offline Mode")
                        Text("Blocks Wi-Fi server and all LAN/FTP/SFTP connections.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.strictOfflineMode, onCheckedChange = {
                        if (it) WifiHttpServer.stop()
                        onUpdate(settings.copy(strictOfflineMode = it))
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("App Lock (Biometric / PIN)")
                    Switch(checked = settings.appLockEnabled, onCheckedChange = { onUpdate(settings.copy(appLockEnabled = it)) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = pinInput, onValueChange = { pinInput = it }, label = { Text("Set Fallback PIN (4+ digits)") }, modifier = Modifier.weight(1f), singleLine = true)
                    Button(enabled = pinInput.length >= 4, onClick = {
                        onUpdate(settings.copy(pinHash = prefs.hashPin(pinInput), appLockEnabled = true))
                        pinInput = ""
                        Toast.makeText(context, "PIN saved & App Lock enabled", Toast.LENGTH_SHORT).show()
                    }) { Text("Save PIN") }
                }
            }

            item {
                HorizontalDivider()
                Text("Auto-Sort Rules (Download → Documents)", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = ruleExt, onValueChange = { ruleExt = it }, label = { Text("Extension (e.g. pdf)") }, modifier = Modifier.weight(1f), singleLine = true)
                    Button(onClick = {
                        val root = Environment.getExternalStorageDirectory().absolutePath
                        val r = AutoSortRule(UUID.randomUUID().toString(), "$root/Download", ruleExt.trim(), "$root/Documents")
                        rules = rules + r
                        prefs.saveAutoSortRules(rules)
                    }) { Text("Add") }
                    FilledTonalButton(onClick = {
                        val moved = FileOpsEngine.runAutoSort(rules)
                        Toast.makeText(context, "Auto-sorted $moved file(s)", Toast.LENGTH_SHORT).show()
                    }) { Text("Run Now") }
                }
                rules.forEach { r ->
                    Text("• .${r.extension} from Download → Documents", style = MaterialTheme.typography.bodySmall)
                }
            }

            item {
                HorizontalDivider()
                Text("Backup & Restore Settings", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val out = File(Environment.getExternalStorageDirectory(), "Download/apex_settings_backup.json")
                        out.writeText(prefs.exportBackupJson())
                        Toast.makeText(context, "Saved to Download/apex_settings_backup.json", Toast.LENGTH_LONG).show()
                    }) { Text("Export JSON") }
                    FilledTonalButton(onClick = {
                        val src = File(Environment.getExternalStorageDirectory(), "Download/apex_settings_backup.json")
                        val ok = src.exists() && prefs.importBackupJson(src.readText())
                        if (ok) onUpdate(prefs.loadSettings())
                        Toast.makeText(context, if (ok) "Settings restored!" else "Backup file not found in Download", Toast.LENGTH_SHORT).show()
                    }) { Text("Restore JSON") }
                }
            }
        }
    }
}
