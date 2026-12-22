package com.myapps.apexfiles.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Environment
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapps.apexfiles.data.*
import com.myapps.apexfiles.engine.*
import com.myapps.apexfiles.ui.theme.AccentPalettes
import com.myapps.apexfiles.ui.theme.EsColors
import com.myapps.apexfiles.ui.theme.JetBrainsMono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EsToolTopBar(
    title: String,
    isPro: Boolean = false,
    darkTheme: Boolean = false,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val bg = if (darkTheme) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary
    val fg = if (darkTheme) MaterialTheme.colorScheme.onSurface else Color.White
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = bg,
            titleContentColor = fg,
            navigationIconContentColor = fg,
            actionIconContentColor = fg
        ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isPro) ProBadge("PRO")
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        },
        actions = actions
    )
}

@Composable
private fun EsEmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageAnalyzerScreen(darkTheme: Boolean = false, onBack: () -> Unit, onOpenDir: (String) -> Unit) {
    BackHandler(onBack = onBack)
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
            EsToolTopBar(
                title = "Space Analyzer",
                isPro = true,
                darkTheme = darkTheme,
                onBack = onBack,
                actions = { IconButton(onClick = { refresh() }) { Icon(Icons.Filled.Refresh, "Refresh") } }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).navigationBarsPadding()) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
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
                    }, text = { Text(t, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal) })
                }
            }

            if (scanning) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Analyzing storage breakdown...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                val ov = overview
                when (tab) {
                    0 -> if (ov != null) {
                        val pct = if (ov.totalBytes > 0) ov.usedBytes.toFloat() / ov.totalBytes else 0f
                        val catColors = mapOf(
                            "Images" to EsColors.ImageColor,
                            "Videos" to EsColors.VideoColor,
                            "Audio" to EsColors.AudioColor,
                            "Documents" to EsColors.DocumentColor,
                            "APKs" to EsColors.ApkColor,
                            "Archives" to EsColors.ArchiveColor,
                            "Other" to Color(0xFF94A3B8)
                        )
                        val catSum = ov.categoryBytes.values.sum().coerceAtLeast(1L)

                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                                    ) {
                                        Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
                                            Canvas(Modifier.fillMaxSize()) {
                                                val strokeW = 14.dp.toPx()
                                                val inset = strokeW / 2f
                                                val sz = Size(size.width - strokeW, size.height - strokeW)
                                                var startAngle = -90f
                                                ov.categoryBytes.forEach { (k, v) ->
                                                    if (v > 0) {
                                                        val sweep = (v.toFloat() / catSum) * 360f
                                                        drawArc(
                                                            color = catColors[k] ?: Color.Gray,
                                                            startAngle = startAngle,
                                                            sweepAngle = sweep.coerceAtLeast(2f),
                                                            useCenter = false,
                                                            topLeft = Offset(inset, inset),
                                                            size = sz,
                                                            style = Stroke(strokeW, cap = StrokeCap.Butt)
                                                        )
                                                        startAngle += sweep
                                                    }
                                                }
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("${(pct * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                                Text("Used", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Internal Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text("${FileOpsEngine.formatSize(ov.usedBytes)} used", style = MaterialTheme.typography.bodyMedium)
                                            Text("${FileOpsEngine.formatSize(ov.freeBytes)} free", style = MaterialTheme.typography.bodySmall, color = EsColors.AudioColor, fontWeight = FontWeight.SemiBold)
                                            Text("of ${FileOpsEngine.formatSize(ov.totalBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("CATEGORY BREAKDOWN", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        ov.categoryBytes.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                                            val ratio = (v.toFloat() / catSum).coerceIn(0f, 1f)
                                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                    Box(Modifier.size(10.dp).clip(CircleShape).background(catColors[k] ?: Color.Gray))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(k, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                                    Text(FileOpsEngine.formatSize(v), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                }
                                                LinearProgressIndicator(
                                                    progress = { ratio },
                                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                                    color = catColors[k] ?: MaterialTheme.colorScheme.primary,
                                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item { Text("LARGEST FOLDERS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                            items(ov.topFolders) { f ->
                                val bar = if (ov.usedBytes > 0) (f.sizeBytes.toFloat() / ov.usedBytes).coerceIn(0.03f, 1f) else 0.05f
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenDir(f.path) }
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Icon(Icons.Filled.Folder, null, tint = EsColors.FolderAmber, modifier = Modifier.size(20.dp))
                                                Text(f.name, fontWeight = FontWeight.SemiBold)
                                            }
                                            Text(FileOpsEngine.formatSize(f.sizeBytes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        LinearProgressIndicator(progress = { bar }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                                    }
                                }
                            }
                        }
                    }
                    1 -> if (duplicates.isEmpty()) {
                        EsEmptyState(Icons.Filled.FileCopy, "No Duplicates Found", "Your storage has no identical duplicate files.")
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(duplicates) { group ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(
                                            "Duplicate Set • ${group.size} copies (${FileOpsEngine.formatSize(group.first().size)} each)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = EsColors.ArchiveColor
                                        )
                                        group.forEachIndexed { idx, f ->
                                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(f.path, modifier = Modifier.weight(1f), fontSize = 11.sp, fontFamily = JetBrainsMono, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                if (idx > 0) {
                                                    TextButton(onClick = {
                                                        TrashManager.moveToTrash(f.file)
                                                        Toast.makeText(context, "Moved to Recycle Bin", Toast.LENGTH_SHORT).show()
                                                        duplicates = duplicates.map { g -> g.filter { it.path != f.path } }.filter { it.size > 1 }
                                                    }) { Text("Trash", color = EsColors.TrashColor) }
                                                } else {
                                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                                        Text("Keep", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> CleanerFileList(ov?.largeFiles ?: emptyList()) { TrashManager.moveToTrash(it.file); refresh() }
                    3 -> CleanerFileList(ov?.oldFiles ?: emptyList()) { TrashManager.moveToTrash(it.file); refresh() }
                    4 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val c = ov?.emptyFolders?.count { it.delete() } ?: 0
                                        Toast.makeText(context, "Removed $c empty folders", Toast.LENGTH_SHORT).show()
                                        refresh()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Clean ${ov?.emptyFolders?.size ?: 0} Empty") }
                                FilledTonalButton(
                                    onClick = {
                                        val c = ov?.junkFiles?.count { it.file.delete() } ?: 0
                                        Toast.makeText(context, "Deleted $c junk files", Toast.LENGTH_SHORT).show()
                                        refresh()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Clean ${ov?.junkFiles?.size ?: 0} Junk") }
                            }
                        }
                        if ((ov?.junkFiles ?: emptyList()).isEmpty() && (ov?.emptyFolders ?: emptyList()).isEmpty()) {
                            item { Text("All clean! No junk files or empty folders detected.", modifier = Modifier.padding(12.dp)) }
                        }
                        items(ov?.junkFiles ?: emptyList()) { f ->
                            ListItem(
                                leadingContent = { Icon(Icons.Filled.CleaningServices, null, tint = EsColors.ArchiveColor) },
                                headlineContent = { Text(f.name, maxLines = 1) },
                                supportingContent = { Text(FileOpsEngine.formatSize(f.size)) }
                            )
                            HorizontalDivider()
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
    if (itemsList.isEmpty()) {
        EsEmptyState(Icons.Filled.CheckCircle, "Nothing Found", "This cleanup category looks spotless.")
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        items(itemsList) { item ->
            ListItem(
                leadingContent = { FileThumbnail(item, true, size = 38.dp) },
                headlineContent = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) },
                supportingContent = { Text("${FileOpsEngine.formatSize(item.size)} • ${item.path}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp) },
                trailingContent = {
                    IconButton(onClick = { onTrash(item) }) { Icon(Icons.Filled.Delete, "Move to Trash", tint = EsColors.TrashColor) }
                }
            )
            HorizontalDivider()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(darkTheme: Boolean = false, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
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
    var showPicker by remember { mutableStateOf(false) }

    fun reload() {
        vaultFiles = VaultCryptoEngine.vaultDir(context).listFiles()?.toList() ?: emptyList()
    }

    Scaffold(
        topBar = { EsToolTopBar("AES-256 Vault", isPro = true, darkTheme = darkTheme, onBack = onBack) }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!unlocked) {
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(EsColors.VaultColor.copy(alpha = 0.14f)).align(Alignment.CenterHorizontally),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Lock, null, modifier = Modifier.size(40.dp), tint = EsColors.VaultColor)
                }
                Text("Encrypted Private Vault", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
                Text(
                    "Military-grade AES-256-GCM encryption with screenshot protection enabled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Vault Passphrase (min 4 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = password.length >= 4,
                    onClick = { unlocked = true; reload() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.LockOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock Vault")
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${vaultFiles.size} Encrypted Items", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = { showPicker = true }) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pick File")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = importPath,
                        onValueChange = { importPath = it },
                        label = { Text("Or enter file path to lock") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(onClick = {
                        val f = File(importPath.trim())
                        if (f.isFile) {
                            runCatching { VaultCryptoEngine.moveToVault(context, f, password) }
                                .onSuccess {
                                    Toast.makeText(context, "Encrypted into Vault", Toast.LENGTH_SHORT).show()
                                    importPath = ""; reload()
                                }
                                .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
                        } else {
                            Toast.makeText(context, "File not found", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Lock") }
                }
                if (vaultFiles.isEmpty()) {
                    EsEmptyState(Icons.Filled.EnhancedEncryption, "Vault is Empty", "Tap Pick File to encrypt private photos, videos, or docs.")
                } else {
                    LazyColumn(Modifier.weight(1f)) {
                        items(vaultFiles) { vf ->
                            ListItem(
                                leadingContent = {
                                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(EsColors.VaultColor.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Lock, null, tint = EsColors.VaultColor)
                                    }
                                },
                                headlineContent = { Text(vf.name.removeSuffix(".apexvault"), maxLines = 1, fontWeight = FontWeight.Medium) },
                                supportingContent = { Text("AES-256 • ${FileOpsEngine.formatSize(vf.length())}") },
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
                                            Icon(Icons.Filled.DeleteForever, "Shred", tint = EsColors.TrashColor)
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

    if (showPicker) {
        val downloadDir = File(Environment.getExternalStorageDirectory(), "Download")
        val candidates = remember {
            (downloadDir.listFiles() ?: emptyArray()).filter { it.isFile }.sortedByDescending { it.lastModified() }.take(40)
        }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Pick from Downloads") },
            text = {
                if (candidates.isEmpty()) Text("No files found in Download folder.")
                else LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(candidates) { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                runCatching { VaultCryptoEngine.moveToVault(context, c, password) }
                                    .onSuccess {
                                        Toast.makeText(context, "Locked ${c.name}", Toast.LENGTH_SHORT).show()
                                        reload()
                                    }
                                    .onFailure { Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show() }
                                showPicker = false
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(FileOpsEngine.formatSize(c.length()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("Close") } }
        )
    }
}

private fun drawableToBitmap(d: Drawable): Bitmap {
    val w = d.intrinsicWidth.coerceAtLeast(1).coerceAtMost(128)
    val h = d.intrinsicHeight.coerceAtLeast(1).coerceAtMost(128)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    d.setBounds(0, 0, canvas.width, canvas.height)
    d.draw(canvas)
    return bmp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppManagerScreen(darkTheme: Boolean = false, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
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
            EsToolTopBar(
                title = "App Manager (${filtered.size})",
                isPro = true,
                darkTheme = darkTheme,
                onBack = onBack,
                actions = {
                    FilterChip(
                        selected = showSystem,
                        onClick = { showSystem = !showSystem },
                        label = { Text("System", fontSize = 11.sp) }
                    )
                    Spacer(Modifier.width(6.dp))
                }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).navigationBarsPadding()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Search installed apps...") },
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    items(filtered, key = { it.packageName }) { app ->
                        val iconBmp = remember(app.packageName) {
                            AppManagerEngine.getAppIcon(context, app.packageName)?.let { drawableToBitmap(it).asImageBitmap() }
                        }
                        ListItem(
                            leadingContent = {
                                if (iconBmp != null) {
                                    Image(iconBmp, app.appName, modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)))
                                } else {
                                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(EsColors.ApkColor.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Android, null, tint = EsColors.ApkColor)
                                    }
                                }
                            },
                            headlineContent = { Text(app.appName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text("${app.packageName}\nv${app.versionName} • ${FileOpsEngine.formatSize(app.apkSize)}", maxLines = 2, fontSize = 11.sp) },
                            modifier = Modifier.clickable { AppManagerEngine.openAppInfo(context, app.packageName) },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val out = AppManagerEngine.backupApk(app)
                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(context, "Backed up to ApexBackups/APKs/${out.name}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }) { Icon(Icons.Filled.FileDownload, "Backup APK", tint = MaterialTheme.colorScheme.primary) }
                                    if (!app.isSystem) {
                                        IconButton(onClick = { AppManagerEngine.uninstallApp(context, app.packageName) }) {
                                            Icon(Icons.Filled.Delete, "Uninstall", tint = EsColors.TrashColor)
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
fun NetworkScreen(prefs: PrefsStore, settings: AppSettings, darkTheme: Boolean = false, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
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
                activeProfile = p; remotePath = path; remoteEntries = it
            }.onFailure {
                remoteError = it.message
            }
        }
    }

    Scaffold(
        topBar = {
            EsToolTopBar(
                title = "Remote & LAN",
                isPro = true,
                darkTheme = darkTheme,
                onBack = onBack,
                actions = {
                    if (tab == 1) IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Filled.Add, "Add Server") }
                }
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).navigationBarsPadding()) {
            if (settings.strictOfflineMode) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().padding(10.dp), shape = RoundedCornerShape(12.dp)) {
                    Text("Strict Offline Mode is ON. Disable it in Settings to use Wi-Fi Server or LAN/FTP/SFTP.", Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("View on PC (Wi-Fi)") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("SMB / FTP / WebDAV") })
            }
            if (tab == 0) {
                Column(Modifier.fillMaxSize().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background((if (serverRunning) EsColors.AudioColor else EsColors.NetworkColor).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Wifi, null, tint = if (serverRunning) EsColors.AudioColor else EsColors.NetworkColor, modifier = Modifier.size(34.dp))
                    }
                    Text("Wireless PC File Transfer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Browse, upload, and download files or entire folders as ZIP from any browser on the same Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = serverPass,
                        onValueChange = { serverPass = it },
                        label = { Text("Optional Password (username: apex)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        enabled = !settings.strictOfflineMode,
                        onClick = {
                            if (serverRunning) {
                                WifiHttpServer.stop(); serverRunning = false; serverUrl = ""
                            } else {
                                serverUrl = WifiHttpServer.start(8080, serverPass); serverRunning = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(if (serverRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (serverRunning) "Stop Wi-Fi Server" else "Start Wi-Fi Server")
                    }
                    if (serverRunning && serverUrl.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth().clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Wi-Fi Server URL", serverUrl))
                                Toast.makeText(context, "URL copied!", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(serverUrl, style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.ContentCopy, "Copy URL", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        val qr = remember(serverUrl) { WifiHttpServer.generateQrBitmap(serverUrl) }
                        Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 2.dp) {
                            Image(qr.asImageBitmap(), "QR Code", modifier = Modifier.padding(12.dp).size(200.dp))
                        }
                        Text("Scan QR code or open the URL in your computer browser", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                if (activeProfile == null) {
                    if (profiles.isEmpty()) {
                        EsEmptyState(Icons.Filled.Lan, "No Network Servers", "Tap + above to add SMB (Windows/NAS), FTP, FTPS, SFTP, or WebDAV.")
                    } else {
                        LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(profiles) { p ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth().clickable { loadRemote(p, p.shareOrPath) }
                                ) {
                                    ListItem(
                                        leadingContent = {
                                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(EsColors.NetworkColor.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                                Icon(Icons.Filled.Dns, null, tint = EsColors.NetworkColor)
                                            }
                                        },
                                        headlineContent = { Text("${p.name} (${p.protocol.name})", fontWeight = FontWeight.SemiBold) },
                                        supportingContent = { Text("${p.host}:${p.port} • ${p.shareOrPath}") },
                                        trailingContent = {
                                            IconButton(onClick = {
                                                profiles = profiles.filter { it.id != p.id }
                                                prefs.saveNetworkProfiles(profiles)
                                            }) { Icon(Icons.Filled.Delete, "Remove") }
                                        }
                                    )
                                }
                            }
                            remoteError?.let { err -> item { Text("Error: $err", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) } }
                        }
                    }
                } else {
                    val p = activeProfile!!
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { activeProfile = null }) { Text("← Servers") }
                        Text("${p.name}: $remotePath", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    }
                    remoteError?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
                    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                        items(remoteEntries) { e ->
                            ListItem(
                                leadingContent = {
                                    Icon(
                                        if (e.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                        null,
                                        tint = if (e.isDirectory) EsColors.FolderAmber else MaterialTheme.colorScheme.primary
                                    )
                                },
                                headlineContent = { Text(e.name, fontWeight = FontWeight.Medium) },
                                supportingContent = { Text(if (e.isDirectory) "Folder" else FileOpsEngine.formatSize(e.size)) },
                                modifier = Modifier.clickable {
                                    if (e.isDirectory) loadRemote(p, e.path)
                                    else scope.launch(Dispatchers.IO) {
                                        val dl = File(Environment.getExternalStorageDirectory(), "Download/${e.name}")
                                        val res = runCatching { NetworkEngine.downloadRemote(p, e.path, dl, settings.strictOfflineMode) }
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(context, if (res.isSuccess) "Downloaded to Download/${e.name}" else "Failed: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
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
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
fun TrashScreen(darkTheme: Boolean = false, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var entries by remember { mutableStateOf(TrashManager.listTrash()) }

    Scaffold(
        topBar = {
            EsToolTopBar(
                title = "Recycle Bin (${entries.size})",
                darkTheme = darkTheme,
                onBack = onBack,
                actions = {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = {
                            TrashManager.emptyTrash()
                            entries = emptyList()
                            Toast.makeText(context, "Recycle Bin emptied", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("Empty", color = if (darkTheme) EsColors.TrashColor else Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).navigationBarsPadding()) {
            if (entries.isEmpty()) {
                EsEmptyState(Icons.Filled.DeleteOutline, "Recycle Bin is Empty", "Deleted items are kept safe here for 30 days.")
            } else {
                LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    items(entries, key = { it.id }) { e ->
                        ListItem(
                            leadingContent = {
                                Icon(if (e.isDirectory) Icons.Filled.Folder else Icons.Filled.Description, null, tint = EsColors.TrashColor)
                            },
                            headlineContent = { Text(e.originalName, maxLines = 1, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("From: ${e.originalPath} • ${FileOpsEngine.formatSize(e.size)}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp) },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = {
                                        TrashManager.restore(e)
                                        entries = TrashManager.listTrash()
                                        Toast.makeText(context, "Restored ${e.originalName}", Toast.LENGTH_SHORT).show()
                                    }) { Icon(Icons.Filled.RestoreFromTrash, "Restore", tint = EsColors.AudioColor) }
                                    IconButton(onClick = {
                                        TrashManager.deletePermanently(e)
                                        entries = TrashManager.listTrash()
                                    }) { Icon(Icons.Filled.DeleteForever, "Delete permanently", tint = EsColors.TrashColor) }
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
fun FolderSyncScreen(darkTheme: Boolean = false, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val root = Environment.getExternalStorageDirectory().absolutePath
    var dirA by remember { mutableStateOf("$root/Download") }
    var dirB by remember { mutableStateOf("$root/Documents") }
    var resultText by remember { mutableStateOf("Pick two folders to compare differences or sync A → B.") }

    Scaffold(
        topBar = { EsToolTopBar("Folder Compare & Sync", isPro = true, darkTheme = darkTheme, onBack = onBack) }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).navigationBarsPadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = dirA, onValueChange = { dirA = it }, label = { Text("Folder A (Source)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = dirB, onValueChange = { dirB = it }, label = { Text("Folder B (Target)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    val (a, b, diff) = FileOpsEngine.compareFolders(File(dirA), File(dirB))
                    resultText = "Only in A (${a.size}):\n${a.take(20).joinToString("\n")}\n\nOnly in B (${b.size}):\n${b.take(20).joinToString("\n")}\n\nDifferent sizes (${diff.size}):\n${diff.take(20).joinToString("\n")}"
                }, modifier = Modifier.weight(1f)) { Text("Compare") }
                FilledTonalButton(onClick = {
                    val count = FileOpsEngine.syncFolderAtoB(File(dirA), File(dirB))
                    resultText = "Synced $count new/updated file(s) from Folder A to Folder B."
                }, modifier = Modifier.weight(1f)) { Text("Sync A → B") }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Text(resultText, Modifier.padding(14.dp), fontFamily = JetBrainsMono, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemToolsScreen(
    usbUri: Uri?,
    onPickUsb: () -> Unit,
    darkTheme: Boolean = false,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasRoot = remember { SystemToolsEngine.isRootAvailable() }
    val hasShizuku = remember { SystemToolsEngine.isShizukuInstalled(context) }
    var rootCmd by remember { mutableStateOf("ls -la /data") }
    var rootOutput by remember { mutableStateOf("") }
    var safItems by remember(usbUri) { mutableStateOf(if (usbUri != null) SystemToolsEngine.listSafTree(context, usbUri) else emptyList()) }

    Scaffold(
        topBar = { EsToolTopBar("USB OTG, Shizuku & Root", isPro = true, darkTheme = darkTheme, onBack = onBack) }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).navigationBarsPadding(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("USB OTG / External Drive", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Button(onClick = onPickUsb) { Icon(Icons.Filled.Usb, null); Spacer(Modifier.width(6.dp)); Text("Grant / Browse USB Drive") }
                        if (safItems.isNotEmpty()) {
                            Text("Mounted Items (${safItems.size}):", style = MaterialTheme.typography.labelMedium)
                            safItems.take(25).forEach { s ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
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
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Shizuku (/Android/data & /Android/obb)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (hasShizuku) "Shizuku detected on this device." else "Shizuku not installed. Install Shizuku to access restricted /Android/data folders without root.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Root Explorer (${if (hasRoot) "Root Available" else "Not Rooted"})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = rootCmd, onValueChange = { rootCmd = it }, label = { Text("Root shell command") }, modifier = Modifier.fillMaxWidth())
                        Button(enabled = hasRoot, onClick = {
                            scope.launch { rootOutput = withContext(Dispatchers.IO) { SystemToolsEngine.runRootCommand(rootCmd) } }
                        }) { Text("Run Root Command") }
                        if (rootOutput.isNotBlank()) {
                            Text(rootOutput, fontFamily = JetBrainsMono, fontSize = 11.sp)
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
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var rules by remember { mutableStateOf(prefs.getAutoSortRules()) }
    var ruleExt by remember { mutableStateOf("pdf") }
    val darkTheme = settings.themeMode != ThemeMode.LIGHT

    Scaffold(
        topBar = { EsToolTopBar("Settings & Themes", darkTheme = darkTheme, onBack = onBack) }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).navigationBarsPadding(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SettingsCard("APPEARANCE") {
                    Text("Theme Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeMode.entries.forEach { m ->
                            FilterChip(selected = settings.themeMode == m, onClick = { onUpdate(settings.copy(themeMode = m)) }, label = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Material You Dynamic Colors", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.useDynamicColor, onCheckedChange = { onUpdate(settings.copy(useDynamicColor = it)) })
                    }
                    Text("Accent Color", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccentPalettes.forEachIndexed { idx, (_, color) ->
                            Box(
                                Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(if (!settings.useDynamicColor && settings.accentIndex == idx) 2.5.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .clickable { onUpdate(settings.copy(useDynamicColor = false, accentIndex = idx)) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (!settings.useDynamicColor && settings.accentIndex == idx) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Show Image Thumbnails", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.showThumbnails, onCheckedChange = { onUpdate(settings.copy(showThumbnails = it)) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Folders Always First", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.foldersFirst, onCheckedChange = { onUpdate(settings.copy(foldersFirst = it)) })
                    }
                }
            }

            item {
                SettingsCard("PRIVACY & SECURITY") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("Strict Offline Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Blocks Wi-Fi server and all LAN/FTP/SFTP traffic.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.strictOfflineMode, onCheckedChange = {
                            if (it) WifiHttpServer.stop()
                            onUpdate(settings.copy(strictOfflineMode = it))
                        })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("App Lock (Biometric / PIN)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Switch(checked = settings.appLockEnabled, onCheckedChange = { onUpdate(settings.copy(appLockEnabled = it)) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = pinInput, onValueChange = { pinInput = it }, label = { Text("Fallback PIN (4+ digits)") }, modifier = Modifier.weight(1f), singleLine = true)
                        Button(enabled = pinInput.length >= 4, onClick = {
                            onUpdate(settings.copy(pinHash = prefs.hashPin(pinInput), appLockEnabled = true))
                            pinInput = ""
                            Toast.makeText(context, "PIN saved & App Lock enabled", Toast.LENGTH_SHORT).show()
                        }) { Text("Save") }
                    }
                }
            }

            item {
                SettingsCard("AUTO-SORT RULES (PRO)") {
                    Text("Move matching extensions from Download → Documents", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = ruleExt, onValueChange = { ruleExt = it }, label = { Text("Ext (e.g. pdf)") }, modifier = Modifier.weight(1f), singleLine = true)
                        Button(onClick = {
                            val root = Environment.getExternalStorageDirectory().absolutePath
                            val r = AutoSortRule(UUID.randomUUID().toString(), "$root/Download", ruleExt.trim(), "$root/Documents")
                            rules = rules + r
                            prefs.saveAutoSortRules(rules)
                        }) { Text("Add") }
                        FilledTonalButton(onClick = {
                            val moved = FileOpsEngine.runAutoSort(rules)
                            Toast.makeText(context, "Auto-sorted $moved file(s)", Toast.LENGTH_SHORT).show()
                        }) { Text("Run") }
                    }
                    rules.forEach { r ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("• .${r.extension} → Documents", style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = {
                                rules = rules.filter { it.id != r.id }
                                prefs.saveAutoSortRules(rules)
                            }) { Text("Remove", fontSize = 11.sp, color = EsColors.TrashColor) }
                        }
                    }
                }
            }

            item {
                SettingsCard("BACKUP & RESTORE") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = {
                            val out = File(Environment.getExternalStorageDirectory(), "Download/apex_settings_backup.json")
                            out.writeText(prefs.exportBackupJson())
                            Toast.makeText(context, "Saved to Download/apex_settings_backup.json", Toast.LENGTH_LONG).show()
                        }, modifier = Modifier.weight(1f)) { Text("Export JSON") }
                        FilledTonalButton(onClick = {
                            val src = File(Environment.getExternalStorageDirectory(), "Download/apex_settings_backup.json")
                            val ok = src.exists() && prefs.importBackupJson(src.readText())
                            if (ok) onUpdate(prefs.loadSettings())
                            Toast.makeText(context, if (ok) "Settings restored!" else "Backup not found in Download", Toast.LENGTH_SHORT).show()
                        }, modifier = Modifier.weight(1f)) { Text("Restore JSON") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, letterSpacing = 0.8.sp)
            content()
        }
    }
}
