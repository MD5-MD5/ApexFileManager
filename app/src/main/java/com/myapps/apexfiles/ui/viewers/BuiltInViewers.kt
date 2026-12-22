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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.myapps.apexfiles.engine.FileOpsEngine
import java.io.File
import java.io.FileOutputStream

enum class ViewerType { TEXT, IMAGE, MEDIA, PDF, HEX, SQLITE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuiltInViewerScreen(file: File, type: ViewerType, onClose: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(file.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, "Back") }
                }
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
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
                label = { Text("Find in file") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                runCatching { file.writeText(content) }
                    .onSuccess { Toast.makeText(context, "Saved ${file.name}", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, "Save failed: ${it.message}", Toast.LENGTH_SHORT).show() }
            }) {
                Icon(Icons.Default.Save, null)
                Spacer(Modifier.width(4.dp))
                Text("Save")
            }
        }
        if (search.isNotBlank()) {
            val hits = content.lines().count { it.contains(search, ignoreCase = true) }
            Text("Matching lines: $hits", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 4.dp))
        }
        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            modifier = Modifier.fillMaxSize().padding(top = 8.dp),
            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        )
    }
}

@Composable
private fun ImageEditorView(file: File) {
    val context = LocalContext.current
    var bitmap by remember(file) { mutableStateOf(BitmapFactory.decodeFile(file.absolutePath)) }
    var status by remember { mutableStateOf("${bitmap?.width ?: 0} x ${bitmap?.height ?: 0}") }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black), contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text("Cannot decode image", color = Color.White)
            }
        }
        Text(status, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(onClick = {
                bitmap?.let { b ->
                    val m = Matrix().apply { postRotate(90f) }
                    bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
                    status = "Rotated (${bitmap!!.width} x ${bitmap!!.height})"
                }
            }) {
                Icon(Icons.Default.RotateRight, null); Spacer(Modifier.width(4.dp)); Text("Rotate 90°")
            }
            FilledTonalButton(onClick = {
                bitmap?.let { b ->
                    bitmap = Bitmap.createScaledBitmap(b, (b.width / 2).coerceAtLeast(1), (b.height / 2).coerceAtLeast(1), true)
                    status = "Resized 50% (${bitmap!!.width} x ${bitmap!!.height})"
                }
            }) { Text("Resize 50%") }
            FilledTonalButton(onClick = {
                val ok = FileOpsEngine.stripExifGps(file)
                Toast.makeText(context, if (ok) "GPS EXIF stripped" else "No EXIF stripped", Toast.LENGTH_SHORT).show()
            }) { Text("Strip GPS EXIF") }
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
                    onClick = {
                        speed = sp
                        exoPlayer.playbackParameters = PlaybackParameters(sp)
                    },
                    label = { Text("${sp}x") }
                )
            }
            FilledTonalButton(onClick = {
                (context as? Activity)?.enterPictureInPictureMode()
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
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.DarkGray), contentAlignment = Alignment.Center) {
            rendered?.let {
                Image(it.asImageBitmap(), "PDF Page", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } ?: Text("Loading PDF...", color = Color.White)
        }
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(enabled = pageIdx > 0, onClick = { pageIdx-- }) { Text("Previous") }
            Text("Page ${if (pageCount == 0) 0 else pageIdx + 1} / $pageCount")
            Button(enabled = pageIdx < pageCount - 1, onClick = { pageIdx++ }) { Text("Next") }
        }
    }
}

@Composable
private fun HexViewer(file: File) {
    val lines = remember(file) {
        runCatching {
            val bytes = file.inputStream().use { ins -> val buf = ByteArray(16384); val n = ins.read(buf); if (n > 0) buf.copyOf(n) else ByteArray(0) }
            bytes.toList().chunked(16).mapIndexed { idx, chunk ->
                val offset = "%06X".format(idx * 16)
                val hex = chunk.joinToString(" ") { "%02X".format(it) }.padEnd(47, ' ')
                val ascii = chunk.map { b -> val c = b.toInt() and 0xFF; if (c in 32..126) c.toChar() else '.' }.joinToString("")
                "$offset  $hex  |$ascii|"
            }
        }.getOrElse { listOf("Error reading bytes: ${it.message}") }
    }
    LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
        item {
            Text("Showing first 16 KB (${file.length()} bytes total)", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
        }
        items(lines) { line ->
            Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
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
                db.rawQuery("SELECT * FROM `" + tbl + "` LIMIT 100", null).use { c ->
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
                Text(r, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                HorizontalDivider()
            }
        }
    }
}
