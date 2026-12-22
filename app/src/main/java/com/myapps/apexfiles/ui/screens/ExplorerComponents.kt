package com.myapps.apexfiles.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.myapps.apexfiles.data.AppSettings
import com.myapps.apexfiles.data.FileItem
import com.myapps.apexfiles.data.SmartCategory
import com.myapps.apexfiles.data.ThemeMode
import com.myapps.apexfiles.engine.FileOpsEngine
import com.myapps.apexfiles.engine.StorageAnalyzerEngine
import com.myapps.apexfiles.ui.theme.EsColors
import java.io.File

fun fileIcon(item: FileItem): ImageVector = when {
    item.isDirectory -> Icons.Filled.Folder
    item.extension in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") -> Icons.Filled.Image
    item.extension in setOf("mp4", "mkv", "avi", "mov", "webm", "3gp") -> Icons.Filled.VideoFile
    item.extension in setOf("mp3", "wav", "flac", "aac", "ogg", "m4a") -> Icons.Filled.AudioFile
    item.extension == "pdf" -> Icons.Filled.PictureAsPdf
    item.extension in setOf("doc", "docx", "txt", "md", "rtf", "csv") -> Icons.Filled.Description
    item.extension in setOf("xls", "xlsx") -> Icons.Filled.TableChart
    item.extension in setOf("kt", "java", "py", "js", "ts", "html", "htm", "css", "xml", "json", "sh", "c", "cpp") -> Icons.Filled.Code
    item.extension in setOf("zip", "7z", "tar", "gz", "tgz", "rar", "iso") -> Icons.Filled.FolderZip
    item.extension in setOf("apk", "apks", "apkm", "xapk") -> Icons.Filled.Android
    item.extension in setOf("db", "sqlite", "sqlite3") -> Icons.Filled.Storage
    item.extension == "apexenc" || item.extension == "apexvault" -> Icons.Filled.Lock
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
}

fun fileIconColor(item: FileItem): Color = when {
    item.isDirectory -> EsColors.FolderAmber
    item.extension in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") -> EsColors.ImageColor
    item.extension in setOf("mp4", "mkv", "avi", "mov", "webm", "3gp") -> EsColors.VideoColor
    item.extension in setOf("mp3", "wav", "flac", "aac", "ogg", "m4a") -> EsColors.AudioColor
    item.extension == "pdf" -> Color(0xFFDC2626)
    item.extension in setOf("doc", "docx", "txt", "md", "rtf", "csv") -> EsColors.DocumentColor
    item.extension in setOf("xls", "xlsx") -> Color(0xFF16A34A)
    item.extension in setOf("kt", "java", "py", "js", "ts", "html", "htm", "css", "xml", "json", "sh", "c", "cpp") -> EsColors.CodeColor
    item.extension in setOf("zip", "7z", "tar", "gz", "tgz", "rar", "iso") -> EsColors.ArchiveColor
    item.extension in setOf("apk", "apks", "apkm", "xapk") -> EsColors.ApkColor
    item.extension in setOf("db", "sqlite", "sqlite3") -> EsColors.DbColor
    item.extension == "apexenc" || item.extension == "apexvault" -> EsColors.EncryptedColor
    else -> Color(0xFF64748B)
}

fun categoryVisual(category: SmartCategory): Pair<ImageVector, Color> = when (category) {
    SmartCategory.IMAGES -> Icons.Filled.Image to EsColors.ImageColor
    SmartCategory.VIDEOS -> Icons.Filled.Movie to EsColors.VideoColor
    SmartCategory.AUDIO -> Icons.Filled.MusicNote to EsColors.AudioColor
    SmartCategory.DOCUMENTS -> Icons.Filled.Description to EsColors.DocumentColor
    SmartCategory.APKS -> Icons.Filled.Android to EsColors.ApkColor
    SmartCategory.ARCHIVES -> Icons.Filled.FolderZip to EsColors.ArchiveColor
    SmartCategory.DOWNLOADS -> Icons.Filled.Download to EsColors.DownloadColor
    SmartCategory.SCREENSHOTS -> Icons.Filled.Screenshot to EsColors.ScreenshotColor
    SmartCategory.RECENT -> Icons.Filled.Schedule to EsColors.RecentColor
}

@Composable
fun FileThumbnail(
    item: FileItem,
    showThumbnails: Boolean,
    size: Dp = 42.dp
) {
    val isImage = showThumbnails && !item.isDirectory &&
        item.extension in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    val tint = fileIconColor(item)

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isImage) MaterialTheme.colorScheme.surfaceVariant else tint.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center
    ) {
        if (isImage) {
            AsyncImage(
                model = item.file,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = fileIcon(item),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.58f)
            )
        }
    }
}

@Composable
fun ProBadge(text: String = "PRO") {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                Brush.horizontalGradient(listOf(EsColors.ProGold, EsColors.ProGoldDark))
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.WorkspacePremium,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = text,
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
    }
}

@Composable
fun EsStorageRingGauge(
    usedRatio: Float,
    ringColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    size: Dp = 84.dp,
    strokeWidth: Dp = 9.dp
) {
    val animated by animateFloatAsState(
        targetValue = usedRatio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700),
        label = "storage_ring"
    )
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            val inset = strokeWidth.toPx() / 2f
            val arcSize = Size(this.size.width - strokeWidth.toPx(), this.size.height - strokeWidth.toPx())
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
            drawArc(
                color = if (animated > 0.88f) EsColors.TrashColor else ringColor,
                startAngle = 135f,
                sweepAngle = 270f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${(animated * 100).toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Used",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EsCategoryTile(
    category: SmartCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, color) = categoryVisual(category)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp)
            .testTag("cat_${category.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.linearGradient(listOf(color, color.copy(alpha = 0.78f)))
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = category.title, tint = Color.White, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = category.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun EsToolShortcutTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    isPro: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isPro) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(EsColors.ProGold)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun EsBottomToolbar(
    showDashboard: Boolean,
    selectedCount: Int,
    clipboardCount: Int,
    clipboardIsMove: Boolean,
    tabCount: Int,
    onNew: () -> Unit,
    onSearch: () -> Unit,
    onAnalyze: () -> Unit,
    onTabs: () -> Unit,
    onTools: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onSelectionMore: () -> Unit,
    onPaste: () -> Unit,
    onCancelClipboard: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            when {
                selectedCount > 0 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomBarAction(Icons.Outlined.ContentCopy, "Copy", Modifier.weight(1f).testTag("bar_copy"), onClick = onCopy)
                        BottomBarAction(Icons.Outlined.ContentCut, "Cut", Modifier.weight(1f).testTag("bar_cut"), onClick = onCut)
                        BottomBarAction(Icons.Outlined.Delete, "Delete", Modifier.weight(1f).testTag("bar_delete"), tint = EsColors.TrashColor, onClick = onDelete)
                        BottomBarAction(
                            Icons.Outlined.DriveFileRenameOutline,
                            if (selectedCount == 1) "Rename" else "Batch",
                            Modifier.weight(1f).testTag("bar_rename"),
                            onClick = onRename
                        )
                        BottomBarAction(Icons.Filled.MoreHoriz, "More", Modifier.weight(1f).testTag("bar_more"), onClick = onSelectionMore)
                    }
                }
                clipboardCount > 0 && !showDashboard -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            if (clipboardIsMove) Icons.AutoMirrored.Filled.DriveFileMove else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "$clipboardCount item(s) ready to ${if (clipboardIsMove) "move" else "copy"}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = onCancelClipboard) { Text("Cancel") }
                        Button(onClick = onPaste, modifier = Modifier.testTag("bar_paste")) {
                            Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste")
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomBarAction(
                            Icons.Outlined.CreateNewFolder,
                            if (showDashboard) "Storage" else "New",
                            Modifier.weight(1f).testTag("bar_new"),
                            onClick = onNew
                        )
                        BottomBarAction(Icons.Outlined.Search, "Search", Modifier.weight(1f).testTag("bar_search"), onClick = onSearch)
                        BottomBarAction(Icons.Outlined.PieChart, "Analyze", Modifier.weight(1f).testTag("bar_analyze"), onClick = onAnalyze)
                        BottomBarAction(
                            Icons.Outlined.Tab,
                            "Tabs ($tabCount)",
                            Modifier.weight(1f).testTag("bar_tabs"),
                            onClick = onTabs
                        )
                        BottomBarAction(Icons.Outlined.Widgets, "Tools", Modifier.weight(1f).testTag("bar_tools"), onClick = onTools)
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomBarAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EsDrawerContent(
    showDashboard: Boolean,
    currentPath: String,
    rootPath: String,
    bookmarks: List<String>,
    showHidden: Boolean,
    dualPane: Boolean,
    settings: AppSettings,
    onHome: () -> Unit,
    onNavigate: (String) -> Unit,
    onOpenCategory: (SmartCategory) -> Unit,
    onOpenTool: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onToggleHidden: () -> Unit,
    onToggleDualPane: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val (total, free) = remember { StorageAnalyzerEngine.getStatFs() }
    val used = total - free
    val pct = if (total > 0) used.toFloat() / total else 0f

    ModalDrawerSheet(
        modifier = Modifier.width(308.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        // Branded ES Royal Blue Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(EsColors.ClassicBlueDark, EsColors.ClassicBlue, EsColors.ClassicBlueLight)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.FolderSpecial,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Apex ES",
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            ProBadge("PRO")
                        }
                        Text(
                            "All Premium Features Unlocked",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { pct },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = EsColors.ProGold,
                        trackColor = Color.White.copy(alpha = 0.28f)
                    )
                    Text(
                        "${FileOpsEngine.formatSize(used)} / ${FileOpsEngine.formatSize(total)} • ${FileOpsEngine.formatSize(free)} free",
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            item { DrawerSectionTitle("LOCAL") }
            item {
                DrawerRow("Home Dashboard", Icons.Filled.Home, selected = showDashboard, tint = EsColors.ClassicBlue, onClick = onHome)
                DrawerRow("Internal Storage", Icons.Filled.PhoneAndroid, selected = !showDashboard && currentPath == rootPath, tint = EsColors.DownloadColor) { onNavigate(rootPath) }
                DrawerRow("Downloads", Icons.Filled.Download, selected = !showDashboard && currentPath == "$rootPath/Download", tint = EsColors.AudioColor) { onNavigate("$rootPath/Download") }
                DrawerRow("Device Root (/)", Icons.Filled.Terminal, selected = !showDashboard && currentPath == "/", tint = EsColors.RootColor) { onNavigate("/") }
            }

            item { DrawerSectionTitle("LIBRARY") }
            items(
                listOf(
                    SmartCategory.IMAGES,
                    SmartCategory.AUDIO,
                    SmartCategory.VIDEOS,
                    SmartCategory.DOCUMENTS,
                    SmartCategory.APKS,
                    SmartCategory.ARCHIVES
                )
            ) { cat ->
                val (ic, color) = categoryVisual(cat)
                DrawerRow(cat.title, ic, selected = false, tint = color) { onOpenCategory(cat) }
            }

            item { DrawerSectionTitle("NETWORK (PRO)") }
            item {
                DrawerRow("View on PC (Wi-Fi)", Icons.Filled.Wifi, tint = EsColors.NetworkColor) { onOpenTool("network") }
                DrawerRow("LAN / SMB / FTP / WebDAV", Icons.Filled.Lan, tint = EsColors.ClassicBlue) { onOpenTool("network") }
            }

            item { DrawerSectionTitle("PREMIUM TOOLS") }
            item {
                DrawerRow("Space Analyzer & Cleaner", Icons.Filled.PieChart, tint = EsColors.ArchiveColor) { onOpenTool("analyzer") }
                DrawerRow("App Manager & APK Backup", Icons.Filled.Apps, tint = EsColors.ApkColor) { onOpenTool("apps") }
                DrawerRow("AES-256 Private Vault", Icons.Filled.Lock, tint = EsColors.VaultColor) { onOpenTool("vault") }
                DrawerRow("Recycle Bin", Icons.Filled.Delete, tint = EsColors.TrashColor) { onOpenTool("trash") }
                DrawerRow("Folder Compare & Sync", Icons.Filled.CompareArrows, tint = EsColors.SyncColor) { onOpenTool("sync") }
                DrawerRow("USB OTG / Shizuku / Root", Icons.Filled.Usb, tint = EsColors.RootColor) { onOpenTool("system") }
            }

            if (bookmarks.isNotEmpty()) {
                item { DrawerSectionTitle("FAVORITES / BOOKMARKS") }
                items(bookmarks) { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onNavigate(bm) }
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Star, null, tint = EsColors.ProGold, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(
                            File(bm).name.ifEmpty { "Internal Storage" },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onRemoveBookmark(bm) }) {
                            Icon(Icons.Filled.Close, "Remove bookmark", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DrawerSectionTitle("VIEW & SETTINGS")
                DrawerSwitchRow("Show Hidden Files", Icons.Filled.Visibility, showHidden, onToggleHidden)
                DrawerSwitchRow("Dual-Pane Split View", Icons.Filled.Splitscreen, dualPane, onToggleDualPane)
                DrawerSwitchRow(
                    "Dark Mode",
                    Icons.Filled.DarkMode,
                    settings.themeMode == ThemeMode.DARK || settings.themeMode == ThemeMode.AMOLED,
                    onToggleTheme
                )
                DrawerRow("Settings & Personalization", Icons.Filled.Settings, tint = EsColors.RootColor) { onOpenTool("settings") }
            }
        }
    }
}

@Composable
private fun DrawerSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun DrawerRow(
    label: String,
    icon: ImageVector,
    selected: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.primary else tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DrawerSwitchRow(
    label: String,
    icon: ImageVector,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onToggle)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}
