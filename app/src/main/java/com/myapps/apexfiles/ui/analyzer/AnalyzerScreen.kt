package com.myapps.apexfiles.ui.analyzer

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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myapps.apexfiles.data.FileItem
import com.myapps.apexfiles.engine.StorageOverview
import com.myapps.apexfiles.ui.core.FileVisuals
import com.myapps.apexfiles.ui.core.Formatters
import com.myapps.apexfiles.ui.core.StorageCard
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyzerScreen(
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
    vm: AnalyzerViewModel = viewModel()
) {
    val state by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            vm.dismissMessage()
        }
    }

    val overview = state.overview

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Storage Analyzer") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = vm::scan, enabled = !state.loading) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Rescan")
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.padding(16.dp))
                    Text("Scanning storage… this can take a minute", style = MaterialTheme.typography.bodyMedium)
                }
            }
            overview == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text(
                        "Analyze your storage to find large files, junk, old files and empty folders.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.padding(24.dp))
                    Button(onClick = vm::scan) { Text("Scan storage") }
                }
            }
            else -> AnalyzerContent(overview, onOpenFolder, vm)
        }
    }
}

@Composable
private fun AnalyzerContent(
    overview: StorageOverview,
    onOpenFolder: (String) -> Unit,
    vm: AnalyzerViewModel
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { StorageCard(overview.totalBytes, overview.freeBytes) }
        item { SectionHeader("Top folders by size") }
        items(overview.topFolders, key = { it.path }) { folder ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = folder.name,
                    modifier = Modifier.weight(1f).clickable { onOpenFolder(folder.path) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(Formatters.formatSize(folder.sizeBytes), style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
        }
        item { SectionHeader("Largest files") }
        items(overview.largeFiles.take(30), key = { "large_${it.path}" }) { item ->
            AnalyzerFileRow(item, vm)
        }
        if (overview.largeFiles.isEmpty()) item { EmptySection("No files larger than 30 MB") }
        item { SectionHeader("Junk files") }
        items(overview.junkFiles.take(30), key = { "junk_${it.path}" }) { item ->
            AnalyzerFileRow(item, vm)
        }
        if (overview.junkFiles.isEmpty()) item { EmptySection("No junk files found") }
        item { SectionHeader("Empty folders") }
        items(overview.emptyFolders.take(30), key = { "empty_${it.absolutePath}" }) { folder ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(folder.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { vm.deleteFolder(folder) }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete")
                }
            }
            HorizontalDivider()
        }
        if (overview.emptyFolders.isEmpty()) item { EmptySection("No empty folders found") }
        item { SectionHeader("Old files (90+ days)") }
        items(overview.oldFiles.take(20), key = { "old_${it.path}" }) { item ->
            AnalyzerFileRow(item, vm)
        }
        if (overview.oldFiles.isEmpty()) item { EmptySection("No old files found") }
        item { SectionHeader("WhatsApp / Telegram media") }
        items(overview.whatsappMedia.take(20), key = { "wa_${it.path}" }) { item ->
            AnalyzerFileRow(item, vm)
        }
        if (overview.whatsappMedia.isEmpty()) item { EmptySection("No large messenger media found") }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
}

@Composable
private fun EmptySection(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AnalyzerFileRow(item: FileItem, vm: AnalyzerViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = FileVisuals.iconFor(item.extension, item.isDirectory),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${Formatters.formatSize(item.size)} · ${Formatters.formatDate(item.lastModified)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = { vm.deleteFile(item) }) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = "Move to trash")
        }
    }
    HorizontalDivider()
}
