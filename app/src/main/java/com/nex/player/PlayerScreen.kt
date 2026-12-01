package com.nex.player

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import android.media.audiofx.AudioEffect
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private class Osd(val text: String, val ms: Long = 900)

private val RESIZE_MODES = intArrayOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT,
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    AspectRatioFrameLayout.RESIZE_MODE_FILL,
)
private val RESIZE_NAMES = listOf("Pas layar", "Isi layar (crop)", "Regang")
private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(act: PlayerActivity, exo: ExoPlayer) {
    val ctx = LocalContext.current
    // sisi kiri/kanan: lubang kamera + bilah navigasi (saat landscape bilah navigasi ada di sisi kanan)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val startMargin = if (landscape) 76.dp else 0.dp
    val sideInsets = WindowInsets.displayCutout.union(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))

    var isPlaying by remember { mutableStateOf(exo.isPlaying) }
    var state by remember { mutableIntStateOf(exo.playbackState) }
    var pos by remember { mutableLongStateOf(exo.currentPosition) }
    var dur by remember { mutableLongStateOf(0L) }
    var title by remember { mutableStateOf(exo.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()) }
    var tracks by remember { mutableStateOf(exo.currentTracks) }
    var controls by remember { mutableStateOf(true) }
    var touch by remember { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var resize by remember { mutableIntStateOf(0) }
    var speed by remember { mutableFloatStateOf(1f) }
    var repeat by remember { mutableIntStateOf(exo.repeatMode) }
    var osd by remember { mutableStateOf(Osd("")) }
    var dialog by remember { mutableIntStateOf(0) } // 1 audio, 2 subtitle, 3 speed, 4 aspek
    var abA by remember { mutableLongStateOf(-1L) }
    var abB by remember { mutableLongStateOf(-1L) }
    var subScale by remember { mutableIntStateOf(Prefs.subScale) }
    var extra by remember { mutableStateOf(false) }
    var topMenu by remember { mutableStateOf(false) }
    var resumeToast by remember { mutableStateOf(act.resumedFrom > 0) }
    LaunchedEffect(controls, act.inPip) { if (!act.inPip) act.showSystemBars(controls) }
    LaunchedEffect(resumeToast) {
        if (resumeToast) { delay(6000); resumeToast = false }
    }

    DisposableEffect(exo) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying_: Boolean) { isPlaying = isPlaying_ }
            override fun onPlaybackStateChanged(playbackState: Int) { state = playbackState }
            override fun onTracksChanged(t: Tracks) { tracks = t }
            override fun onVideoSizeChanged(videoSize: VideoSize) { act.autoOrient(videoSize.width, videoSize.height) }
            override fun onPlayerError(error: PlaybackException) {
                osd = Osd("Gagal memutar (${error.errorCodeName})", 2500)
                controls = true
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                title = mediaItem?.mediaMetadata?.title?.toString().orEmpty()
                abA = -1L; abB = -1L
                if (mediaItem != null) {
                    Prefs.markPlayed(mediaItem.mediaId)
                    val byUser = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                    if (Prefs.autoResume && byUser) {
                        val r = Prefs.getResume(mediaItem.mediaId)
                        if (r > 0) exo.seekTo(r)
                    }
                }
            }
        }
        exo.addListener(l)
        onDispose { exo.removeListener(l) }
    }

    LaunchedEffect(exo) {
        var n = 0
        while (true) {
            if (!scrubbing) {
                pos = exo.currentPosition
                val d = exo.duration
                dur = if (d == C.TIME_UNSET) 0L else d
            }
            if (abA >= 0 && abB > abA && exo.currentPosition >= abB) exo.seekTo(abA)
            if (++n % 40 == 0 && exo.isPlaying) act.saveResume()
            delay(250)
        }
    }

    LaunchedEffect(controls, isPlaying, touch, dialog, scrubbing) {
        if (controls && isPlaying && dialog == 0 && !scrubbing) {
            delay(3500)
            controls = false
        }
    }
    LaunchedEffect(osd) {
        if (osd.text.isNotEmpty()) {
            delay(osd.ms)
            osd = Osd("")
        }
    }

    fun togglePlay() {
        if (exo.playbackState == Player.STATE_ENDED) {
            exo.seekTo(0); exo.play()
        } else if (exo.isPlaying) exo.pause() else exo.play()
    }
    fun seekBy(delta: Long) {
        val target = (exo.currentPosition + delta).coerceAtLeast(0L).let { if (dur > 0) it.coerceAtMost(dur) else it }
        exo.seekTo(target)
        pos = target
        osd = Osd(if (delta > 0) "+${delta / 1000}s" else "${delta / 1000}s")
    }

    val subPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            addSubtitle(ctx, exo, uri)
            osd = Osd("Subtitle dimuat")
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    player = exo
                }
            },
            update = {
                if (it.player !== exo) it.player = exo
                it.resizeMode = RESIZE_MODES[resize]
                it.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subScale / 100f)
            },
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars),
        )

        // ---- area gestur ----
        if (!act.inPip) {
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(locked) {
                        detectTapGestures(
                            onTap = { controls = !controls; touch++ },
                            onDoubleTap = { o ->
                                if (!locked) {
                                    val w = size.width
                                    when {
                                        o.x < w / 3f -> seekBy(-10_000)
                                        o.x > w * 2f / 3f -> seekBy(10_000)
                                        else -> togglePlay()
                                    }
                                }
                            },
                        )
                    }
                    .pointerInput(locked) {
                        if (locked) return@pointerInput
                        var mode = 0 // 1 kecerahan, 2 volume, 3 geser waktu
                        var acc = Offset.Zero
                        var startX = 0f
                        var startPos = 0L
                        var target = 0L
                        var level = 0f
                        detectDragGestures(
                            onDragStart = { o -> startX = o.x; mode = 0; acc = Offset.Zero },
                            onDragEnd = {
                                if (mode == 3) { exo.seekTo(target); scrubbing = false }
                                mode = 0
                            },
                            onDragCancel = {
                                if (mode == 3) scrubbing = false
                                mode = 0
                            },
                            onDrag = { change, d ->
                                change.consume()
                                acc += d
                                if (mode == 0) {
                                    if (max(abs(acc.x), abs(acc.y)) > 28f) {
                                        mode = if (abs(acc.x) > abs(acc.y)) 3
                                        else if (startX < size.width / 2f) 1 else 2
                                        when (mode) {
                                            1 -> level = act.brightness()
                                            2 -> level = act.volumeLevel()
                                            else -> { startPos = exo.currentPosition; target = startPos; scrubbing = true }
                                        }
                                        acc = Offset.Zero
                                    }
                                } else when (mode) {
                                    1 -> {
                                        level = (level - d.y / size.height * 1.3f).coerceIn(0.02f, 1f)
                                        act.setBrightness(level)
                                        osd = Osd("Kecerahan ${(level * 100).roundToInt()}%")
                                    }
                                    2 -> {
                                        level = (level - d.y / size.height * 1.3f).coerceIn(0f, 1f)
                                        act.setVolumeLevel(level)
                                        osd = Osd("Volume ${(level * 100).roundToInt()}%")
                                    }
                                    else -> {
                                        val maxT = max(dur, 0L)
                                        target = (startPos + acc.x / size.width * 120_000f).toLong().coerceIn(0L, maxT)
                                        pos = target
                                        val diff = (target - startPos) / 1000
                                        osd = Osd("${fmtTime(target)}  (${if (diff >= 0) "+" else ""}${diff}s)")
                                    }
                                }
                            },
                        )
                    }
            )
        }

        if (state == Player.STATE_BUFFERING && !act.inPip) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(44.dp), color = Color.White)
        }

        if (osd.text.isNotEmpty() && !act.inPip) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xE60B1020),
            ) {
                Text(
                    osd.text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        // ---- tombol buka kunci ----
        AnimatedVisibility(
            visible = locked && controls && !act.inPip,
            modifier = Modifier.align(Alignment.CenterStart).windowInsetsPadding(sideInsets),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            Box(
                Modifier.padding(16.dp).size(48.dp).clip(CircleShape).background(Color(0x99000000))
                    .clickable { locked = false; osd = Osd("Terbuka"); touch++ },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Lock, "Buka kunci", tint = Color.White) }
        }

        // ---- toast lanjutkan ----
        if (resumeToast && !act.inPip) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 116.dp)
                    .background(Color(0xF01C1C1E), RoundedCornerShape(28.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Close, "Tutup", tint = Color.White,
                    modifier = Modifier.size(22.dp).clickable { resumeToast = false },
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    "Lanjutkan dari tempat Anda berhenti.", color = Color.White, fontSize = 14.sp,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    "MULAI DARI ULANG", color = Color(0xFF6DB3F8), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.clickable { exo.seekTo(0); resumeToast = false },
                )
            }
        }

        // ---- kontrol ----
        AnimatedVisibility(
            visible = controls && !locked && !act.inPip,
            enter = fadeIn(), exit = fadeOut(),
        ) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(sideInsets)) {
                // atas: judul + ikon, lalu deretan tombol bulat (tanpa bilah hitam)
                Column(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent)))
                ) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(start = if (landscape) startMargin - 7.dp else 4.dp, end = if (landscape) 32.dp else 0.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CtlButton(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") { act.finish() }
                        Text(
                            title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(shadow = Shadow(Color(0x99000000), blurRadius = 6f)),
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        )
                        Text(
                            act.decoderLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { dialog = 5; touch++ }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                        Box {
                            CtlButton(Icons.Filled.MoreVert, "Menu") { topMenu = true }
                            DropdownMenu(expanded = topMenu, onDismissRequest = { topMenu = false }, containerColor = Color.White) {
                                listOf("Track audio" to 1, "Subtitel" to 2, "Kecepatan" to 3, "Rasio layar" to 4).forEach { (t, d) ->
                                    DropdownMenuItem(
                                        text = { Text(t, fontSize = 16.sp, color = Color(0xFF262B40)) },
                                        onClick = { topMenu = false; dialog = d },
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = startMargin + 2.dp, top = if (landscape) 5.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (landscape) 14.dp else 17.dp),
                    ) {
                        RoundBtn(onClick = { dialog = 3; touch++ }) {
                            Text(
                                "${if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()}X",
                                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                            )
                        }
                        RoundBtn(onClick = { dialog = 2; touch++ }) { Icon(Icons.Outlined.Edit, "Subtitel", tint = Color.White) }
                        RoundBtn(onClick = { dialog = 1; touch++ }) { Icon(Icons.Filled.Headphones, "Audio", tint = Color.White) }
                        RoundBtn(onClick = { act.toggleOrientation() }) { Icon(Icons.Filled.ScreenRotation, "Putar layar", tint = Color.White) }
                        RoundBtn(
                            active = repeat != Player.REPEAT_MODE_OFF,
                            onClick = {
                                repeat = (repeat + 1) % 3
                                exo.repeatMode = repeat
                                Prefs.loop = repeat
                                osd = Osd(listOf("Ulangi: mati", "Ulangi: satu video", "Ulangi: semua")[repeat])
                            },
                        ) {
                            Icon(
                                if (repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                "Ulangi", tint = Color.White,
                            )
                        }
                        if (extra) {
                            RoundBtn(active = abA >= 0, onClick = {
                                when {
                                    abA < 0 -> { abA = exo.currentPosition; osd = Osd("Titik A ${fmtTime(abA)}") }
                                    abB < 0 -> {
                                        if (exo.currentPosition > abA + 500) {
                                            abB = exo.currentPosition; osd = Osd("Ulang A–B aktif")
                                        } else osd = Osd("Titik B harus setelah A")
                                    }
                                    else -> { abA = -1; abB = -1; osd = Osd("A–B dimatikan") }
                                }
                                touch++
                            }) { Text("A-B", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        }
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(Color(0x73000000))
                                .clickable { extra = !extra; touch++ },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.ChevronRight, "Lainnya", Modifier.size(22.dp), tint = Color.White) }
                        Spacer(Modifier.width(10.dp))
                    }
                }

                // bawah: seekbar tipis + deretan ikon (tanpa bilah hitam)
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66000000))))
                        .navigationBarsPadding()
                        .padding(bottom = if (landscape) 10.dp else 0.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(
                            start = if (landscape) startMargin + 8.dp else 11.dp,
                            end = if (landscape) 50.dp else 17.dp,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(clock(pos), color = Color.White, fontSize = 15.sp, style = TextStyle(shadow = Shadow(Color(0x99000000), blurRadius = 6f)))
                        SeekBar(
                            progress = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f,
                            onChange = { f -> scrubbing = true; pos = (f * dur).toLong() },
                            onFinish = { exo.seekTo(pos); scrubbing = false; touch++ },
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        )
                        Text("-" + clock((dur - pos).coerceAtLeast(0)), color = Color.White, fontSize = 15.sp, style = TextStyle(shadow = Shadow(Color(0x99000000), blurRadius = 6f)))
                    }
                    // posisi diukur dari MX: landscape dan portrait punya jarak berbeda
                    val wLock = if (landscape) 0.162f else 0.18f
                    val gap1 = if (landscape) 0.1685f else 0.11f
                    val wCell = if (landscape) 0.113f else 0.14f
                    val gap2 = if (landscape) 0.155f else 0f
                    val wSmall = if (landscape) 0.063f else 0.14f
                    val tail = if (landscape) 0.0495f else 0.01f
                    val szLock = if (landscape) 24.dp else 30.dp
                    val szSkip = if (landscape) 26.dp else 32.dp
                    val szPlay = if (landscape) 40.dp else 46.dp
                    val szSmall = if (landscape) 24.dp else 30.dp
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                        BarBtn(Icons.Filled.LockOpen, "Kunci layar", szLock, Modifier.weight(wLock)) {
                            locked = true; controls = true; osd = Osd("Layar terkunci")
                        }
                        Spacer(Modifier.weight(gap1))
                        BarBtn(Icons.Filled.SkipPrevious, "Sebelumnya", szSkip, Modifier.weight(wCell)) {
                            if (exo.hasPreviousMediaItem()) exo.seekToPreviousMediaItem() else exo.seekTo(0)
                            touch++
                        }
                        BarBtn(
                            when {
                                state == Player.STATE_ENDED -> Icons.Filled.Replay
                                isPlaying -> Icons.Filled.Pause
                                else -> Icons.Filled.PlayArrow
                            },
                            "Putar/Jeda", szPlay, Modifier.weight(wCell),
                        ) { togglePlay(); touch++ }
                        BarBtn(Icons.Filled.SkipNext, "Berikutnya", szSkip, Modifier.weight(wCell)) {
                            if (exo.hasNextMediaItem()) exo.seekToNextMediaItem()
                            touch++
                        }
                        if (gap2 > 0f) Spacer(Modifier.weight(gap2))
                        BarBtn(Icons.Filled.AspectRatio, "Rasio layar", szSmall, Modifier.weight(wSmall)) {
                            resize = (resize + 1) % RESIZE_MODES.size; osd = Osd(RESIZE_NAMES[resize])
                        }
                        BarBtn(Icons.Filled.PictureInPictureAlt, "PiP", szSmall, Modifier.weight(wSmall)) { act.enterPip() }
                        Spacer(Modifier.weight(tail))
                    }
                }
            }
        }
    }

    // ---- dialog ----
    when (dialog) {
        1 -> {
            val list = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it } }
            val labels = if (list.isEmpty()) listOf("Tidak ada track audio")
            else list.mapIndexed { n, (g, i) -> trackLabel(g.getTrackFormat(i), n + 1, true) }
            ChoiceDialog(
                "Track audio", labels, list.indexOfFirst { (g, i) -> g.isTrackSelected(i) },
                onSelect = { n ->
                    if (list.isNotEmpty()) {
                        val (g, i) = list[n]
                        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                    }
                    dialog = 0
                },
                onDismiss = { dialog = 0 },
            )
        }
        2 -> {
            val list = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
                .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g to it } }
            val disabled = exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
            val labels = listOf("Matikan subtitle") +
                list.mapIndexed { n, (g, i) -> trackLabel(g.getTrackFormat(i), n + 1, false) } +
                listOf("Muat file subtitle…")
            val sel = if (disabled) 0 else list.indexOfFirst { (g, i) -> g.isTrackSelected(i) }.let { if (it < 0) 0 else it + 1 }
            ChoiceDialog(
                "Subtitle", labels, sel,
                onSelect = { n ->
                    when {
                        n == 0 -> exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                        n == labels.lastIndex -> subPicker.launch(arrayOf("*/*"))
                        else -> {
                            val (g, i) = list[n - 1]
                            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                        }
                    }
                    dialog = 0
                },
                onDismiss = { dialog = 0 },
                extra = {
                    Text("Ukuran subtitle: $subScale%", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Slider(
                        value = subScale.toFloat(),
                        onValueChange = { subScale = it.roundToInt() },
                        onValueChangeFinished = { Prefs.subScale = subScale },
                        valueRange = 50f..250f,
                    )
                },
            )
        }
        3 -> ChoiceDialog(
            "Kecepatan", SPEEDS.map { "${it}x" }, SPEEDS.indexOf(speed),
            onSelect = { n -> speed = SPEEDS[n]; exo.setPlaybackSpeed(speed); osd = Osd("Kecepatan ${speed}x"); dialog = 0 },
            onDismiss = { dialog = 0 },
        )
        5 -> DarkChoiceDialog(
            "Pilih dekoder", listOf("Dekoder HW", "Dekoder HW+", "Dekoder SW"), act.decoder,
            onSelect = { n -> dialog = 0; act.changeDecoder(n) },
            onDismiss = { dialog = 0 },
        )
        4 -> ChoiceDialog(
            "Rasio layar", RESIZE_NAMES, resize,
            onSelect = { n -> resize = n; osd = Osd(RESIZE_NAMES[n]); dialog = 0 },
            onDismiss = { dialog = 0 },
        )
    }
}

private fun clock(ms: Long): String {
    val t = fmtTime(ms)
    return if (t.count { it == ':' } == 1) t.padStart(5, '0') else t
}

/** Seekbar tipis dengan titik biru, seperti MX. */
@Composable
private fun SeekBar(progress: Float, onChange: (Float) -> Unit, onFinish: () -> Unit, modifier: Modifier) {
    val blue = Color(0xFF4DA3F7)
    Box(
        modifier.height(36.dp)
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    val pad = 8.dp.toPx()
                    onChange(((o.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)); onFinish()
                }
            }
            .pointerInput(Unit) {
                val pad = 8.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { o -> onChange(((o.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)) },
                    onDragEnd = { onFinish() },
                    onDragCancel = { onFinish() },
                ) { change, _ ->
                    change.consume()
                    onChange(((change.position.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f))
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 8.dp.toPx()
            val cy = size.height / 2
            val x0 = pad
            val x1 = size.width - pad
            val xp = x0 + (x1 - x0) * progress
            val th = 3.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.3f), Offset(x0, cy), Offset(x1, cy), strokeWidth = th)
            drawLine(blue, Offset(x0, cy), Offset(xp, cy), strokeWidth = th)
            drawCircle(blue, 7.dp.toPx(), Offset(xp, cy))
        }
    }
}

@Composable
private fun BarBtn(icon: ImageVector, desc: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight().defaultMinSize(minWidth = 48.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, Modifier.size(size), tint = Color.White) }
}

@Composable
private fun DarkChoiceDialog(
    title: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(2.dp), color = Color(0xFF0E0E0E),
            border = BorderStroke(1.dp, Color(0xFF3A3A3A)),
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                Text(title, color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(start = 18.dp, bottom = 10.dp))
                options.forEachIndexed { i, o ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(i) }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = i == selected, onClick = { onSelect(i) },
                            colors = androidx.compose.material3.RadioButtonDefaults.colors(
                                selectedColor = Color(0xFF4DA3F7), unselectedColor = Color(0xFFCCCCCC),
                            ),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(o, color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundBtn(active: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .background(if (active) Color(0xFF8E9BDB) else Color(0x99000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun CtlButton(
    icon: ImageVector,
    desc: String,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) { Icon(icon, desc, tint = tint, modifier = Modifier.size(size)) }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        title = { Text(title) },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    itemsIndexed(options) { i, o ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onSelect(i) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = i == selected, onClick = { onSelect(i) })
                            Spacer(Modifier.width(6.dp))
                            Text(o, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                extra?.invoke()
            }
        },
    )
}

private fun trackLabel(f: Format, n: Int, audio: Boolean): String {
    val lang = f.language?.takeIf { it.isNotBlank() && it != "und" }
        ?.let { Locale.forLanguageTag(it).displayLanguage }?.takeIf { it.isNotBlank() }
    val name = f.label ?: lang ?: "Track $n"
    return if (audio && f.channelCount > 0) "$name • ${f.channelCount}ch" else name
}

private fun addSubtitle(ctx: Context, exo: ExoPlayer, uri: Uri) {
    var name = "subtitle"
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
    }
    val mime = when (name.substringAfterLast('.', "").lowercase()) {
        "vtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "ttml", "xml", "dfxp" -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }
    val conf = MediaItem.SubtitleConfiguration.Builder(uri)
        .setMimeType(mime)
        .setLabel(name)
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
        .build()
    val idx = exo.currentMediaItemIndex
    val p = exo.currentPosition
    val list = (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it) }.toMutableList()
    list[idx] = list[idx].buildUpon().setSubtitleConfigurations(listOf(conf)).build()
    exo.setMediaItems(list, idx, p)
    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
}
