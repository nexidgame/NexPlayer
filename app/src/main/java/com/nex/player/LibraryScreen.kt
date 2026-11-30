package com.nex.player

import android.graphics.Bitmap
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private object Thumbs {
    private val cache = object : LruCache<Long, Bitmap>((Runtime.getRuntime().maxMemory() / 10).toInt()) {
        override fun sizeOf(key: Long, value: Bitmap) = value.byteCount
    }

    fun get(id: Long): Bitmap? = cache.get(id)

    suspend fun load(ctx: android.content.Context, v: Video): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { ctx.contentResolver.loadThumbnail(v.uri, Size(320, 180), null) }
            .getOrNull()
            ?.also { cache.put(v.id, it) }
    }
}

private fun sortVideos(l: List<Video>, mode: Int, rev: Boolean): List<Video> {
    val s = when (mode) {
        0 -> l.sortedByDescending { it.added }
        1 -> l.sortedBy { it.title.lowercase() }
        2 -> l.sortedByDescending { it.durationMs }
        else -> l.sortedByDescending { it.size }
    }
    return if (rev) s.reversed() else s
}

private fun sortFolders(l: List<FolderItem>, mode: Int, rev: Boolean): List<FolderItem> {
    val s = when (mode) {
        0 -> l.sortedByDescending { it.newest }
        1 -> l.sortedBy { it.name.lowercase() }
        else -> l.sortedByDescending { it.count }
    }
    return if (rev) s.reversed() else s
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    videos: List<Video>,
    loading: Boolean,
    granted: Boolean,
    tick: Int,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFile: () -> Unit,
    onPlay: (List<Video>, Int) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var folderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var fileSort by remember { mutableIntStateOf(Prefs.fileSort) }
    var folderSort by remember { mutableIntStateOf(Prefs.folderSort) }
    var sortRev by remember { mutableStateOf(Prefs.sortRev) }
    var showSort by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    BackHandler(enabled = folderId != null || searching) {
        if (searching) { searching = false; query = "" } else folderId = null
    }
    LaunchedEffect(searching) { if (searching) runCatching { focus.requestFocus() } }

    val showingFolders = folderId == null && tab == 0 && !searching
    val folders = remember(videos, folderSort, sortRev) {
        sortFolders(
            videos.groupBy { it.folderId }.map { (id, l) ->
                FolderItem(id, l.first().folder, l.size, l.maxOf { it.added })
            }, folderSort, sortRev
        )
    }
    val shown = remember(videos, folderId, query, fileSort, sortRev) {
        var l = if (folderId != null) videos.filter { it.folderId == folderId } else videos
        if (query.isNotBlank()) l = l.filter { it.title.contains(query, ignoreCase = true) }
        sortVideos(l, fileSort, sortRev)
    }
    val folderName = folders.firstOrNull { it.id == folderId }?.name ?: ""

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.background(barColor())) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barColor(),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                    navigationIcon = {
                        if (folderId != null || searching) {
                            IconButton(onClick = {
                                if (searching) { searching = false; query = "" } else folderId = null
                            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                        }
                    },
                    title = {
                        if (searching) {
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text("Cari video", color = Color.White.copy(alpha = 0.7f)) },
                                keyboardOptions = KeyboardOptions.Default,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = Color.White,
                                ),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                        } else {
                            Text(
                                if (folderId != null) folderName else "Nex Player",
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        if (searching) {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Hapus") }
                        } else {
                            IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, "Cari") }
                            Box {
                                IconButton(onClick = { showSort = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Urutkan") }
                                DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                                    val labels = if (showingFolders) listOf("Terbaru", "Nama", "Jumlah video")
                                    else listOf("Terbaru", "Nama", "Durasi", "Ukuran")
                                    val cur = if (showingFolders) folderSort else fileSort
                                    labels.forEachIndexed { i, s ->
                                        DropdownMenuItem(
                                            text = { Text(s) },
                                            trailingIcon = { if (i == cur) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) },
                                            onClick = {
                                                if (showingFolders) { folderSort = i; Prefs.folderSort = i }
                                                else { fileSort = i; Prefs.fileSort = i }
                                                showSort = false
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Balik urutan") },
                                        trailingIcon = { if (sortRev) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) },
                                        onClick = { sortRev = !sortRev; Prefs.sortRev = sortRev; showSort = false },
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, "Menu") }
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(text = { Text("Muat ulang") }, onClick = { showMenu = false; onRefresh() })
                                    DropdownMenuItem(text = { Text("Buka file...") }, onClick = { showMenu = false; onOpenFile() })
                                    DropdownMenuItem(text = { Text("Pengaturan") }, onClick = { showMenu = false; showSettings = true })
                                }
                            }
                        }
                    },
                )
                if (folderId == null && !searching) {
                    Row(Modifier.fillMaxWidth()) {
                        listOf("Folder", "Video").forEachIndexed { i, t ->
                            Column(
                                Modifier.weight(1f).clickable { tab = i }.padding(top = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    t, color = Color.White.copy(alpha = if (tab == i) 1f else 0.65f),
                                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                )
                                Spacer(Modifier.height(10.dp))
                                Box(
                                    Modifier.fillMaxWidth().height(3.dp)
                                        .background(if (tab == i) Color.White else Color.Transparent)
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        when {
            !granted -> CenterMessage(
                Modifier.padding(pad), "Izinkan akses video agar Nex Player dapat menampilkan koleksi Anda.",
                "Beri izin", onRequestPermission,
            )
            loading && videos.isEmpty() -> Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            videos.isEmpty() -> CenterMessage(Modifier.padding(pad), "Belum ada video ditemukan.", "Muat ulang", onRefresh)
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                if (showingFolders) {
                    items(folders, key = { it.id }) { f -> FolderRow(f) { folderId = f.id } }
                } else {
                    itemsIndexed(shown, key = { _, v -> v.id }) { i, v -> VideoRow(v, tick) { onPlay(shown, i) } }
                }
            }
        }
    }

    if (showSettings) SettingsDialog { showSettings = false }
}

@Composable
private fun CenterMessage(modifier: Modifier, text: String, button: String, onClick: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.VideoLibrary, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onClick) { Text(button) }
    }
}

@Composable
private fun FolderRow(f: FolderItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Folder, null, tint = Color.White) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${f.count} video", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun VideoRow(v: Video, tick: Int, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val resume = remember(tick, v.key) { Prefs.getResume(v.key) }
    val isNew = remember(tick, v.key) { !Prefs.isPlayed(v.key) }
    val bmp by produceState(Thumbs.get(v.id), v.id) {
        if (value == null) value = Thumbs.load(ctx, v)
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0B1020)),
        ) {
            bmp?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Text(
                fmtTime(v.durationMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
            if (isNew) {
                Text(
                    "BARU", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (resume > 0 && v.durationMs > 0) {
                LinearProgressIndicator(
                    progress = { (resume.toFloat() / v.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color(0x66000000),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(v.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            val res = if (v.width > 0) " • ${v.width}×${v.height}" else ""
            Text(fmtSize(v.size) + res, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsDialog(onDismiss: () -> Unit) {
    var auto by remember { mutableStateOf(Prefs.autoResume) }
    var scale by remember { mutableFloatStateOf(Prefs.subScale.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        title = { Text("Pengaturan") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Lanjutkan dari posisi terakhir", Modifier.weight(1f))
                    Switch(checked = auto, onCheckedChange = { auto = it; Prefs.autoResume = it })
                }
                Spacer(Modifier.height(16.dp))
                Text("Ukuran subtitle: ${scale.roundToInt()}%")
                Slider(
                    value = scale, onValueChange = { scale = it },
                    onValueChangeFinished = { Prefs.subScale = scale.roundToInt() },
                    valueRange = 50f..250f,
                )
                Spacer(Modifier.height(8.dp))
                Text("Nex Player 1.0.0", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
