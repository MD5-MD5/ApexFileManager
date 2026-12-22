package com.myapps.apexfiles.ui.screens

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myapps.apexfiles.data.*
import com.myapps.apexfiles.engine.*
import com.myapps.apexfiles.ui.theme.EsColors
import com.myapps.apexfiles.ui.theme.JetBrainsMono
import com.myapps.apexfiles.ui.viewers.ViewerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CreateItemDialog(
    currentDir: File,
    onDismiss: () -> Unit,
    onCreated: () -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.CreateNewFolder, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Create New") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "In: ${currentDir.name.ifEmpty { "Internal Storage" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder or file name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    runCatching { File(currentDir, ".nomedia").createNewFile() }
                    Toast.makeText(context, "Created .nomedia (hides folder from gallery)", Toast.LENGTH_SHORT).show()
                    onCreated()
                }) {
                    Icon(Icons.Filled.VisibilityOff, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create .nomedia file")
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(enabled = name.isNotBlank(), onClick = {
                    File(currentDir, name.trim()).mkdirs()
                    onCreated()
                }) { Text("Folder") }
                FilledTonalButton(enabled = name.isNotBlank(), onClick = {
                    runCatching { File(currentDir, name.trim()).createNewFile() }
                    onCreated()
                }) { Text("File") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SingleRenameDialog(
    file: File,
    onDismiss: () -> Unit,
    onRenamed: () -> Unit
) {
    val context = LocalContext.current
    var newName by remember(file) { mutableStateOf(file.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.DriveFileRenameOutline, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Rename") },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("New name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(enabled = newName.isNotBlank() && newName.trim() != file.name, onClick = {
                val res = FileOpsEngine.renameFile(file, newName)
                if (res != null) {
                    Toast.makeText(context, "Renamed to ${res.name}", Toast.LENGTH_SHORT).show()
                    onRenamed()
                } else {
                    Toast.makeText(context, "Rename failed (name may already exist)", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CompressArchiveDialog(
    files: List<File>,
    destDir: File,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    var name by remember {
        val defaultBase = if (files.size == 1) files.first().nameWithoutExtension.ifEmpty { files.first().name } else "Archive_${System.currentTimeMillis() % 10000}"
        mutableStateOf(defaultBase)
    }
    var useTarGz by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        icon = { Icon(Icons.Filled.FolderZip, null, tint = EsColors.ArchiveColor) },
        title = { Text("Compress ${files.size} item(s)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Archive name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !useTarGz, onClick = { useTarGz = false }, label = { Text(".ZIP (AES-256)") })
                    FilterChip(selected = useTarGz, onClick = { useTarGz = true }, label = { Text(".TAR.GZ") })
                }
                if (!useTarGz) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (working) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank() && !working, onClick = {
                working = true
                scope.launch(Dispatchers.IO) {
                    val res = runCatching {
                        if (useTarGz) {
                            val out = FileOpsEngine.uniqueTarget(destDir, "${name.trim()}.tar.gz")
                            ArchiveEngine.createTarGz(files, out)
                            out
                        } else {
                            val out = FileOpsEngine.uniqueTarget(destDir, "${name.trim()}.zip")
                            ArchiveEngine.createZip(files, out, password.ifEmpty { null })
                            out
                        }
                    }
                    withContext(Dispatchers.Main) {
                        working = false
                        res.onSuccess {
                            Toast.makeText(context, "Created ${it.name}", Toast.LENGTH_SHORT).show()
                            onDone()
                        }.onFailure {
                            Toast.makeText(context, "Compress failed: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }) { Text("Compress") }
        },
        dismissButton = { TextButton(enabled = !working, onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun GlobalSearchDialog(
    prefs: PrefsStore,
    rootPath: String,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
    onResults: (List<FileItem>) -> Unit
) {
    val context = LocalContext.current
    var q by remember { mutableStateOf("") }
    var ext by remember { mutableStateOf("") }
    var minMb by remember { mutableStateOf("0") }
    var contentSearch by remember { mutableStateOf(false) }
    val saved = remember { prefs.getSavedSearches() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Global & Full-Text Search") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("Filename or text inside file") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ext, onValueChange = { ext = it }, label = { Text("Ext (e.g. pdf)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = minMb, onValueChange = { minMb = it }, label = { Text("Min MB") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { contentSearch = !contentSearch }) {
                    Checkbox(checked = contentSearch, onCheckedChange = { contentSearch = it })
                    Text("Search inside text/code files", style = MaterialTheme.typography.bodyMedium)
                }
                if (saved.isNotEmpty()) {
                    Text("Saved Searches", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        saved.take(3).forEach { s ->
                            AssistChip(
                                onClick = {
                                    q = s.query; ext = s.extensionFilter
                                    minMb = s.minSizeMb.toString(); contentSearch = s.contentSearch
                                },
                                label = { Text(s.name, maxLines = 1) },
                                leadingIcon = { Icon(Icons.Filled.Star, null, Modifier.size(14.dp), tint = EsColors.ProGold) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    val list = prefs.getSavedSearches() + SavedSearch(q.ifEmpty { ext.ifEmpty { "Filter" } }, q, ext, minMb.toIntOrNull() ?: 0, contentSearch)
                    prefs.saveSavedSearches(list)
                    Toast.makeText(context, "Search saved", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
                Button(onClick = {
                    onDismiss()
                    scope.launch {
                        val found = withContext(Dispatchers.IO) {
                            FileOpsEngine.searchFiles(File(rootPath), q, ext, (minMb.toLongOrNull() ?: 0L) * 1024 * 1024, contentSearch)
                        }
                        onResults(found)
                    }
                }) { Text("Search") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BatchRenameDialog(
    selFiles: List<File>,
    onDismiss: () -> Unit,
    onApplied: () -> Unit
) {
    val context = LocalContext.current
    var prefix by remember { mutableStateOf("") }
    var suffix by remember { mutableStateOf("") }
    var find by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }
    var useRegex by remember { mutableStateOf(false) }
    var numbering by remember { mutableStateOf(true) }
    var caseMode by remember { mutableIntStateOf(0) }
    val preview = FileOpsEngine.batchRenamePreview(selFiles, prefix, suffix, find, replace, useRegex, numbering, caseMode)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batch Rename (${selFiles.size} items)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = suffix, onValueChange = { suffix = it }, label = { Text("Suffix") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = find, onValueChange = { find = it }, label = { Text("Find") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = replace, onValueChange = { replace = it }, label = { Text("Replace") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Keep", "lower", "UPPER", "Title").forEachIndexed { idx, label ->
                        FilterChip(selected = caseMode == idx, onClick = { caseMode = idx }, label = { Text(label, fontSize = 10.sp) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = numbering, onCheckedChange = { numbering = it }); Text("Numbering", fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Checkbox(checked = useRegex, onCheckedChange = { useRegex = it }); Text("Regex", fontSize = 12.sp)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        "Preview: ${preview.firstOrNull()?.second ?: ""}",
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(8.dp),
                        maxLines = 2
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val count = FileOpsEngine.executeBatchRename(preview)
                Toast.makeText(context, "Renamed $count item(s)", Toast.LENGTH_SHORT).show()
                onApplied()
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun FilePropertiesDialog(
    file: File,
    scope: CoroutineScope,
    onOpenViewer: (File, ViewerType) -> Unit,
    onDismiss: () -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    var hashes by remember(file) { mutableStateOf<Map<String, String>>(emptyMap()) }
    val exif = remember(file) { if (file.isFile) FileOpsEngine.readExif(file) else emptyMap() }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 380.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Path: ${file.absolutePath}", style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMono)
                            Text(
                                "Size: ${if (file.isDirectory) "${file.list()?.size ?: 0} items" else FileOpsEngine.formatSize(file.length())}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text("Modified: ${fmt.format(Date(file.lastModified()))}", style = MaterialTheme.typography.bodySmall)
                            Text("Permissions: ${if (file.canRead()) "r" else "-"}${if (file.canWrite()) "w" else "-"}${if (file.canExecute()) "x" else "-"}", style = MaterialTheme.typography.bodySmall, fontFamily = JetBrainsMono)
                        }
                    }
                }
                if (file.isFile) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(onClick = {
                                scope.launch { hashes = withContext(Dispatchers.IO) { FileOpsEngine.computeHashes(file) } }
                            }) { Text("Hashes", fontSize = 12.sp) }
                            FilledTonalButton(onClick = {
                                val parts = FileOpsEngine.splitFile(file, 10)
                                Toast.makeText(context, "Split into $parts part(s)", Toast.LENGTH_SHORT).show()
                                onChanged()
                            }) { Text("Split 10MB", fontSize = 12.sp) }
                            if (file.name.contains(".part")) {
                                FilledTonalButton(onClick = {
                                    val joined = FileOpsEngine.joinParts(file)
                                    Toast.makeText(context, "Joined: ${joined?.name}", Toast.LENGTH_SHORT).show()
                                    onChanged()
                                }) { Text("Join", fontSize = 12.sp) }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { onOpenViewer(file, ViewerType.HEX); onDismiss() }) { Text("Hex View") }
                            TextButton(onClick = { FileOpsEngine.openWithExternalApp(context, file) }) { Text("Open With") }
                            TextButton(onClick = {
                                VaultCryptoEngine.secureShred(file)
                                Toast.makeText(context, "Securely shredded", Toast.LENGTH_SHORT).show()
                                onChanged(); onDismiss()
                            }) { Text("Shred", color = EsColors.TrashColor) }
                        }
                    }
                }
                if (hashes.isNotEmpty()) {
                    item {
                        Text("Checksums", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        hashes.forEach { (k, v) ->
                            Text("$k: $v", fontSize = 10.sp, fontFamily = JetBrainsMono, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (exif.isNotEmpty()) {
                    item {
                        Text("EXIF Metadata", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        exif.entries.take(8).forEach { (k, v) -> Text("$k: $v", fontSize = 11.sp) }
                        TextButton(onClick = {
                            FileOpsEngine.stripExifGps(file)
                            Toast.makeText(context, "GPS EXIF stripped", Toast.LENGTH_SHORT).show()
                        }) { Text("Strip GPS Metadata") }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ArchiveBrowserDialog(
    arch: File,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
    onExtracted: () -> Unit
) {
    val context = LocalContext.current
    var entries by remember(arch) { mutableStateOf<List<ArchiveEntryInfo>>(emptyList()) }
    var pass by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(arch) {
        loading = true
        entries = withContext(Dispatchers.IO) { runCatching { ArchiveEngine.listArchive(arch) }.getOrDefault(emptyList()) }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.FolderZip, null, tint = EsColors.ArchiveColor) },
        title = { Text(arch.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password (if encrypted)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Text("${entries.size} entries inside", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyColumn(Modifier.heightIn(max = 220.dp)) {
                        items(entries.take(120)) { e ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (e.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                    null,
                                    tint = if (e.isDirectory) EsColors.FolderAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(e.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (!e.isDirectory) Text(FileOpsEngine.formatSize(e.size), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    val dest = arch.parentFile ?: return@TextButton
                    scope.launch(Dispatchers.IO) {
                        val res = runCatching { ArchiveEngine.extractArchive(arch, dest, pass.ifEmpty { null }) }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, if (res.isSuccess) "Extracted here" else "Error: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            onExtracted()
                        }
                    }
                }) { Text("Here") }
                Button(onClick = {
                    val dest = File(arch.parentFile, arch.nameWithoutExtension)
                    scope.launch(Dispatchers.IO) {
                        val res = runCatching { ArchiveEngine.extractArchive(arch, dest, pass.ifEmpty { null }) }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, if (res.isSuccess) "Extracted to ${dest.name}/" else "Error: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            onExtracted()
                        }
                    }
                }) { Text("To Folder") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun CryptoFileDialog(
    f: File,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    var pass by remember { mutableStateOf("") }
    val isEnc = f.extension.equals("apexenc", true)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(if (isEnc) Icons.Filled.LockOpen else Icons.Filled.Lock, null, tint = EsColors.VaultColor) },
        title = { Text(if (isEnc) "Decrypt File" else "AES-256 Encrypt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(f.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password (min 4 chars)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = pass.length >= 4, onClick = {
                scope.launch(Dispatchers.IO) {
                    val res = runCatching {
                        if (isEnc) {
                            val out = FileOpsEngine.uniqueTarget(f.parentFile!!, f.name.removeSuffix(".apexenc"))
                            VaultCryptoEngine.decryptFile(f, out, pass)
                            "Decrypted to ${out.name}"
                        } else {
                            val out = File(f.parentFile, "${f.name}.apexenc")
                            VaultCryptoEngine.encryptFile(f, out, pass)
                            "Encrypted to ${out.name}"
                        }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, res.getOrElse { "Failed: ${it.message}" }, Toast.LENGTH_LONG).show()
                        onDone()
                    }
                }
            }) { Text(if (isEnc) "Decrypt" else "Encrypt") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun TagAssignDialog(
    f: File,
    prefs: PrefsStore,
    onDismiss: () -> Unit,
    onChanged: () -> Unit
) {
    val tags = prefs.getTags()
    var currentTags by remember(f) { mutableStateOf(prefs.getFileTagsMap()[f.absolutePath] ?: emptyList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Label, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Tags for ${f.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                tags.forEach { t ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                prefs.toggleFileTag(f.absolutePath, t.name)
                                currentTags = prefs.getFileTagsMap()[f.absolutePath] ?: emptyList()
                                onChanged()
                            }
                    ) {
                        Checkbox(checked = t.name in currentTags, onCheckedChange = null)
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(t.colorHex)))
                        Spacer(Modifier.width(8.dp))
                        Text(t.name, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun ViewAndSortDialog(
    viewMode: ViewMode,
    sortField: SortField,
    sortAsc: Boolean,
    foldersFirst: Boolean,
    showHidden: Boolean,
    onViewMode: (ViewMode) -> Unit,
    onSortField: (SortField) -> Unit,
    onSortAsc: (Boolean) -> Unit,
    onFoldersFirst: () -> Unit,
    onShowHidden: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("View & Sort") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Layout", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ViewMode.entries.forEach { m ->
                        FilterChip(
                            selected = viewMode == m,
                            onClick = { onViewMode(m) },
                            label = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                Text("Sort By", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SortField.entries.forEach { sf ->
                        FilterChip(
                            selected = sortField == sf,
                            onClick = { onSortField(sf) },
                            label = { Text(sf.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = sortAsc, onClick = { onSortAsc(true) }, label = { Text("Ascending") })
                    FilterChip(selected = !sortAsc, onClick = { onSortAsc(false) }, label = { Text("Descending") })
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onFoldersFirst() }) {
                    Checkbox(checked = foldersFirst, onCheckedChange = null)
                    Text("Folders first", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onShowHidden() }) {
                    Checkbox(checked = showHidden, onCheckedChange = null)
                    Text("Show hidden files (.*)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun TabsManagerSheet(
    tabs: List<TabState>,
    activeIdx: Int,
    onSelect: (Int) -> Unit,
    onClose: (Int) -> Unit,
    onNewTab: () -> Unit,
    onHome: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Tab, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Open Windows (${tabs.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable { onHome(); onDismiss() }
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Home, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Home Dashboard", fontWeight = FontWeight.SemiBold)
                    }
                }
                tabs.forEachIndexed { idx, t ->
                    val active = idx == activeIdx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(idx); onDismiss() }
                    ) {
                        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Folder, null, tint = EsColors.FolderAmber, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.currentPath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (tabs.size > 1) {
                                IconButton(onClick = { onClose(idx) }) {
                                    Icon(Icons.Filled.Close, "Close tab", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onNewTab(); onDismiss() }) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Window")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
