package com.nex.player

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon as AndroidIcon
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/** Pintasan layar depan ke satu daftar putar. */
fun pinPlaylistShortcut(ctx: Context, p: Playlist): Boolean = runCatching {
    val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return false
    if (!sm.isRequestPinShortcutSupported) return false
    val intent = Intent(ctx, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .putExtra("playlist", p.id)
    val info = ShortcutInfo.Builder(ctx, "pl_${p.id}")
        .setShortLabel(p.name)
        .setIcon(AndroidIcon.createWithResource(ctx, R.mipmap.ic_launcher))
        .setIntent(intent)
        .build()
    sm.requestPinShortcut(info, null)
}.getOrDefault(false)

private fun resChip(v: Video): String = if (v.width > 0) "${maxOf(v.width, v.height)}P" else ""

@Composable
private fun Thumb(v: Video?, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xFF1B1F2E))) {
        if (v != null) {
            val bmp = rememberThumb(v)
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
            Text(
                fmtTime(v.durationMs), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp)
                    .background(Color(0xB3000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
            )
        } else {
            Icon(
                Icons.AutoMirrored.Filled.PlaylistPlay, null, Modifier.align(Alignment.Center).size(28.dp),
                tint = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun Chip(text: String) {
    if (text.isEmpty()) return
    Text(
        text, fontSize = 10.sp, color = Color(0xFF8E94AB),
        modifier = Modifier.background(NexColors.SmallChip, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun SheetItem(icon: ImageVector, text: String, tint: Color = NexColors.IconDark, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = NexColors.IconDark)
        Spacer(Modifier.width(22.dp))
        Text(text, color = tint, fontSize = 16.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NexSheet(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = Color.White,
        dragHandle = null,
        content = content,
    )
}

// ============ Tab "Video Playlist" ============

@Composable
private fun CreateButton(onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, Color(0xFFD5D9E4)),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = NexColors.Link),
    ) {
        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text("Buat Daftar Putar Baru", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun PlaylistTab(
    modifier: Modifier,
    playlists: List<Playlist>,
    byId: Map<Long, Video>,
    onCreate: () -> Unit,
    onOpen: (Playlist) -> Unit,
    onMenu: (Playlist) -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        CreateButton(onCreate, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp))
        if (playlists.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Tidak ada Daftar Putar yang ditemukan.", textAlign = TextAlign.Center,
                    color = NexColors.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(32.dp),
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(playlists, key = { it.id }) { p ->
                    val vids = p.ids.mapNotNull { byId[it] }
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(p) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(vids.firstOrNull(), Modifier.width(88.dp).aspectRatio(16f / 9f))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${vids.size} video, ${durWords(vids.sumOf { it.durationMs })}",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onMenu(p) }) { Icon(Icons.Filled.MoreVert, "Menu") }
                    }
                }
            }
        }
    }
}

// ============ Sheet: buat / pilih daftar putar ============

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePlaylistSheet(onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    NexSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Buat Daftar Putar Baru", fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    placeholder = { Text("Isikan Nama Daftar Putar") },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier.weight(1f).border(1.dp, Color(0xFFD5D9E4), RoundedCornerShape(3.dp)).focusRequester(focus),
                )
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = { onCreate(name) }, enabled = name.isNotBlank(), shape = RoundedCornerShape(3.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = NexColors.Accent, contentColor = Color.White,
                        disabledContainerColor = NexColors.Chip, disabledContentColor = NexColors.Muted,
                    ),
                    modifier = Modifier.height(56.dp),
                ) { Text("Create", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    count: Int,
    playlists: List<Playlist>,
    byId: Map<Long, Video>,
    onNew: () -> Unit,
    onPick: (Playlist) -> Unit,
    onDismiss: () -> Unit,
) {
    NexSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).navigationBarsPadding()) {
            Text("Tambahkan $count Video Ke Daftar Putar", fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp))
            CreateButton(onNew, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))
            if (playlists.isEmpty()) {
                Text(
                    "Tidak ada Daftar Putar yang ditemukan.", textAlign = TextAlign.Center,
                    color = NexColors.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                )
            } else {
                playlists.forEach { p ->
                    val vids = p.ids.mapNotNull { byId[it] }
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(p) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(vids.firstOrNull(), Modifier.width(80.dp).aspectRatio(16f / 9f))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${vids.size} video", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistMenuSheet(
    p: Playlist,
    first: Video?,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    NexSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(first, Modifier.width(72.dp).aspectRatio(16f / 9f))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(p.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.ids.size} video", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(6.dp))
            SheetItem(Icons.Filled.PlayCircleOutline, "Mainkan", onClick = onPlay)
            SheetItem(Icons.Outlined.Edit, "Ganti nama", onClick = onRename)
            SheetItem(Icons.Outlined.Delete, "Hapus", onClick = onDelete)
        }
    }
}

@Composable
fun PlaylistDeleteDialog(p: Playlist, first: Video?, onOk: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus Daftar Putar berikut ini", fontSize = 18.sp) },
        text = {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(first, Modifier.width(56.dp).aspectRatio(16f / 9f))
                Spacer(Modifier.width(10.dp))
                Text(p.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        confirmButton = { TextButton(onClick = onOk) { Text("Hapus", color = Color(0xFFE53950), fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = NexColors.Muted) } },
    )
}

// ============ Detail daftar putar ============

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    name: String,
    videos: List<Video>,
    onBack: () -> Unit,
    onPlay: (List<Video>, Int) -> Unit,
    onAddVideos: () -> Unit,
    onRemove: (Video) -> Unit,
    onClear: () -> Unit,
    onPlayNext: (Video) -> Unit,
    onProperties: (Video) -> Unit,
    onPin: () -> Unit,
) {
    BackHandler { onBack() }
    var sort by remember { mutableIntStateOf(0) }
    var showSort by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var itemSheet by remember { mutableStateOf<Video?>(null) }
    var repeat by remember { mutableStateOf(false) }
    var shuffle by remember { mutableStateOf(false) }

    val list = remember(videos, sort) {
        when (sort) {
            1 -> videos.sortedBy { it.title.lowercase() }
            2 -> videos.sortedByDescending { it.durationMs }
            3 -> videos.sortedByDescending { it.size }
            else -> videos
        }
    }
    fun play(from: Int) {
        if (list.isEmpty()) return
        if (repeat) Prefs.loop = 2
        if (shuffle && from == 0) onPlay(list.shuffled(), 0) else onPlay(list, from)
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF16318F))) {
        // header
        Box(Modifier.fillMaxWidth().height(230.dp)) {
            list.firstOrNull()?.let {
                val bmp = rememberThumb(it)
                if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Box(Modifier.fillMaxSize().background(Color(0x990A0F1F)))
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick = { showSort = true }) { Icon(Icons.Filled.SwapVert, "Urutkan", tint = Color.White) }
                    androidx.compose.material3.DropdownMenu(
                        expanded = showSort, onDismissRequest = { showSort = false }, containerColor = Color.White,
                    ) {
                        listOf("Urutan ditambahkan", "Nama", "Durasi", "Ukuran").forEachIndexed { i, t ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(t, fontSize = 16.sp, color = NexColors.Ink) },
                                trailingIcon = { if (i == sort) Icon(Icons.Filled.Check, null, tint = NexColors.Link) },
                                onClick = { sort = i; showSort = false },
                            )
                        }
                    }
                }
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, "Menu", tint = Color.White) }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 52.dp)) {
                Text(name, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Text(
                    "${list.size} video, ${durWords(list.sumOf { it.durationMs })}",
                    color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                )
            }
        }
        // kartu putih berujung bulat
        Surface(
            modifier = Modifier.fillMaxSize().padding(top = 188.dp),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = Color.White,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToggleCircle(Icons.Filled.Repeat, "Ulangi", repeat) { repeat = !repeat }
                    Spacer(Modifier.width(10.dp))
                    ToggleCircle(Icons.Filled.Shuffle, "Acak", shuffle) { shuffle = !shuffle }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { play(0) }, enabled = list.isNotEmpty(),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.height(40.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = NexColors.Primary, contentColor = Color.White,
                        ),
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play All", fontWeight = FontWeight.Medium, fontSize = 15.sp)
                    }
                }
                if (list.isEmpty()) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Tidak ada video di Daftar Putar ini.", color = NexColors.Muted, fontSize = 14.sp)
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = onAddVideos, shape = RoundedCornerShape(3.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = NexColors.Accent, contentColor = Color.White,
                            ),
                        ) { Text("TAMBAH VIDEO", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        Spacer(Modifier.height(120.dp))
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).navigationBarsPadding()) {
                        items(list, key = { it.id }) { v ->
                            Row(
                                Modifier.fillMaxWidth().clickable { play(list.indexOf(v)) }
                                    .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Thumb(v, Modifier.width(104.dp).aspectRatio(16f / 9f))
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(v.title, fontSize = 15.sp, color = NexColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(4.dp))
                                    Chip(resChip(v))
                                }
                                IconButton(onClick = { itemSheet = v }) {
                                    Icon(Icons.Filled.MoreVert, "Menu", Modifier.size(20.dp), tint = NexColors.Muted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // menu atas
    if (showMenu) {
        NexSheet({ showMenu = false }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).navigationBarsPadding()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(list.firstOrNull(), Modifier.width(72.dp).aspectRatio(16f / 9f))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${list.size} video", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(6.dp))
                SheetItem(Icons.Filled.AddToHomeScreen, "Tambahkan ke Layar Depan") { showMenu = false; onPin() }
                SheetItem(Icons.Filled.Add, "TAMBAH VIDEO") { showMenu = false; onAddVideos() }
                SheetItem(Icons.Outlined.Delete, "Bersihkan Semua") { showMenu = false; onClear() }
            }
        }
    }

    // menu item
    itemSheet?.let { v ->
        NexSheet({ itemSheet = null }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).navigationBarsPadding()) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(v, Modifier.width(88.dp).aspectRatio(16f / 9f))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(v.title, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Chip(resChip(v))
                    }
                }
                Spacer(Modifier.height(6.dp))
                SheetItem(Icons.Filled.PlayCircleOutline, "Mainkan") { itemSheet = null; onPlay(list, list.indexOf(v)) }
                SheetItem(Icons.AutoMirrored.Filled.PlaylistPlay, "Mainkan Berikutnya") { itemSheet = null; onPlayNext(v) }
                SheetItem(Icons.Outlined.Delete, "Hapus") { itemSheet = null; onRemove(v) }
                SheetItem(Icons.Outlined.Info, "Properti") { itemSheet = null; onProperties(v) }
            }
        }
    }
}

@Composable
private fun ToggleCircle(icon: ImageVector, desc: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.width(60.dp).height(38.dp).clip(RoundedCornerShape(19.dp))
            .background(if (on) NexColors.ChipSel else NexColors.Chip)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, Modifier.size(20.dp), tint = if (on) NexColors.Link else NexColors.IconDark)
    }
}

// ============ Tambahkan video ke daftar putar ============

@Composable
fun AddVideosScreen(
    videos: List<Video>,
    alreadyIn: Set<Long>,
    onConfirm: (List<Long>) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }
    var checked by remember { mutableStateOf(setOf<Long>()) }
    var query by remember { mutableStateOf("") }
    val list = remember(videos, query) {
        if (query.isBlank()) videos else videos.filter { it.title.contains(query, ignoreCase = true) }
    }
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(enabled = false) {}) {
        Surface(
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = Color.White,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Tutup", tint = NexColors.Ink) }
                    Text(
                        "Tambahkan ke Daftar Putar (${checked.size} video)", color = NexColors.Ink, fontWeight = FontWeight.Medium,
                        fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    if (checked.isNotEmpty()) {
                        IconButton(onClick = { onConfirm(checked.toList()) }) { Icon(Icons.Filled.Check, "Tambahkan", tint = NexColors.Ink) }
                    }
                }
                TextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Cari video...", color = NexColors.Muted) },
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = NexColors.Muted) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = NexColors.Field, unfocusedContainerColor = NexColors.Field,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                LazyColumn(Modifier.weight(1f).navigationBarsPadding()) {
                    items(list, key = { it.id }) { v ->
                        val isIn = v.id in alreadyIn
                        val on = v.id in checked
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = !isIn) { checked = if (on) checked - v.id else checked + v.id }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = on || isIn, enabled = !isIn,
                                onCheckedChange = { checked = if (on) checked - v.id else checked + v.id },
                                colors = androidx.compose.material3.CheckboxDefaults.colors(
                                    checkedColor = NexColors.Accent, uncheckedColor = NexColors.Muted,
                                ),
                            )
                            Thumb(v, Modifier.width(112.dp).aspectRatio(16f / 9f))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(v.title, fontSize = 15.sp, color = NexColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Chip(resChip(v))
                            }
                        }
                    }
                }
            }
        }
    }
}
