package com.nex.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.LruCache
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Gambar dianggap hitam bila rata-rata kecerahannya sangat rendah. */
private fun brightness(b: Bitmap): Int {
    var sum = 0
    for (y in 0 until 12) for (x in 0 until 12) {
        val p = b.getPixel((b.width - 1) * x / 11, (b.height - 1) * y / 11)
        sum += (android.graphics.Color.red(p) * 3 + android.graphics.Color.green(p) * 6 + android.graphics.Color.blue(p)) / 10
    }
    return sum / 144
}

/** Thumbnail sistem; kalau hitam, cari frame yang lebih terang di bagian lain video. */
internal fun smartThumb(ctx: Context, uri: android.net.Uri, size: Int): Bitmap? {
    var best = runCatching { ctx.contentResolver.loadThumbnail(uri, Size(size, size), null) }.getOrNull()
    var score = best?.let { brightness(it) } ?: -1
    if (score >= 30) return best
    val r = android.media.MediaMetadataRetriever()
    runCatching {
        r.setDataSource(ctx, uri)
        val dur = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        for (percent in intArrayOf(10, 25, 40, 60)) {
            val b = r.getScaledFrameAtTime(dur * percent * 10,
                android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size) ?: continue
            val s = brightness(b)
            if (s > score) { best = b; score = s }
            if (s >= 30) break
        }
    }
    r.release()
    return best
}

internal object Thumbs {
    private val cache = object : LruCache<Long, Bitmap>((Runtime.getRuntime().maxMemory() / 10).toInt()) {
        override fun sizeOf(key: Long, value: Bitmap) = value.byteCount
    }

    fun get(id: Long): Bitmap? = cache.get(id)

    suspend fun load(ctx: Context, v: Video): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { smartThumb(ctx, v.uri, 720) }
            .getOrNull()
            ?.also { cache.put(v.id, it) }
    }
}

@Composable
internal fun rememberThumb(v: Video): ImageBitmap? {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(Thumbs.get(v.id)?.asImageBitmap(), v.id) {
        if (value == null) value = Thumbs.load(ctx, v)?.asImageBitmap()
    }
    return bmp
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

private sealed interface Dlg {
    data object Info : Dlg
    data object Mark : Dlg
    data object Rename : Dlg
    data object Delete : Dlg
    data object Decoder : Dlg
    data object NeedPerm : Dlg
    data object Busy : Dlg
    data class Picker(val move: Boolean) : Dlg
}

private const val MSG_FOLDER_PLAYLIST =
    "Pilih berkas video saja. Folder dan berkas audio tidak dapat ditambahkan ke daftar putar video."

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
    onPlay: (List<Video>, Int, Int) -> Unit,
    initialPlaylist: Long? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var folderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var fileSort by remember { mutableIntStateOf(Prefs.fileSort) }
    var folderSort by remember { mutableIntStateOf(Prefs.folderSort) }
    var sortRev by remember { mutableStateOf(Prefs.sortRev) }
    var showSort by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSelMenu by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    var selected by remember { mutableStateOf(setOf<Long>()) }
    var selecting by remember { mutableStateOf(false) }
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var markTick by remember { mutableIntStateOf(0) }
    var playlists by remember { mutableStateOf(Prefs.playlists()) }
    var openPl by rememberSaveable { mutableStateOf<Long?>(null) }
    var addingTo by remember { mutableStateOf<Long?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var createMode by remember { mutableIntStateOf(0) } // 1 = dari seleksi, 2 = dari tab/daftar
    var plMenu by remember { mutableStateOf<Long?>(null) }
    var plRename by remember { mutableStateOf<Long?>(null) }
    var plDelete by remember { mutableStateOf<Long?>(null) }
    var propVideo by remember { mutableStateOf<Video?>(null) }
    var hidF by remember { mutableStateOf(Prefs.hiddenFolders()) }
    var hidV by remember { mutableStateOf(Prefs.hiddenVideos()) }
    var showHidden by remember { mutableStateOf(Prefs.showHidden) }

    fun clearSel() { selected = emptySet(); selecting = false }

    LaunchedEffect(initialPlaylist) {
        if (initialPlaylist != null) { tab = 1; openPl = initialPlaylist }
    }

    val visible = remember(videos, hidF, hidV, showHidden) {
        if (showHidden) videos else videos.filter { it.folderId !in hidF && it.id !in hidV }
    }
    val showingFolders = folderId == null && tab == 0 && !searching
    val inPlaylistTab = folderId == null && tab == 1 && !searching

    val folders = remember(visible, folderSort, sortRev) {
        sortFolders(
            visible.groupBy { it.folderId }.map { (id, l) ->
                val first = l.first()
                FolderItem(
                    id, first.folder, l.size, l.maxOf { it.added },
                    File(first.path).parent ?: "", l.sumOf { it.size },
                )
            }, folderSort, sortRev
        )
    }
    val byId = remember(visible) { visible.associateBy { it.id } }
    val shown = remember(visible, folderId, query, fileSort, sortRev, searching) {
        var l = when {
            folderId != null -> visible.filter { it.folderId == folderId }
            searching -> visible
            else -> visible
        }
        if (query.isNotBlank()) l = l.filter { it.title.contains(query, ignoreCase = true) }
        sortVideos(l, fileSort, sortRev)
    }
    val folderName = folders.firstOrNull { it.id == folderId }?.name ?: ""
    val newCounts = remember(visible, tick, markTick) {
        visible.groupBy { it.folderId }.mapValues { e -> e.value.count { !Prefs.isPlayed(it.key) } }
    }
    val lastVideo = remember(visible, tick, markTick) {
        visible.maxByOrNull { Prefs.lastPlayed(it.key) }?.takeIf { Prefs.lastPlayed(it.key) > 0 }
    }
    fun continuePlay() {
        val list = if (folderId != null) shown else sortVideos(visible, fileSort, sortRev)
        if (list.isEmpty()) return
        val idx = lastVideo?.let { lv -> list.indexOfFirst { it.id == lv.id } }?.takeIf { it >= 0 } ?: 0
        onPlay(list, idx, 0)
    }

    fun selectedFolders(): List<FolderItem> = if (showingFolders) folders.filter { it.id in selected } else emptyList()
    fun selectedVideos(): List<Video> =
        if (showingFolders) sortVideos(visible.filter { it.folderId in selected }, fileSort, sortRev)
        else shown.filter { it.id in selected }
    val allHidden = if (showingFolders) selected.isNotEmpty() && selected.all { it in hidF }
    else selected.isNotEmpty() && selected.all { it in hidV }

    BackHandler(enabled = selecting || folderId != null || searching || tab != 0) {
        when {
            selecting -> clearSel()
            searching -> { searching = false; query = "" }
            folderId != null -> folderId = null
            else -> tab = 0
        }
    }
    LaunchedEffect(searching) { if (searching) runCatching { focus.requestFocus() } }

    fun toggle(id: Long) { selected = if (id in selected) selected - id else selected + id }
    fun startSel(id: Long) {
        selecting = true
        toggle(id)
    }
    fun selectAll() {
        val ids = if (showingFolders) folders.map { it.id } else shown.map { it.id }
        selected = if (selected.size == ids.size) emptySet() else ids.toSet()
    }

    fun needAllFiles(): Boolean {
        if (FileOps.hasAllFiles()) return false
        dlg = Dlg.NeedPerm
        return true
    }
    fun openAllFilesSettings() {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }.onFailure {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    fun playSelected(decoder: Int) {
        val l = selectedVideos()
        if (l.isEmpty()) { toast("Tidak ada video untuk diputar"); return }
        clearSel()
        onPlay(l, 0, decoder)
    }
    fun share() {
        val uris = ArrayList<Uri>(selectedVideos().map { it.uri })
        if (uris.isEmpty()) return
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.type = "video/*"
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Bagikan"))
    }
    fun hideSelected() {
        val hide = !allHidden
        if (showingFolders) Prefs.setHiddenFolders(selected, hide) else Prefs.setHiddenVideos(selected, hide)
        hidF = Prefs.hiddenFolders(); hidV = Prefs.hiddenVideos()
        toast(if (hide) "Disembunyikan. Aktifkan \"Tampilkan item tersembunyi\" di menu untuk melihatnya." else "Item ditampilkan kembali")
        clearSel()
    }
    fun playlistAction() {
        if (showingFolders) { toast(MSG_FOLDER_PLAYLIST); return }
        showAddSheet = true
    }
    fun addSelectedTo(pl: Playlist) {
        val n = Prefs.addToPlaylist(pl.id, selected)
        playlists = Prefs.playlists()
        toast(if (n > 0) "$n video ditambahkan ke daftar putar '${pl.name}'" else "Video sudah ada di daftar putar '${pl.name}'")
        showAddSheet = false
        clearSel()
    }
    fun applyMark(which: Int) {
        selectedVideos().forEach {
            when (which) {
                0 -> Prefs.markLast(it.key)
                1 -> Prefs.markNew(it.key)
                2 -> Prefs.markDone(it.key)
                else -> Prefs.markNone(it.key)
            }
        }
        markTick++
        dlg = null
        clearSel()
    }

    Box(Modifier.fillMaxSize().background(Color.White)) {
    Box(
        Modifier.fillMaxWidth().height(240.dp)
            .background(Brush.verticalGradient(listOf(NexColors.GradTop, Color.White)))
    )
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            val n = selected.size
            val total = if (showingFolders) folders.size else shown.size
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = NexColors.Ink,
                        navigationIconContentColor = NexColors.Ink,
                        actionIconContentColor = NexColors.Ink,
                    ),
                    navigationIcon = {
                        when {
                            selecting -> IconButton(onClick = { clearSel() }) { Icon(Icons.Filled.Close, "Batal pilih") }
                            folderId != null || searching || tab != 0 -> IconButton(onClick = {
                                when {
                                    searching -> { searching = false; query = "" }
                                    folderId != null -> folderId = null
                                    else -> tab = 0
                                }
                            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                            else -> {}
                        }
                    },
                    title = {
                        when {
                            selecting -> Text("$n / $total Dipilih", fontSize = 18.sp)
                            searching -> TextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text("Cari video", color = NexColors.Muted) },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedTextColor = NexColors.Ink,
                                    unfocusedTextColor = NexColors.Ink,
                                    cursorColor = NexColors.Ink,
                                ),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                            else -> Text(
                                when {
                                    folderId != null -> folderName
                                    tab == 1 -> "Video Playlist"
                                    tab == 2 -> "Semua Video"
                                    else -> "Folder"
                                },
                                fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        when {
                            selecting -> {
                                IconButton(enabled = n > 0, onClick = { playSelected(0) }) { Icon(Icons.Filled.PlayArrow, "Putar") }
                                IconButton(enabled = n > 0, onClick = { dlg = Dlg.Info }) { Icon(Icons.Filled.Info, "Info") }
                                Box {
                                    IconButton(onClick = { showSelMenu = true }) { Icon(Icons.Filled.MoreVert, "Menu") }
                                    DropdownMenu(
                                        expanded = showSelMenu, onDismissRequest = { showSelMenu = false },
                                        containerColor = Color.White,
                                    ) {
                                        DropdownMenuItem(
                                            text = { MenuText("Mainkan pakai…") }, enabled = n > 0,
                                            trailingIcon = { Text("▸", color = NexColors.Ink) },
                                            onClick = { showSelMenu = false; dlg = Dlg.Decoder },
                                        )
                                        DropdownMenuItem(
                                            text = { MenuText("Bagikan") }, enabled = n > 0,
                                            onClick = { showSelMenu = false; share() },
                                        )
                                        DropdownMenuItem(
                                            text = { MenuText(if (allHidden) "Tampilkan" else "Sembunyikan") }, enabled = n > 0,
                                            onClick = { showSelMenu = false; hideSelected() },
                                        )
                                    }
                                }
                            }
                            searching -> {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Hapus") }
                                }
                            }
                            else -> {
                                IconButton(onClick = { clearSel(); searching = true }) { Icon(Icons.Filled.Search, "Cari") }
                                Box {
                                    IconButton(onClick = { showSort = true }) { Icon(Icons.Filled.ViewQuilt, "Urutkan") }
                                    DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }, containerColor = Color.White) {
                                        val labels = if (showingFolders) listOf("Terbaru", "Nama", "Jumlah video")
                                        else listOf("Terbaru", "Nama", "Durasi", "Ukuran")
                                        val cur = if (showingFolders) folderSort else fileSort
                                        labels.forEachIndexed { i, s ->
                                            DropdownMenuItem(
                                                text = { MenuText(s) },
                                                trailingIcon = { if (i == cur) Icon(Icons.Filled.Check, null, tint = NexColors.Link) },
                                                onClick = {
                                                    if (showingFolders) { folderSort = i; Prefs.folderSort = i }
                                                    else { fileSort = i; Prefs.fileSort = i }
                                                    showSort = false
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { MenuText("Balik urutan") },
                                            trailingIcon = { if (sortRev) Icon(Icons.Filled.Check, null, tint = NexColors.Link) },
                                            onClick = { sortRev = !sortRev; Prefs.sortRev = sortRev; showSort = false },
                                        )
                                    }
                                }
                                Box {
                                    IconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, "Menu") }
                                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }, containerColor = Color.White) {
                                        DropdownMenuItem(text = { MenuText("Muat ulang") }, onClick = { showMenu = false; onRefresh() })
                                        DropdownMenuItem(text = { MenuText("Buka file...") }, onClick = { showMenu = false; onOpenFile() })
                                        DropdownMenuItem(
                                            text = { MenuText("Tampilkan item tersembunyi") },
                                            trailingIcon = { if (showHidden) Icon(Icons.Filled.Check, null, tint = NexColors.Link) },
                                            onClick = { showMenu = false; showHidden = !showHidden; Prefs.showHidden = showHidden },
                                        )
                                        DropdownMenuItem(text = { MenuText("Pengaturan") }, onClick = { showMenu = false; showSettings = true })
                                    }
                                }
                            }
                        }
                    },
                )
                if (folderId == null && !searching && tab != 1) {
                    ChipsRow(tab) { i -> clearSel(); tab = if (tab == i) 0 else i }
                }
            }
        },
        bottomBar = {
            if (selecting) {
                val n = selected.size
                Column(Modifier.background(Color.White)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(NexColors.Divider))
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BarIcon(Icons.Filled.Check, "Pilih semua", true) { selectAll() }
                        BarIcon(Icons.Filled.OpenWith, "Pindah", n > 0) { if (!needAllFiles()) dlg = Dlg.Picker(true) }
                        BarIcon(Icons.Filled.ContentCopy, "Salin", n > 0) { if (!needAllFiles()) dlg = Dlg.Picker(false) }
                        BarIcon(Icons.AutoMirrored.Filled.PlaylistPlay, "Daftar putar", n > 0) { playlistAction() }
                        BarIcon(Icons.AutoMirrored.Outlined.Label, "Tandai sebagai", n > 0) { dlg = Dlg.Mark }
                        BarIcon(Icons.Filled.Edit, "Ganti nama", n == 1) { if (!needAllFiles()) dlg = Dlg.Rename }
                        BarIcon(Icons.Filled.Delete, "Hapus", n > 0) { if (!needAllFiles()) dlg = Dlg.Delete }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!selecting && granted && visible.isNotEmpty() && !searching && !inPlaylistTab) {
                FloatingActionButton(
                    onClick = { continuePlay() },
                    containerColor = NexColors.Accent, contentColor = Color.White,
                    shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(6.dp, 6.dp, 6.dp, 6.dp),
                    modifier = Modifier.size(58.dp),
                ) { Icon(Icons.Filled.PlayArrow, "Lanjutkan", Modifier.size(34.dp)) }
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
            inPlaylistTab -> PlaylistTab(
                Modifier.padding(pad), playlists, byId,
                onCreate = { createMode = 2 },
                onOpen = { openPl = it.id },
                onMenu = { plMenu = it.id },
            )
            visible.isEmpty() -> CenterMessage(Modifier.padding(pad), "Belum ada video ditemukan.", "Muat ulang", onRefresh)
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(top = 2.dp, bottom = 92.dp),
            ) {
                if (showingFolders) {
                    items(folders, key = { it.id }) { f ->
                        FolderRow(
                            f, newCount = newCounts[f.id] ?: 0, isLast = lastVideo?.folderId == f.id,
                            hidden = f.id in hidF, selected = f.id in selected,
                            onClick = { if (selecting) toggle(f.id) else { clearSel(); folderId = f.id } },
                            onLong = { if (selecting) toggle(f.id) else startSel(f.id) },
                        )
                    }
                } else {
                    itemsIndexed(shown, key = { _, v -> v.id }) { i, v ->
                        VideoRow(
                            v, tick + markTick, isLast = lastVideo?.id == v.id,
                            hidden = v.id in hidV || v.folderId in hidF, selected = v.id in selected,
                            onMore = { if (!selecting) startSel(v.id) },
                            onClick = { if (selecting) toggle(v.id) else onPlay(shown, i, 0) },
                            onLong = { if (selecting) toggle(v.id) else startSel(v.id) },
                        )
                    }
                }
            }
        }
    }

    // ---------- layar daftar putar ----------
    val curPl = playlists.firstOrNull { it.id == openPl }
    if (curPl != null) {
        val vids = curPl.ids.mapNotNull { byId[it] }
        PlaylistDetailScreen(
            name = curPl.name,
            videos = vids,
            onBack = { openPl = null },
            onPlay = { l, i -> onPlay(l, i, 0) },
            onAddVideos = { addingTo = curPl.id },
            onRemove = {
                Prefs.removeFromPlaylist(curPl.id, listOf(it.id))
                playlists = Prefs.playlists()
                toast("Video dihapus dari daftar putar")
            },
            onClear = {
                Prefs.clearPlaylist(curPl.id)
                playlists = Prefs.playlists()
                toast("Daftar putar dikosongkan")
            },
            onPlayNext = {
                if (PlaylistHolder.playNext(it)) toast("Akan dimainkan berikutnya") else onPlay(listOf(it), 0, 0)
            },
            onProperties = { propVideo = it },
            onPin = {
                if (!pinPlaylistShortcut(ctx, curPl)) toast("Launcher tidak mendukung pintasan layar depan")
            },
        )
    }
    val addPl = playlists.firstOrNull { it.id == addingTo }
    if (addPl != null) {
        AddVideosScreen(
            videos = visible.sortedBy { it.title.lowercase() },
            alreadyIn = addPl.ids.toSet(),
            onConfirm = { ids ->
                val n = Prefs.addToPlaylist(addPl.id, ids)
                playlists = Prefs.playlists()
                toast("$n video ditambahkan ke daftar putar '${addPl.name}'")
                addingTo = null
            },
            onClose = { addingTo = null },
        )
    }
    }

    // ---------- dialog ----------
    when (val d = dlg) {
        Dlg.Info -> {
            val sf = selectedFolders()
            val sv = selectedVideos()
            val info by produceState<InfoData?>(null) {
                value = withContext(Dispatchers.IO) { FileOps.buildInfo(sf, sv, sf.isNotEmpty()) }
            }
            info?.let { InfoDialog(it) { dlg = null } }
        }
        Dlg.Mark -> OptionDialog(
            "Tandai sebagai", listOf("Terakhir dimainkan", "Baru", "Selesai", "Tidak ada"),
            onPick = { applyMark(it) }, onDismiss = { dlg = null },
        )
        Dlg.Decoder -> OptionDialog(
            "Mainkan pakai…", listOf("Dekoder HW", "Dekoder HW+", "Dekoder SW"),
            onPick = { dlg = null; playSelected(it) }, onDismiss = { dlg = null },
        )
        Dlg.Rename -> {
            val folder = selectedFolders().firstOrNull()
            val video = if (folder == null) selectedVideos().firstOrNull() else null
            val file = folder?.let { File(it.path) } ?: video?.let { File(it.path) }
            if (file == null) { dlg = null } else {
                TextInputDialog(
                    title = "Ganti nama menjadi",
                    initial = if (folder != null) file.name else file.nameWithoutExtension,
                    onOk = { input ->
                        val newName = if (folder != null || file.extension.isEmpty()) input.trim()
                        else input.trim() + "." + file.extension
                        dlg = Dlg.Busy
                        scope.launch {
                            val ok = FileOps.rename(ctx, file, newName)
                            dlg = null
                            toast(if (ok) "Nama diganti" else "Gagal mengganti nama (nama sudah dipakai atau tidak valid)")
                            clearSel()
                            onRefresh()
                        }
                    },
                    onDismiss = { dlg = null },
                )
            }
        }
        Dlg.Delete -> {
            val sf = selectedFolders()
            val sv = selectedVideos()
            val isFolder = sf.isNotEmpty()
            ConfirmDialog(
                title = "Hapus",
                message = if (isFolder) "Semua berkas video di lokasi folder akan dihapus secara permanen."
                else "Berkas video yang dipilih akan dihapus secara permanen.",
                names = if (isFolder) sf.map { it.name } else sv.map { File(it.path).name },
                onOk = {
                    dlg = Dlg.Busy
                    scope.launch {
                        val n = FileOps.delete(ctx, sv.map { File(it.path) })
                        sv.forEach { Prefs.clearResume(it.key) }
                        Prefs.removeVideosEverywhere(sv.map { it.id })
                        playlists = Prefs.playlists()
                        dlg = null
                        toast("$n video dihapus")
                        clearSel()
                        onRefresh()
                    }
                },
                onDismiss = { dlg = null },
            )
        }
        is Dlg.Picker -> {
            val sf = selectedFolders()
            val sources = if (sf.isNotEmpty()) sf.map { File(it.path) } else selectedVideos().map { File(it.path) }
            FolderPicker(
                move = d.move, count = sources.size,
                onConfirm = { dest ->
                    dlg = Dlg.Busy
                    scope.launch {
                        val n = FileOps.transfer(ctx, sources, dest, d.move)
                        dlg = null
                        toast(
                            if (n > 0) "$n item ${if (d.move) "dipindahkan" else "disalin"}"
                            else "Tidak ada item yang diproses"
                        )
                        clearSel()
                        onRefresh()
                    }
                },
                onDismiss = { dlg = null },
            )
        }
        Dlg.NeedPerm -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text("Izin diperlukan", fontSize = 18.sp) },
            text = {
                Text("Untuk memindah, menyalin, mengganti nama, dan menghapus berkas, izinkan Nex Player mengakses semua file. Setelah mengizinkan, kembali ke aplikasi lalu ulangi aksinya.")
            },
            confirmButton = { TextButton(onClick = { dlg = null; openAllFilesSettings() }) { Text("BUKA PENGATURAN") } },
            dismissButton = { TextButton(onClick = { dlg = null }) { Text("BATAL") } },
        )
        Dlg.Busy -> BusyDialog()
        null -> {}
    }

    // izin "akses semua berkas": muncul saat aplikasi baru dipasang & dibuka, sampai diizinkan
    var allFilesLater by rememberSaveable { mutableStateOf(false) }
    val hasAllFiles = remember(tick) { FileOps.hasAllFiles() }
    if (!hasAllFiles && !allFilesLater) {
        AllFilesDialog(
            onOpenSettings = { openAllFilesSettings() },
            onLater = { allFilesLater = true },
        )
    }

    if (showAddSheet) {
        AddToPlaylistSheet(
            count = selected.size, playlists = playlists, byId = byId,
            onNew = { createMode = 1 },
            onPick = { addSelectedTo(it) },
            onDismiss = { showAddSheet = false },
        )
    }
    if (createMode != 0) {
        CreatePlaylistSheet(
            onCreate = { name ->
                val pl = Prefs.createPlaylist(name)
                playlists = Prefs.playlists()
                val mode = createMode
                createMode = 0
                if (mode == 1) addSelectedTo(pl)
                else { toast("Daftar putar baru berhasil dibuat."); tab = 1; openPl = pl.id }
            },
            onDismiss = { createMode = 0 },
        )
    }
    plMenu?.let { id ->
        val p = playlists.firstOrNull { it.id == id }
        if (p == null) { plMenu = null } else {
            PlaylistMenuSheet(
                p, p.ids.firstNotNullOfOrNull { byId[it] },
                onPlay = {
                    plMenu = null
                    val l = p.ids.mapNotNull { byId[it] }
                    if (l.isEmpty()) toast("Daftar putar masih kosong") else onPlay(l, 0, 0)
                },
                onRename = { plMenu = null; plRename = p.id },
                onDelete = { plMenu = null; plDelete = p.id },
                onDismiss = { plMenu = null },
            )
        }
    }
    plRename?.let { id ->
        val p = playlists.firstOrNull { it.id == id }
        if (p == null) { plRename = null } else {
            TextInputDialog(
                title = "Ganti nama menjadi", initial = p.name,
                onOk = { n ->
                    if (n.isNotBlank()) { Prefs.renamePlaylist(p.id, n); playlists = Prefs.playlists() }
                    plRename = null
                },
                onDismiss = { plRename = null },
            )
        }
    }
    plDelete?.let { id ->
        val p = playlists.firstOrNull { it.id == id }
        if (p == null) { plDelete = null } else {
            PlaylistDeleteDialog(
                p, p.ids.firstNotNullOfOrNull { byId[it] },
                onOk = {
                    Prefs.deletePlaylist(p.id)
                    playlists = Prefs.playlists()
                    if (openPl == p.id) openPl = null
                    plDelete = null
                    toast("Daftar putar dihapus.")
                },
                onDismiss = { plDelete = null },
            )
        }
    }
    propVideo?.let { v ->
        val info by produceState<InfoData?>(null, v.id) {
            value = withContext(Dispatchers.IO) { FileOps.buildInfo(emptyList(), listOf(v), false) }
        }
        info?.let { InfoDialog(it) { propVideo = null } }
    }

    if (showSettings) SettingsDialog { showSettings = false }
}

@Composable
private fun BarIcon(icon: ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, desc) }
}

@Composable
private fun CenterMessage(modifier: Modifier, text: String, button: String?, onClick: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.VideoLibrary, null, Modifier.size(64.dp), tint = NexColors.Folder)
        Spacer(Modifier.height(16.dp))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (button != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onClick) { Text(button) }
        }
    }
}

@Composable
private fun MenuText(t: String) = Text(t, fontSize = 16.sp, color = NexColors.Ink)

@Composable
private fun ChipsRow(tab: Int, onClick: (Int) -> Unit) {
    val chips = listOf(
        Triple(2, "Semua Video", Icons.Filled.VideoLibrary),
        Triple(1, "Video Playlist", Icons.AutoMirrored.Filled.PlaylistAdd),
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { (idx, label, icon) ->
            val on = tab == idx
            Row(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (on) NexColors.ChipSel else NexColors.Chip)
                    .clickable { onClick(idx) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, Modifier.size(18.dp), tint = if (on) NexColors.Link else NexColors.Ink)
                Spacer(Modifier.width(7.dp))
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) NexColors.Link else NexColors.Ink)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    f: FolderItem, newCount: Int, isLast: Boolean, hidden: Boolean, selected: Boolean,
    onClick: () -> Unit, onLong: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) NexColors.RowSel else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 16.dp, vertical = 7.dp)
            .alpha(if (hidden) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(68.dp).height(56.dp)) {
            FolderGlyph(
                if (selected) NexColors.FolderSel else NexColors.Folder,
                Modifier.align(Alignment.BottomStart).size(68.dp, 50.dp),
            )
            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle, null, Modifier.align(Alignment.Center).offset(y = 3.dp).size(26.dp),
                    tint = Color.White,
                )
            }
            if (newCount > 0) {
                val label = if (newCount > 99) "99+" else "$newCount"
                // lencana membesar menjadi kapsul untuk "99+" agar angkanya tetap pas di dalam lingkaran merah
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = 2.dp)
                        .defaultMinSize(minWidth = 21.dp, minHeight = 21.dp)
                        .background(NexColors.Badge, RoundedCornerShape(11.dp))
                        .padding(horizontal = if (label.length > 2) 5.dp else 0.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        lineHeight = 12.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                    )
                }
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                f.name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (isLast) NexColors.Link else NexColors.Ink,
            )
            Text("${f.count} video", fontSize = 12.sp, color = NexColors.Muted)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoRow(
    v: Video, tick: Int, isLast: Boolean, hidden: Boolean, selected: Boolean,
    onMore: () -> Unit, onClick: () -> Unit, onLong: () -> Unit,
) {
    val resume = remember(tick, v.key) { Prefs.getResume(v.key) }
    val played = remember(tick, v.key) { Prefs.isPlayed(v.key) }
    val bmp = rememberThumb(v)
    // tahun ini: "7 Jan"; tahun lain: "22/12/2025" (seperti MX)
    val date = remember(v.added) {
        val d = Date(v.added * 1000)
        val sameYear = SimpleDateFormat("yyyy", Locale.US).format(d) == SimpleDateFormat("yyyy", Locale.US).format(Date())
        if (sameYear) SimpleDateFormat("d MMM", Locale("id", "ID")).format(d)
        else SimpleDateFormat("dd/MM/yyyy", Locale.US).format(d)
    }
    val titleColor = when {
        isLast -> NexColors.Link
        played -> NexColors.Muted
        else -> NexColors.Ink
    }
    Row(
        Modifier.fillMaxWidth().height(82.dp)
            .background(if (selected) NexColors.RowSel else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(start = 16.dp, end = 4.dp)
            .alpha(if (hidden) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(104.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(3.dp)).background(Color(0xFF1B1F2E)),
        ) {
            bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
            if (selected) {
                Box(Modifier.fillMaxSize().background(Color(0x993D6FC4)))
                Icon(
                    Icons.Filled.CheckCircle, null,
                    Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp), tint = Color.White,
                )
            }
            Text(
                fmtTime(v.durationMs).let { if (it.count { c -> c == ':' } == 1) it.padStart(5, '0') else it },
                color = Color.White, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
            if (resume > 0 && v.durationMs > 0) {
                LinearProgressIndicator(
                    progress = { (resume.toFloat() / v.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp),
                    color = NexColors.Accent,
                    trackColor = Color(0x66000000),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                v.title, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis, color = titleColor,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (v.subs.isNotEmpty()) SubBadge(subBadge(v))
                if (v.width > 0) SmallChip("${v.height}p")
                SmallChip(date)
            }
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Filled.MoreVert, "Menu", Modifier.size(20.dp), tint = NexColors.Muted)
        }
    }
}

@Composable
private fun SubBadge(t: String) {
    Text(
        t, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
        modifier = Modifier.background(NexColors.Accent, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun SmallChip(t: String) {
    Text(
        t, fontSize = 10.sp, color = Color(0xFF8E94AB),
        modifier = Modifier.background(NexColors.SmallChip, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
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
                Text("Nex Player 1.2.0", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
