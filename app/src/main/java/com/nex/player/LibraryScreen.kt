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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

internal object Thumbs {
    private val cache = object : LruCache<Long, Bitmap>((Runtime.getRuntime().maxMemory() / 10).toInt()) {
        override fun sizeOf(key: Long, value: Bitmap) = value.byteCount
    }

    fun get(id: Long): Bitmap? = cache.get(id)

    suspend fun load(ctx: Context, v: Video): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { ctx.contentResolver.loadThumbnail(v.uri, Size(320, 180), null) }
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

    fun selectedFolders(): List<FolderItem> = if (showingFolders) folders.filter { it.id in selected } else emptyList()
    fun selectedVideos(): List<Video> =
        if (showingFolders) sortVideos(visible.filter { it.folderId in selected }, fileSort, sortRev)
        else shown.filter { it.id in selected }
    val allHidden = if (showingFolders) selected.isNotEmpty() && selected.all { it in hidF }
    else selected.isNotEmpty() && selected.all { it in hidV }

    BackHandler(enabled = selecting || folderId != null || searching) {
        when {
            selecting -> clearSel()
            searching -> { searching = false; query = "" }
            else -> folderId = null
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

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.background(barColor())) {
                val n = selected.size
                val total = if (showingFolders) folders.size else shown.size
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barColor(),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                    navigationIcon = {
                        when {
                            selecting -> IconButton(onClick = { clearSel() }) { Icon(Icons.Filled.Close, "Batal pilih") }
                            folderId != null || searching -> IconButton(onClick = {
                                if (searching) { searching = false; query = "" } else folderId = null
                            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                            else -> {}
                        }
                    },
                    title = {
                        when {
                            selecting -> Text("$n / $total Dipilih", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            searching -> TextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text("Cari video", color = Color.White.copy(alpha = 0.7f)) },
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
                            else -> Text(
                                if (folderId != null) folderName else "Nex Player",
                                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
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
                                    DropdownMenu(expanded = showSelMenu, onDismissRequest = { showSelMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Mainkan pakai…") }, enabled = n > 0,
                                            onClick = { showSelMenu = false; dlg = Dlg.Decoder },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Bagikan") }, enabled = n > 0,
                                            onClick = { showSelMenu = false; share() },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (allHidden) "Tampilkan" else "Sembunyikan") }, enabled = n > 0,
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
                                        DropdownMenuItem(
                                            text = { Text("Tampilkan item tersembunyi") },
                                            trailingIcon = { if (showHidden) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) },
                                            onClick = { showMenu = false; showHidden = !showHidden; Prefs.showHidden = showHidden },
                                        )
                                        DropdownMenuItem(text = { Text("Pengaturan") }, onClick = { showMenu = false; showSettings = true })
                                    }
                                }
                            }
                        }
                    },
                )
                if (folderId == null && !searching && !selecting) {
                    Row(Modifier.fillMaxWidth()) {
                        listOf("Folder", "Video Playlist").forEachIndexed { i, t ->
                            Column(
                                Modifier.weight(1f).clickable { clearSel(); tab = i }.padding(top = 10.dp),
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
        bottomBar = {
            if (selecting) {
                val n = selected.size
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BarIcon(Icons.Filled.Check, "Pilih semua", true) { selectAll() }
                        BarIcon(Icons.Filled.OpenWith, "Pindah", n > 0) { if (!needAllFiles()) dlg = Dlg.Picker(true) }
                        BarIcon(Icons.Filled.ContentCopy, "Salin", n > 0) { if (!needAllFiles()) dlg = Dlg.Picker(false) }
                        BarIcon(Icons.AutoMirrored.Filled.PlaylistAdd, "Daftar putar", n > 0) { playlistAction() }
                        BarIcon(Icons.AutoMirrored.Filled.Label, "Tandai sebagai", n > 0) { dlg = Dlg.Mark }
                        BarIcon(Icons.Filled.Edit, "Ganti nama", n == 1) { if (!needAllFiles()) dlg = Dlg.Rename }
                        BarIcon(Icons.Filled.Delete, "Hapus", n > 0) { if (!needAllFiles()) dlg = Dlg.Delete }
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
            inPlaylistTab -> PlaylistTab(
                Modifier.padding(pad), playlists, byId,
                onCreate = { createMode = 2 },
                onOpen = { openPl = it.id },
                onMenu = { plMenu = it.id },
            )
            visible.isEmpty() -> CenterMessage(Modifier.padding(pad), "Belum ada video ditemukan.", "Muat ulang", onRefresh)
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                if (showingFolders) {
                    items(folders, key = { it.id }) { f ->
                        FolderRow(
                            f, hidden = f.id in hidF, selected = f.id in selected,
                            onClick = { if (selecting) toggle(f.id) else { clearSel(); folderId = f.id } },
                            onLong = { if (selecting) toggle(f.id) else startSel(f.id) },
                        )
                    }
                } else {
                    itemsIndexed(shown, key = { _, v -> v.id }) { i, v ->
                        VideoRow(
                            v, tick + markTick, hidden = v.id in hidV || v.folderId in hidF, selected = v.id in selected,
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
        Icon(Icons.Filled.VideoLibrary, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (button != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onClick) { Text(button) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(f: FolderItem, hidden: Boolean, selected: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .alpha(if (hidden) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                .background(if (selected) Color(0xFF8C9AC0) else MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(if (selected) Icons.Filled.Check else Icons.Filled.Folder, null, tint = Color.White) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                f.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text("${f.count} video", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoRow(
    v: Video, tick: Int, hidden: Boolean, selected: Boolean,
    onClick: () -> Unit, onLong: () -> Unit,
) {
    val ctx = LocalContext.current
    val resume = remember(tick, v.key) { Prefs.getResume(v.key) }
    val isNew = remember(tick, v.key) { !Prefs.isPlayed(v.key) }
    val isDone = remember(tick, v.key) { Prefs.isDone(v.key) }
    val bmp by produceState<ImageBitmap?>(Thumbs.get(v.id)?.asImageBitmap(), v.id) {
        if (value == null) value = Thumbs.load(ctx, v)?.asImageBitmap()
    }
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .alpha(if (hidden) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0B1020)),
        ) {
            bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            if (selected) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)))
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(RoundedCornerShape(11.dp))
                        .background(Color.White.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary) }
            }
            Text(
                fmtTime(v.durationMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
            )
            if (isNew || isDone) {
                Text(
                    if (isDone) "SELESAI" else "BARU", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                        .background(
                            if (isDone) Color(0xFF475069) else MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(4.dp)
                        )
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
            Text(
                v.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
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
                Text("Nex Player 1.1.0", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}
