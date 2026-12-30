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
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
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

private val Orange = Color(0xFFF5A623)
private val Blue = Color(0xFF4DA3F7)
private val FONTS = listOf("Standar", "Sans Serif", "Serif", "Monospace")
private val COLORS = listOf(Color.White, Color.Yellow, Color.Cyan, Color.Green, Color.Black)

fun alignCues(c: Context, cues: List<androidx.media3.common.text.Cue>): List<androidx.media3.common.text.Cue> {
    val a = c.getSharedPreferences("nex_sub", 0).getInt("align", 1)
    if (a == 1) return cues
    return cues.map {
        if (it.bitmap != null) it else it.buildUpon()
            .setTextAlignment(if (a == 0) android.text.Layout.Alignment.ALIGN_NORMAL else android.text.Layout.Alignment.ALIGN_OPPOSITE)
            .setPosition(if (a == 0) 0.02f else 0.98f)
            .setPositionAnchor(if (a == 0) 0 else 2).build()
    }
}

/** Geser dan ubah kecepatan waktu file SRT/VTT luar. */
private fun retime(act: PlayerActivity, exo: ExoPlayer) {
    val src = act.subSource ?: return
    runCatching {
        val text = act.contentResolver.openInputStream(src)!!.bufferedReader().use { it.readText() }
        val vtt = text.startsWith("WEBVTT")
        val out = Regex("(\\d{2}):(\\d{2}):(\\d{2})([,.])(\\d{3})").replace(text) { r ->
            val (h, min, s, sep, ms) = r.destructured
            val t = (((h.toLong() * 3600 + min.toLong() * 60 + s.toLong()) * 1000 + ms.toLong()) * 100 / act.subSpeed + act.subDelay).coerceAtLeast(0)
            "%02d:%02d:%02d%s%03d".format(t / 3600000, t / 60000 % 60, t / 1000 % 60, sep, t % 1000)
        }
        val f = File(act.cacheDir, "sinkron_${act.subDelay}_${act.subSpeed}.${if (vtt) "vtt" else "srt"}")
        f.writeText(out)
        addSubtitle(act, exo, Uri.fromFile(f))
    }.onFailure { Toast.makeText(act, "Hanya untuk file SRT/VTT", Toast.LENGTH_SHORT).show() }
}

@Composable private fun Stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(110.dp)) { Txt(label) }
        TextButton(minus) { Text("−", fontSize = 22.sp) }
        Txt(value)
        TextButton(plus) { Text("+", fontSize = 22.sp) }
    }

fun applySubStyle(c: Context, v: SubtitleView, scale: Int) {
    val p = c.getSharedPreferences("nex_sub", 0)
    v.setApplyEmbeddedStyles(false)
    v.setStyle(CaptionStyleCompat(
        COLORS[p.getInt("color", 0)].toArgb(),
        if (p.getBoolean("bg", false)) android.graphics.Color.BLACK else 0,
        if (p.getBoolean("window", false)) 0x99000000.toInt() else 0,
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
    var fx by remember { mutableIntStateOf(0) }
    val audioPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            val i = exo.currentMediaItemIndex
            val pos = exo.currentPosition
            val list = (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it) }.toMutableList()
            list[i] = list[i].buildUpon().setTag(u).build()
            exo.setMediaItems(list, i, pos)
            exo.prepare()
        }
    }
    val back = { if (page == 0) onClose() else page = if (page == 3 || page == 9) 2 else 0 }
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
                "Sedang Diputar (${exo.mediaItemCount})", "Streaming Jaringan", "Informasi", "", "Panel")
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
                    if (page == 1) {
                        Check("Gunakan dekoder audio SW", act.swAudio) { act.useSwAudio(it) }
                        HorizontalDivider()
                        Item("Buka") { audioPicker.launch(arrayOf("audio/*")) }
                        key(fx) {
                            val modes = listOf("Stereo", "Stereo terbalik", "Saluran kiri", "Saluran kanan", "Mono")
                            Item("Mode stereo: ${modes[AudioFx.mode]}") { AudioFx.mode = (AudioFx.mode + 1) % modes.size; fx++; if (!act.fxInstalled) act.useSwAudio(act.swAudio) }
                            Stepper("Sinkronisasi", "${AudioFx.delayMs} ms",
                                { AudioFx.delayMs -= 100; fx++; if (!act.fxInstalled) act.useSwAudio(act.swAudio) },
                                { AudioFx.delayMs += 100; fx++; if (!act.fxInstalled) act.useSwAudio(act.swAudio) })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Text("Sinkron AV", color = Color.Gray) }
                            Checkbox(true, null, enabled = false)
                        }
                    } else {
                        Item("Buka") { onOpenSub() }
                        Item("Subtitel online") {
                            val q = Uri.encode(exo.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty())
                            runCatching { act.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://www.opensubtitles.org/id/search2?MovieName=$q"))) }
                        }
                        key(fx) {
                            if (act.subSource != null) {
                                Stepper("Sinkronisasi", "${act.subDelay} ms",
                                    { act.subDelay -= 500; retime(act, exo); fx++ }, { act.subDelay += 500; retime(act, exo); fx++ })
                                Stepper("Kecepatan", "${act.subSpeed}%",
                                    { act.subSpeed -= 1; retime(act, exo); fx++ }, { act.subSpeed += 1; retime(act, exo); fx++ })
                            } else {
                                Text("Sinkronisasi", Modifier.padding(vertical = 12.dp), color = Color.Gray)
                                Text("Kecepatan", Modifier.padding(vertical = 12.dp), color = Color.Gray)
                            }
                        }
                        Item("Panel") { page = 9 }
                        Item("Sesuaikan") { page = 3 }
                    }
                }
                3 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    val p = act.getSharedPreferences("nex_sub", 0)
                    var tick by remember { mutableIntStateOf(0) }
                    fun put(f: SharedPreferences.Editor.() -> Unit) { p.edit().apply(f).apply(); tick++; onStyle() }
                    key(tick) {
                        Txt("Tata Letak", 15)
                        val al = listOf("Kiri", "Tengah", "Kanan")
                        Item("Penyelarasan: ${al[p.getInt("align", 1)]}") { put { putInt("align", (p.getInt("align", 1) + 1) % 3) } }
                        Check("Latar Belakang", p.getBoolean("window", false)) { put { putBoolean("window", it) } }
                        Txt("Batas Bawah: ${p.getInt("bottom", 8)}")
                        Slider(p.getInt("bottom", 8).toFloat(), { put { putInt("bottom", it.toInt()) } }, valueRange = 0f..50f)
                        Txt("Teks", 15)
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
                9 -> {
                    var tick by remember { mutableIntStateOf(0) }
                    val p = act.getSharedPreferences("nex_sub", 0)
                    fun move(d: Int) { p.edit().putInt("bottom", (p.getInt("bottom", 8) + d).coerceIn(0, 50)).apply(); tick++; onStyle() }
                    key(tick) { Stepper("Posisi", "${p.getInt("bottom", 8)}", { move(-2) }, { move(2) }) }
                    Stepper("Ukuran", "$scale%", { onScale((scale - 10).coerceAtLeast(50)) }, { onScale((scale + 10).coerceAtMost(250)) })
                }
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

private fun codecName(mime: String) = when (mime.substringAfter('/')) {
    "hevc" -> "HEVC (High Efficiency Video Coding)"
    "avc" -> "H.264 (Advanced Video Coding)"
    "mp4a-latm" -> "AAC (Advanced Audio Coding)"
    "x-vnd.on2.vp9" -> "VP9"
    "av01" -> "AV1"
    "mpeg" -> "MP3"
    else -> mime.substringAfter('/').uppercase()
}

private fun profileName(mime: String, p: Int) = when {
    mime.endsWith("hevc") -> mapOf(1 to "Main", 2 to "Main 10")[p]
    mime.endsWith("avc") -> mapOf(1 to "Baseline", 2 to "Main", 8 to "High")[p]
    mime.endsWith("latm") -> mapOf(2 to "LC", 5 to "HE", 29 to "HE v2")[p]
    else -> null
} ?: "$p"

private fun readInfo(c: Context, uri: Uri): List<Pair<String, String>> {
    val out = mutableListOf("Berkas" to "")
    runCatching {
        if (uri.scheme == "content") c.contentResolver.query(uri, arrayOf("_display_name", "_data", "_size", "date_modified"), null, null, null)?.use {
            if (it.moveToFirst()) {
                out += "Berkas" to it.getString(0).orEmpty()
                out += "Lokasi" to it.getString(1).orEmpty().substringBeforeLast('/')
                out += "Ukuran" to "${Formatter.formatFileSize(c, it.getLong(2))} (${"%,d".format(it.getLong(2))} bita)"
                out += "Tanggal" to java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.LONG, java.text.DateFormat.SHORT).format(Date(it.getLong(3) * 1000))
            }
        } else out += "Lokasi" to uri.toString()
    }
    runCatching {
        val r = MediaMetadataRetriever()
        r.setDataSource(c, uri)
        fun meta(k: Int) = r.extractMetadata(k).orEmpty()
        out += "Media" to ""
        out += "Format" to meta(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).let { if (it == "video/mp4") "MPEG-4" else it }
        out += "Resolusi" to "${meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)} x ${meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)}"
        out += "Durasi" to fmtTime(meta(MediaMetadataRetriever.METADATA_KEY_DURATION).toLong())
        r.release()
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
                out += "Tipe" to if (mime.startsWith("video")) "Video" else if (mime.startsWith("audio")) "Audio" else "Teks"
                out += "Codec" to codecName(mime)
                num(MediaFormat.KEY_PROFILE)?.let { out += "Profil" to profileName(mime, it) }
                num(MediaFormat.KEY_WIDTH)?.let { out += "Resolusi" to "$it x ${num(MediaFormat.KEY_HEIGHT)}" }
                num(MediaFormat.KEY_FRAME_RATE)?.let { out += "Laju frame" to "$it" }
                num(MediaFormat.KEY_BIT_RATE)?.let { out += "Laju bit" to if (it >= 1_000_000) "%.1f Mbits/sec".format(it / 1e6) else "${it / 1000} kbits/sec" }
                num(MediaFormat.KEY_SAMPLE_RATE)?.let { out += "Laju Sampel" to "$it Hz" }
                num(MediaFormat.KEY_CHANNEL_COUNT)?.let { out += "Saluran" to when (it) { 1 -> "Mono"; 2 -> "Stereo"; else -> "$it" } }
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
    val win = minOf(dur, 600_000L).toFloat() // jendela maksimal 10 menit
    var range by remember { mutableStateOf(0f..win) }
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Transformer?>(null) }
    val preview = remember { ExoPlayer.Builder(c).build().apply { setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC); setMediaItem(MediaItem.fromUri(uri)); prepare() } }
    var cover by remember { mutableStateOf(false) }
    var coverMs by remember { mutableFloatStateOf(-1f) }
    var at by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            at = preview.currentPosition
            if (preview.isPlaying && at >= range.endInclusive) preview.pause()
            kotlinx.coroutines.delay(100)
        }
    }
    fun close() { if (range != 0f..win || coverMs >= 0) ask = true else onClose() }
    BackHandler { close() }
    DisposableEffect(Unit) { exo.pause(); onDispose { job?.cancel(); preview.release() } }
    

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
                if (ok && coverMs >= 0) runCatching {
                    val r = MediaMetadataRetriever()
                    r.setDataSource(c, uri)
                    val bmp = r.getFrameAtTime(coverMs.toLong() * 1000, MediaMetadataRetriever.OPTION_CLOSEST)!!
                    r.release()
                    val v = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, tmp.nameWithoutExtension + ".jpg")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NexPlayer")
                    }
                    val dst = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
                    c.contentResolver.openOutputStream(dst)!!.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                }
                done(if (ok) "Tersimpan di Movies/NexPlayer" else "Gagal menyimpan")
                if (ok) onClose()
            }
            override fun onError(composition: Composition, result: ExportResult, e: ExportException) = done("Gagal memotong (${e.errorCodeName})")
        }).build().also { it.start(clip, tmp.absolutePath) }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).clickable(null, null) {}.systemBarsPadding().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton({ close() }) { Icon(Icons.Filled.Close, "Tutup", tint = Color.White) }
            TextButton({ info = !info }) { Text("Export Settings ▾", color = Color.White) }
            TextButton({ export() }, enabled = !busy) { Text("Done", color = Blue) }
        }
        if (info) {
            val f = preview.videoFormat
            val secs = (range.endInclusive - range.start) / 1000f
            val size = runCatching { c.contentResolver.openAssetFileDescriptor(uri, "r")!!.use { it.length } }.getOrDefault(0L)
            val est = (size * (secs * 1000f / dur)).toLong()
            listOf("Resolusi" to "${f?.width}×${f?.height}",
                "Frame Rate" to (f?.frameRate?.takeIf { it > 0 }?.let { "${it.toInt()}FPS" } ?: "-"),
                "Bit Rate" to "%.2f Mbps".format(est * 8 / 1e6 / secs),
                "Format" to "MP4", "Estimate Size" to Formatter.formatFileSize(c, est),
            ).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceBetween) { Text(k, color = Color.Gray); Txt(v) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { androidx.media3.ui.PlayerView(it).apply { useController = false; player = preview } },
                modifier = Modifier.fillMaxSize())
            if (busy) CircularProgressIndicator(color = Orange)
        }
        TextButton({
            if (preview.isPlaying) preview.pause() else {
                if (at < range.start || at >= range.endInclusive - 200) preview.seekTo(range.start.toLong())
                preview.play()
            }
        }, Modifier.align(Alignment.CenterHorizontally)) { val len = (range.endInclusive - range.start).toLong()
            Txt("▶ ${fmtTime((at - range.start.toLong()).coerceIn(0L, len))}/${fmtTime(len)}") }
        if (!cover) Text("Edit up to 10:00", Modifier.align(Alignment.End), color = Color.Gray, fontSize = 11.sp)
        Timeline(uri, dur, win, range, if (cover) coverMs.coerceAtLeast(range.start) else null, !busy,
            onRange = { r, seek -> range = r; preview.pause(); preview.seekTo(seek.toLong()) },
            onCover = { coverMs = it; preview.pause(); preview.seekTo(it.toLong()) })
        if (cover) Text("Swipe to select the cover.", Modifier.align(Alignment.CenterHorizontally), color = Color.Gray, fontSize = 12.sp)
        else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Txt(fmtTime(range.start.toLong())); Txt(fmtTime(range.endInclusive.toLong()))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            listOf("Cover" to true, "Trim" to false).forEach { (t, v) ->
                TextButton({ cover = v }) { Text(t, color = if (cover == v) Orange else Color.White) }
            }
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        containerColor = Color.White,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(2.dp),
        title = { Text("Buang perubahan?", color = Color(0xFF2B2F42), fontSize = 18.sp) },
        text = { Text("Apakah anda yakin ingin membuang semua perubahan?", color = Color(0xFF2B2F42)) },
        dismissButton = { TextButton({ ask = false }) { Text("Batal", color = Color(0xFF9096AD)) } },
        confirmButton = { TextButton({ ask = false; onClose() }) { Text("Membuang", color = Color(0xFFE8385A)) } },
    )
}

/** Trim: geser strip untuk memindah jendela, geser pegangan untuk memendekkan.
 *  Cover (cover != null): strip bergeser di bawah garis tengah. */
@Composable
private fun Timeline(
    uri: Uri, dur: Long, win: Float, range: ClosedFloatingPointRange<Float>, cover: Float?, enabled: Boolean,
    onRange: (ClosedFloatingPointRange<Float>, Float) -> Unit, onCover: (Float) -> Unit,
) {
    val c = LocalContext.current
    var view by remember { mutableFloatStateOf(0f) } // waktu di tepi kiri bingkai
    var width by remember { mutableFloatStateOf(1f) }
    val step = win / 8
    val tiles = remember { mutableStateMapOf<Int, Bitmap>() }
    val latest by rememberUpdatedState(range)
    val latestCover by rememberUpdatedState(cover)
    val first = (((cover?.minus(win / 2)) ?: view) / step).toInt()
    val wanted by rememberUpdatedState(first)
    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(c, uri)
                snapshotFlow { wanted }.collectLatest { f ->
                    // yang terlihat dulu, lalu cadangan kiri dan kanan
                    for (i in (f..f + 8) + (f + 9..f + 20) + (f - 1 downTo f - 8)) {
                        if (i < 0 || i * step >= dur || tiles.containsKey(i)) continue
                        r.getScaledFrameAtTime((i * step * 1000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 360)
                            ?.let { tiles[i] = it }
                        yield()
                    }
                }
            } finally { r.release() }
        }
    }
    // gerakan bersama untuk geser jari dan luncuran
    var mode by remember { mutableIntStateOf(0) } // 0 strip, 1 pegangan kiri, 2 pegangan kanan
    var fling by remember { mutableStateOf<Job?>(null) }
    var touchX by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    fun move(dx: Float) {
        val d = dx / width * win
        val s = latest.start
        val e = latest.endInclusive
        val now = latestCover
        when {
            now != null -> onCover((now - d).coerceIn(s, e))
            mode == 1 -> { val n = (s + d).coerceIn(view, e - 1000f); onRange(n..e, n) }
            mode == 2 -> { val n = (e + d).coerceIn(s + 1000f, minOf(view + win, dur.toFloat())); onRange(s..n, n) }
            else -> {
                val moved = (view - d).coerceIn(0f, dur - win) - view
                view += moved
                onRange((s + moved)..(e + moved), s + moved)
            }
        }
    }
    val drag = rememberDraggableState { move(it) }
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(56.dp)
        .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
        .pointerInput(Unit) {
            awaitEachGesture { // sentuhan menghentikan luncuran dan mencatat posisinya
                val down = awaitFirstDown(requireUnconsumed = false)
                fling?.cancel()
                touchX = down.position.x
            }
        }
        .draggable(drag, Orientation.Horizontal, enabled = enabled,
            onDragStarted = {
                val grab = with(density) { 28.dp.toPx() }
                mode = when {
                    latestCover != null -> 0
                    kotlin.math.abs(touchX - (latest.start - view) / win * width) < grab -> 1
                    kotlin.math.abs(touchX - (latest.endInclusive - view) / win * width) < grab -> 2
                    else -> 0
                }
            },
            onDragStopped = { velocity ->
                if (mode == 0) fling = scope.launch {
                    var last = 0f
                    AnimationState(0f, velocity).animateDecay(exponentialDecay(frictionMultiplier = 0.6f)) {
                        move(value - last); last = value
                    }
                }
            })
    ) {
        val left = if (cover != null) cover - win / 2 else view
        val tw = size.width / 8
        clipRect {
            tiles.forEach { (i, bmp) ->
                val x = (i * step - left) / win * size.width
                if (x > -tw && x < size.width) {
                    val sw = minOf(bmp.width, (bmp.height * tw / size.height).toInt()).coerceAtLeast(1)
                    val sh = minOf(bmp.height, (sw * size.height / tw).toInt()).coerceAtLeast(1)
                    drawImage(bmp.asImageBitmap(),
                        srcOffset = androidx.compose.ui.unit.IntOffset((bmp.width - sw) / 2, (bmp.height - sh) / 2),
                        srcSize = androidx.compose.ui.unit.IntSize(sw, sh),
                        dstOffset = androidx.compose.ui.unit.IntOffset(x.toInt(), 0),
                        dstSize = androidx.compose.ui.unit.IntSize(tw.toInt() + 1, size.height.toInt()),
                        filterQuality = FilterQuality.High)
                }
            }
        }
        if (cover != null) drawLine(Orange, Offset(size.width / 2, -8f), Offset(size.width / 2, size.height + 8f), 3.dp.toPx())
        else {
            val l = (range.start - view) / win * size.width
            val r = (range.endInclusive - view) / win * size.width
            drawRect(Color.White, Offset(l, 0f), androidx.compose.ui.geometry.Size(r - l, size.height), style = Stroke(3.dp.toPx()))
            listOf(l, r).forEach { x ->
                drawRect(Color.White, Offset(x - 5.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(10.dp.toPx(), size.height))
            }
        }
    }
}
