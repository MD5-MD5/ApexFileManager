package com.myapps.apexfiles.ui.viewers

import android.app.Activity
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.myapps.apexfiles.engine.FileOpsEngine
import com.myapps.apexfiles.ui.theme.JetBrainsMono
import java.io.File
import java.io.FileOutputStream

enum class ViewerType { TEXT, IMAGE, MEDIA, PDF, HEX, SQLITE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuiltInViewerScreen(file: File, type: ViewerType, darkTheme: Boolean = false, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val bg = if (darkTheme) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary
    val fg = if (darkTheme) MaterialTheme.colorScheme.onSurface else Color.White

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bg,
                    titleContentColor = fg,
                    navigationIconContentColor = fg,
                    actionIconContentColor = fg
                ),
                title = {
                    Column {
                        Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(FileOpsEngine.formatSize(file.length()), fontSize = 11.sp, color = fg.copy(alpha = 0.8f))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { FileOpsEngine.openWithExternalApp(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, "Open with external app")
                    }
                    IconButton(onClick = { FileOpsEngine.shareFile(context, file) }) {
                        Icon(Icons.Filled.Share, "Share")
                    }
                }
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).navigationBarsPadding()) {
            when (type) {
                ViewerType.TEXT -> TextCodeEditorView(file)
                ViewerType.IMAGE -> ImageEditorView(file)
                ViewerType.MEDIA -> MediaPlayerView(file)
                ViewerType.PDF -> PdfViewer(file)
                ViewerType.HEX -> HexViewer(file)
                ViewerType.SQLITE -> SqliteViewer(file)
            }
        }
    }
}

@Composable
private fun TextCodeEditorView(file: File) {
    val context = LocalContext.current
    var content by remember(file) { mutableStateOf(runCatching { file.readText() }.getOrElse { "Unable to read text: ${it.message}" }) }
    var search by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Find in file...") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                runCatching { file.writeText(content) }
                    .onSuccess { Toast.makeText(context, "Saved ${file.name}", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, "Save failed: ${it.message}", Toast.LENGTH_SHORT).show() }
            }) {
                Icon(Icons.Filled.Save, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save")
            }
        }
        val lines = remember(content) { content.lines().size }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$lines lines • ${content.length} chars", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (search.isNotBlank()) {
                val hits = content.lines().count { it.contains(search, ignoreCase = true) }
                Text("Matches: $hits", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            modifier = Modifier.fillMaxSize(),
            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMono, fontSize = 12.sp, lineHeight = 18.sp)
        )
    }
}

@Composable
private fun ImageEditorView(file: File) {
    val context = LocalContext.current
    var bitmap by remember(file) { mutableStateOf(BitmapFactory.decodeFile(file.absolutePath)) }
    var status by remember { mutableStateOf("${bitmap?.width ?: 0} × ${bitmap?.height ?: 0} px") }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        if (scale > 1f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f; offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = file.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text("Cannot decode image", color = Color.White)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(status, style = MaterialTheme.typography.labelMedium)
            if (scale > 1.05f) {
                TextButton(onClick = { scale = 1f; offsetX = 0f; offsetY = 0f }) { Text("Reset Zoom") }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(onClick = {
                bitmap?.let { b ->
                    val m = Matrix().apply { postRotate(90f) }
                    bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
                    status = "Rotated (${bitmap!!.width} × ${bitmap!!.height} px)"
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.RotateRight, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Rotate 90°")
            }
            FilledTonalButton(onClick = {
                bitmap?.let { b ->
                    bitmap = Bitmap.createScaledBitmap(b, (b.width / 2).coerceAtLeast(1), (b.height / 2).coerceAtLeast(1), true)
                    status = "Resized 50% (${bitmap!!.width} × ${bitmap!!.height} px)"
                }
            }) { Text("Resize 50%") }
            FilledTonalButton(onClick = {
                val ok = FileOpsEngine.stripExifGps(file)
                Toast.makeText(context, if (ok) "GPS EXIF stripped" else "No GPS EXIF found", Toast.LENGTH_SHORT).show()
            }) { Text("Strip GPS") }
            Button(onClick = {
                bitmap?.let { b ->
                    val out = FileOpsEngine.uniqueTarget(file.parentFile!!, "${file.nameWithoutExtension}_edited.png")
                    FileOutputStream(out).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    Toast.makeText(context, "Saved ${out.name}", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Save PNG") }
        }
    }
}

@Composable
private fun MediaPlayerView(file: File) {
    val context = LocalContext.current
    var speed by remember { mutableFloatStateOf(1f) }
    val exoPlayer = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }
    Column(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { PlayerView(it).apply { player = exoPlayer } },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { sp ->
                FilterChip(
                    selected = speed == sp,
                    onClick = { speed = sp; exoPlayer.playbackParameters = PlaybackParameters(sp) },
                    label = { Text("${sp}x") }
                )
            }
            FilledTonalButton(onClick = {
                runCatching { (context as? Activity)?.enterPictureInPictureMode() }
            }) { Text("PiP") }
        }
    }
}

@Composable
private fun PdfViewer(file: File) {
    var pageIdx by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var rendered by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(file, pageIdx) {
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { r ->
                    pageCount = r.pageCount
                    if (pageCount > 0) {
                        val safeIdx = pageIdx.coerceIn(0, pageCount - 1)
                        r.openPage(safeIdx).use { p ->
                            val bmp = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            rendered = bmp
                        }
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF1E293B)), contentAlignment = Alignment.Center) {
            rendered?.let {
                Image(it.asImageBitmap(), "PDF Page", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } ?: CircularProgressIndicator(color = Color.White)
        }
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(enabled = pageIdx > 0, onClick = { pageIdx-- }) { Text("Previous") }
            Text("Page ${if (pageCount == 0) 0 else pageIdx + 1} / $pageCount", fontWeight = FontWeight.SemiBold)
            Button(enabled = pageIdx < pageCount - 1, onClick = { pageIdx++ }) { Text("Next") }
        }
    }
}

@Composable
private fun HexViewer(file: File) {
    val lines = remember(file) {
        runCatching {
            val bytes = file.inputStream().use { ins ->
                val buf = ByteArray(16384); val n = ins.read(buf); if (n > 0) buf.copyOf(n) else ByteArray(0)
            }
            bytes.toList().chunked(16).mapIndexed { idx, chunk ->
                val offset = "%06X".format(idx * 16)
                val hex = chunk.joinToString(" ") { "%02X".format(it) }.padEnd(47, ' ')
                val ascii = chunk.map { b -> val c = b.toInt() and 0xFF; if (c in 32..126) c.toChar() else '.' }.joinToString("")
                "$offset  $hex  |$ascii|"
            }
        }.getOrElse { listOf("Error reading bytes: ${it.message}") }
    }
    LazyColumn(Modifier.fillMaxSize().padding(10.dp)) {
        item {
            Text("Hex dump — first 16 KB (${file.length()} bytes total)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
        }
        items(lines) { line ->
            Text(line, fontFamily = JetBrainsMono, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SqliteViewer(file: File) {
    var tables by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedTable by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(file) {
        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val list = mutableListOf<String>()
                db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                    while (c.moveToNext()) list.add(c.getString(0))
                }
                tables = list
                selectedTable = list.firstOrNull()
            }
        }
    }

    LaunchedEffect(selectedTable) {
        val tbl = selectedTable ?: return@LaunchedEffect
        runCatching {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val out = mutableListOf<String>()
                db.rawQuery("SELECT * FROM `$tbl` LIMIT 100", null).use { c ->
                    out.add(c.columnNames.joinToString(" | "))
                    while (c.moveToNext()) {
                        out.add((0 until c.columnCount).joinToString(" | ") { idx -> runCatching { c.getString(idx) ?: "NULL" }.getOrDefault("[BLOB]") })
                    }
                }
                rows = out
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tables.forEach { t ->
                FilterChip(selected = t == selectedTable, onClick = { selectedTable = t }, label = { Text(t) })
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows) { r ->
                Text(r, fontFamily = JetBrainsMono, fontSize = 11.sp, modifier = Modifier.padding(vertical = 4.dp))
                HorizontalDivider()
            }
        }
    }
}
