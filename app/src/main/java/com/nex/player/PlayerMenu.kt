package com.nex.player

import android.content.*
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date

private val Blue = Color(0xFF4DA3F7)
private val FONTS = listOf("Standar", "Sans Serif", "Serif", "Monospace")
private val COLORS = listOf(Color.White, Color.Yellow, Color.Cyan, Color.Green, Color.Black)

fun applySubStyle(c: Context, v: SubtitleView, scale: Int) {
    val p = c.getSharedPreferences("nex_sub", 0)
    v.setApplyEmbeddedStyles(false)
    v.setStyle(CaptionStyleCompat(
        COLORS[p.getInt("color", 0)].toArgb(),
        if (p.getBoolean("bg", false)) android.graphics.Color.BLACK else 0, 0,
        if (p.getBoolean("edge", true)) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE,
        android.graphics.Color.BLACK,
        android.graphics.Typeface.create(
            listOf(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.SANS_SERIF,
                android.graphics.Typeface.SERIF, android.graphics.Typeface.MONOSPACE)[p.getInt("font", 0)],
            if (p.getBoolean("bold", true)) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)))
    v.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * scale / 100f * p.getInt("zoom", 100) / 100f)
    v.setBottomPaddingFraction(p.getInt("bottom", 8) / 100f)
}

/** page: 0 menu, 1 audio, 2 subtitel, 3 sesuaikan, 4 rasio, 5 daftar putar, 6 streaming, 7 informasi */
@Composable
fun PlayerMenu(
    act: PlayerActivity, exo: ExoPlayer, tracks: Tracks, start: Int,
    ratio: Int, applyAll: Boolean, onRatio: (Int, Boolean) -> Unit,
    scale: Int, onScale: (Int) -> Unit, onStyle: () -> Unit,
    onOpenSub: () -> Unit, onTrim: () -> Unit, onClose: () -> Unit,
) {
    var page by remember { mutableIntStateOf(start) }
    val back = { if (page == 0) onClose() else page = if (page == 3) 2 else 0 }
    BackHandler(onBack = back)
    Box(Modifier.fillMaxSize().clickable(null, null, onClick = onClose)) {
        val land = androidx.compose.ui.platform.LocalConfiguration.current.orientation == 2
        Column(
            Modifier.align(Alignment.BottomEnd)
                .then(if (land) Modifier.width(380.dp).fillMaxHeight() else Modifier.fillMaxWidth().fillMaxHeight(0.6f))
                .background(Brush.verticalGradient(listOf(Color(0x66000000), Color(0xF2000000))))
                .clickable(null, null) {}.navigationBarsPadding().padding(12.dp),
        ) {
            val titles = listOf("", "Trek Audio", "Subtitel", "Penyesuaian Sulih Teks", "Aspek Rasio",
                "Sedang Diputar (${exo.mediaItemCount})", "Streaming Jaringan", "Informasi")
            if (page > 0) Row(Modifier.clickable { back() }.padding(vertical = 8.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = Color.White)
                Spacer(Modifier.width(12.dp)); Txt(titles[page], 18)
            } else Spacer(Modifier.weight(1f))
            when (page) {
                0 -> listOf(
                    Triple("Trek Audio", Icons.Filled.MusicNote, 1), Triple("Subtitel", Icons.Filled.Subtitles, 2),
                    Triple("Aspek Rasio", Icons.Filled.AspectRatio, 4), Triple("Daftar Putar", Icons.Filled.PlaylistPlay, 5),
                    Triple("Streaming Jaringan", Icons.Filled.Language, 6), Triple("Informasi", Icons.Filled.List, 7),
                    Triple("Potong", Icons.Filled.ContentCut, 8),
                ).chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        row.forEach { (t, icon, to) ->
                            Column(Modifier.weight(1f).clickable { if (to == 8) onTrim() else page = to },
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(icon, t, Modifier.size(26.dp), tint = Color.White)
                                Text(t, color = Color.White, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                1, 2 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    val type = if (page == 1) C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_TEXT
                    val off = type in exo.trackSelectionParameters.disabledTrackTypes
                    var tick by remember { mutableIntStateOf(0) }
                    fun select(o: TrackSelectionOverride?) {
                        val b = exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, o == null)
                        if (o != null) b.setOverrideForType(o)
                        exo.trackSelectionParameters = b.build(); tick++
                    }
                    key(tick) {
                        var n = 0
                        tracks.groups.filter { it.type == type }.forEach { g ->
                            (0 until g.length).filter { g.isTrackSupported(it) }.forEach { i ->
                                val f = g.getTrackFormat(i)
                                Radio(f.label ?: f.language ?: "${titles[page]} #${++n}", !off && g.isTrackSelected(i)) {
                                    select(TrackSelectionOverride(g.mediaTrackGroup, i))
                                }
                            }
                        }
                        Radio("Nonaktifkan", off) { select(null) }
                    }
                    if (page == 1) Check("Gunakan dekoder audio SW", act.swAudio) { act.useSwAudio(it) }
                    else {
                        Item("Buka") { onOpenSub() }
                        Item("Subtitel online") {
                            val q = Uri.encode(exo.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty())
                            runCatching { act.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://www.opensubtitles.org/id/search2?MovieName=$q"))) }
                        }
                        Item("Sesuaikan") { page = 3 }
                    }
                }
                3 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    val p = act.getSharedPreferences("nex_sub", 0)
                    var tick by remember { mutableIntStateOf(0) }
                    fun put(f: SharedPreferences.Editor.() -> Unit) { p.edit().apply(f).apply(); tick++; onStyle() }
                    key(tick) {
                        Txt("Batas Bawah: ${p.getInt("bottom", 8)}")
                        Slider(p.getInt("bottom", 8).toFloat(), { put { putInt("bottom", it.toInt()) } }, valueRange = 0f..50f)
                        Item("Fon: ${FONTS[p.getInt("font", 0)]}") { put { putInt("font", (p.getInt("font", 0) + 1) % FONTS.size) } }
                        Txt("Ukuran: $scale%")
                        Slider(scale.toFloat(), { onScale(it.toInt()) }, valueRange = 50f..250f)
                        Txt("Skala: ${p.getInt("zoom", 100)}%")
                        Slider(p.getInt("zoom", 100).toFloat(), { put { putInt("zoom", it.toInt()) } }, valueRange = 50f..200f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt("Warna")
                            COLORS.forEachIndexed { i, col ->
                                Box(Modifier.padding(start = 12.dp).size(28.dp).background(col)
                                    .border(2.dp, if (p.getInt("color", 0) == i) Blue else Color.Gray)
                                    .clickable { put { putInt("color", i) } })
                            }
                        }
                        Check("Tebal", p.getBoolean("bold", true)) { put { putBoolean("bold", it) } }
                        Check("Warna latar belakang", p.getBoolean("bg", false)) { put { putBoolean("bg", it) } }
                        Check("Tepian", p.getBoolean("edge", true)) { put { putBoolean("edge", it) } }
                    }
                }
                4 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    var w by remember { mutableStateOf("16") }
                    var h by remember { mutableStateOf("9") }
                    var custom by remember { mutableStateOf(ratio < 0) }
                    listOf("Standar", "1:1", "3:4", "9:16").forEachIndexed { i, t ->
                        Radio(t, !custom && ratio == i) { custom = false; onRatio(i, applyAll) }
                    }
                    Radio("Kostum", custom) { custom = true }
                    if (custom) Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(w, { w = it.filter(Char::isDigit).take(3) }, Modifier.width(80.dp), singleLine = true)
                        Txt(" : ")
                        OutlinedTextField(h, { h = it.filter(Char::isDigit).take(3) }, Modifier.width(80.dp), singleLine = true)
                        TextButton({
                            val a = w.toIntOrNull() ?: 0; val b = h.toIntOrNull() ?: 0
                            // negatif = kostum, dikodekan lebar*1000+tinggi
                            if (a > 0 && b > 0) onRatio(-(a * 1000 + b), applyAll)
                        }) { Text("OKE") }
                    }
                    Check("Terapkan ke semua video", applyAll) { onRatio(ratio, it) }
                }
                5 -> Playlist(exo)
                6 -> {
                    var url by remember { mutableStateOf("") }
                    Txt("Mohon isikan alamat URL:")
                    Txt("Contoh: http://www.contoh.com/video.mkv", 12)
                    OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true)
                    Row(Modifier.align(Alignment.End)) {
                        TextButton({ page = 0 }) { Text("Cancel") }
                        TextButton({
                            val u = url.trim()
                            if (u.contains("://")) {
                                exo.setMediaItem(MediaItem.Builder().setUri(u).setMediaId(u).setMediaMetadata(
                                    MediaMetadata.Builder().setTitle(u.substringAfterLast('/')).build()).build())
                                exo.prepare(); exo.play(); onClose()
                            } else Toast.makeText(act, "Alamat URL tidak valid", Toast.LENGTH_SHORT).show()
                        }) { Text("OKE") }
                    }
                }
                7 -> Info(exo)
            }
        }
    }
}

@Composable private fun Txt(t: String, s: Int = 14) = Text(t, color = Color.White, fontSize = s.sp)
@Composable private fun Item(t: String, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp)) { Txt(t) }
@Composable private fun Radio(t: String, on: Boolean, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(on, onClick); Txt(t)
    }
@Composable private fun Check(t: String, on: Boolean, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { set(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, set); Txt(t)
    }

@Composable
private fun Playlist(exo: ExoPlayer) {
    var tick by remember { mutableIntStateOf(0) }
    val items = remember(tick) { (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it) } }
    LazyColumn {
        itemsIndexed(items, key = { i, m -> m.mediaId + "#" + items.take(i).count { it.mediaId == m.mediaId } }) { i, m ->
            val c = LocalContext.current
            val data by produceState<Pair<Bitmap?, String>>(null to "", m.mediaId) {
                value = withContext(Dispatchers.IO) {
                    val uri = m.localConfiguration?.uri
                    if (uri == null || uri.scheme?.startsWith("http") == true) return@withContext null to ""
                    val bmp = runCatching { c.contentResolver.loadThumbnail(uri, Size(240, 135), null) }.getOrNull()
                    val r = MediaMetadataRetriever()
                    val label = runCatching {
                        r.setDataSource(c, uri)
                        val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
                        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
                        "${fmtTime(d)}  ${minOf(w, h)}P"
                    }.getOrDefault("")
                    r.release()
                    bmp to label
                }
            }
            Row(Modifier.fillMaxWidth()
                .background(if (i == exo.currentMediaItemIndex) Color(0x664DA3F7) else Color.Transparent)
                .clickable { exo.seekTo(i, 0); exo.play(); tick++ }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DragHandle, "Geser", tint = Color.White,
                    modifier = Modifier.size(36.dp).padding(6.dp).pointerInput(m.mediaId) {
                        var sum = 0f
                        detectVerticalDragGestures(onDragStart = { sum = 0f }) { ch, dy ->
                            ch.consume(); sum += dy
                            if (kotlin.math.abs(sum) > 60.dp.toPx()) {
                                val from = (0 until exo.mediaItemCount).indexOfFirst { exo.getMediaItemAt(it).mediaId == m.mediaId }
                                val to = from + if (sum > 0) 1 else -1
                                if (from >= 0 && to in 0 until exo.mediaItemCount) { exo.moveMediaItem(from, to); tick++ }
                                sum = 0f
                            }
                        }
                    })
                Box(Modifier.size(80.dp, 48.dp).background(Color.DarkGray)) {
                    data.first?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Txt(m.mediaMetadata.title?.toString().orEmpty(), 13)
                    Txt(data.second, 10)
                }
                IconButton({ if (exo.mediaItemCount > 1) { exo.removeMediaItem(i); tick++ } }) {
                    Icon(Icons.Filled.Close, "Hapus", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun Info(exo: ExoPlayer) {
    val c = LocalContext.current
    val uri = exo.currentMediaItem?.localConfiguration?.uri ?: return
    val rows by produceState(emptyList<Pair<String, String>>(), uri) {
        value = withContext(Dispatchers.IO) { readInfo(c, uri) }
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        rows.forEach { (k, v) ->
            if (v.isEmpty()) Box(Modifier.padding(top = 10.dp)) { Txt(k, 15) }
            else Row(Modifier.padding(vertical = 3.dp)) {
                Text(k, Modifier.width(110.dp), color = Color.Gray, fontSize = 13.sp); Txt(v, 13)
            }
        }
    }
}

private fun readInfo(c: Context, uri: Uri): List<Pair<String, String>> {
    val out = mutableListOf("Berkas" to "")
    runCatching {
        if (uri.scheme == "content") c.contentResolver.query(uri, arrayOf("_display_name", "_data", "_size", "date_modified"), null, null, null)?.use {
            if (it.moveToFirst()) {
                out += "Berkas" to it.getString(0).orEmpty()
                out += "Lokasi" to it.getString(1).orEmpty().substringBeforeLast('/')
                out += "Ukuran" to Formatter.formatFileSize(c, it.getLong(2))
                out += "Tanggal" to java.text.DateFormat.getDateTimeInstance().format(Date(it.getLong(3) * 1000))
            }
        } else out += "Lokasi" to uri.toString()
    }
    runCatching {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(c, uri, null)
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                fun num(k: String) = runCatching { f.getInteger(k) }.getOrNull()
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                out += "Mengalirkan #${i + 1}" to ""
                out += "Tipe" to mime.substringBefore('/')
                out += "Codec" to mime.substringAfter('/').uppercase()
                num(MediaFormat.KEY_PROFILE)?.let { out += "Profil" to "$it" }
                num(MediaFormat.KEY_WIDTH)?.let { out += "Resolusi" to "$it x ${num(MediaFormat.KEY_HEIGHT)}" }
                num(MediaFormat.KEY_FRAME_RATE)?.let { out += "Laju frame" to "$it" }
                num(MediaFormat.KEY_BIT_RATE)?.let { out += "Laju bit" to "${it / 1000} kbps" }
                num(MediaFormat.KEY_SAMPLE_RATE)?.let { out += "Laju Sampel" to "$it Hz" }
                num(MediaFormat.KEY_CHANNEL_COUNT)?.let { out += "Saluran" to "$it" }
                runCatching { out += "Durasi" to fmtTime(f.getLong(MediaFormat.KEY_DURATION) / 1000) }
            }
        } finally { ex.release() }
    }
    return out
}

/** Potong: pilih awal dan akhir, lalu simpan ke Movies/NexPlayer. */
@Composable
fun TrimScreen(exo: ExoPlayer, onClose: () -> Unit) {
    val c = LocalContext.current
    val item = remember { exo.currentMediaItem } ?: return
    val uri = item.localConfiguration?.uri ?: return
    val dur = remember { exo.duration.coerceAtLeast(1L) }
    var range by remember { mutableStateOf(0f..dur.toFloat()) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Transformer?>(null) }
    val thumbs by produceState(emptyList<Bitmap>()) {
        value = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            val l = runCatching {
                r.setDataSource(c, uri)
                (0 until 8).mapNotNull { r.getScaledFrameAtTime(dur * 1000 * it / 8, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 120, 120) }
            }.getOrDefault(emptyList())
            r.release(); l
        }
    }
    DisposableEffect(Unit) { exo.pause(); onDispose { job?.cancel() } }
    BackHandler(onBack = onClose)

    fun export() {
        busy = true
        val tmp = File(c.cacheDir, "potong_${System.currentTimeMillis()}.mp4")
        fun done(msg: String) { busy = false; tmp.delete(); Toast.makeText(c, msg, Toast.LENGTH_LONG).show() }
        val clip = MediaItem.Builder().setUri(uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(range.start.toLong()).setEndPositionMs(range.endInclusive.toLong()).build()).build()
        job = Transformer.Builder(c).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, result: ExportResult) {
                val ok = runCatching {
                    val v = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, tmp.name)
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/NexPlayer")
                    }
                    val dst = c.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)!!
                    c.contentResolver.openOutputStream(dst)!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }
                }.isSuccess
                done(if (ok) "Tersimpan di Movies/NexPlayer" else "Gagal menyimpan")
                if (ok) onClose()
            }
            override fun onError(composition: Composition, result: ExportResult, e: ExportException) = done("Gagal memotong (${e.errorCodeName})")
        }).build().also { it.start(clip, tmp.absolutePath) }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).clickable(null, null) {}.systemBarsPadding().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Filled.Close, "Tutup", tint = Color.White) }
            TextButton({ info = !info }) { Text("Export Settings ▾", color = Color.White) }
            TextButton({ export() }, enabled = !busy) { Text("Done", color = Blue) }
        }
        if (info) {
            val f = exo.videoFormat
            Txt("Resolusi: ${f?.width}×${f?.height}\nFormat: MP4\nDurasi hasil: ${fmtTime((range.endInclusive - range.start).toLong())}")
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            if (busy) CircularProgressIndicator(color = Blue)
            else thumbs.firstOrNull()?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        }
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            thumbs.forEach { Image(it.asImageBitmap(), null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop) }
        }
        RangeSlider(range, { if (it.endInclusive - it.start >= 1000f) { range = it; exo.seekTo(it.start.toLong()) } },
            valueRange = 0f..dur.toFloat(), enabled = !busy)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Txt(fmtTime(range.start.toLong())); Txt(fmtTime(range.endInclusive.toLong()))
        }
    }
}
