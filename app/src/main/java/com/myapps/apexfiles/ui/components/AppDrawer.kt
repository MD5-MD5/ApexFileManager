package com.myapps.apexfiles.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class DrawerItem(val label: String, val icon: ImageVector, val route: String)

@Composable
fun AppDrawerContent(
    items: List<DrawerItem>,
    currentRoute: String?,
    onNavigate: (String) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(24.dp)
        ) {
            Column {
                Text("Apex", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "File Manager",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        LazyColumn(Modifier.padding(top = 8.dp)) {
            items(items) { item ->
                val selected = currentRoute == item.route ||
                    (item.route.startsWith("browser") && currentRoute?.startsWith("browser") == true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(item.route) }
                        .background(
                            if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(20.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
            }
            item {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text(
                        "Private · Offline · No ads",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

fun defaultDrawerItems(rootPath: String): List<DrawerItem> = listOf(
    DrawerItem("Home", Icons.Filled.Home, "home"),
    DrawerItem("Files", Icons.Filled.Folder, "browser?path=${android.net.Uri.encode(rootPath)}"),
    DrawerItem("Trash", Icons.Filled.DeleteOutline, "trash"),
    DrawerItem("Storage Analyzer", Icons.Filled.Storage, "analyzer"),
    DrawerItem("App Manager", Icons.Filled.Apps, "appmanager"),
    DrawerItem("Vault", Icons.Filled.Lock, "vault"),
    DrawerItem("Network", Icons.Filled.Cloud, "network"),
    DrawerItem("Wi-Fi Transfer", Icons.Filled.Wifi, "wifiserver"),
    DrawerItem("Settings", Icons.Filled.Settings, "settings")
)
