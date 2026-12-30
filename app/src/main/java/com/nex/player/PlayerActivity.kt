package com.nex.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import kotlin.math.roundToInt

class PlayerActivity : ComponentActivity() {

    lateinit var exo: ExoPlayer
        private set
    var inPip by mutableStateOf(false)
        private set

    private var orientationSet = false
    var resumedFrom: Long = 0L
        private set
    var decoderLabel: String = "HW"
        private set
    var decoder: Int = 0
        private set
    private var playerVersion by mutableIntStateOf(0)
    private val am by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val data = intent?.data
        val items: List<PlayItem>
        val startIndex: Int
        if (intent?.action == Intent.ACTION_VIEW && data != null) {
            items = listOf(PlayItem(data, displayName(data)))
            startIndex = 0
        } else {
            items = PlaylistHolder.items
            startIndex = intent?.getIntExtra("index", 0) ?: 0
        }
        if (items.isEmpty()) {
            finish()
            return
        }
        val idx = startIndex.coerceIn(0, items.size - 1)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        // 0 = Dekoder HW, 1 = HW+ (fallback dekoder lain), 2 = SW (utamakan dekoder software)
        decoder = (intent?.getIntExtra("decoder", 0) ?: 0).coerceIn(0, 2)
        exo = buildPlayer(decoder)

        val mediaItems = items.map {
            MediaItem.Builder()
                .setUri(it.uri)
                .setMediaId(it.uri.toString())
                .setSubtitleConfigurations(subtitleConfigs(it.subs))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).build())
                .build()
        }
        val key = items[idx].uri.toString()
        val startPos = if (Prefs.autoResume) Prefs.getResume(key) else 0L
        resumedFrom = startPos
        decoderLabel = listOf("HW", "HW+", "SW")[decoder]
        exo.setMediaItems(mediaItems, idx, startPos)
        exo.repeatMode = Prefs.loop
        Prefs.markPlayed(key)
        exo.prepare()
        exo.playWhenReady = true
        PlaylistHolder.player = exo

        setContent {
            NexTheme(dark = true) {
                val v = playerVersion
                key(v) { PlayerScreen(this, exo) }
            }
        }
    }

    var subSource: android.net.Uri? = null
    var subDelay = 0
    var subSpeed = 100
    var fxInstalled = false
    var swAudio = false
        private set

    fun useSwAudio(on: Boolean) {
        swAudio = on
        changeDecoder(decoder, force = true)
    }

    private fun buildPlayer(dec: Int): ExoPlayer {
        val selector = MediaCodecSelector { mime, secure, tunneling ->
            val list = MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
            if (dec == 2 || (swAudio && mime.startsWith("audio/"))) list.sortedBy { if (it.softwareOnly) 0 else 1 } else list
        }
        fxInstalled = AudioFx.needed
        val renderers = NexRenderers(this)
            .setMediaCodecSelector(selector)
            .setEnableDecoderFallback(dec != 0)
        return ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(NexSources(this))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(), true
            )
            .build()
    }

    /** Ganti dekoder saat memutar: pemutar dibangun ulang dan lanjut dari posisi yang sama. */
    fun changeDecoder(d: Int, force: Boolean = false) {
        if (d == decoder && !force) return
        val old = exo
        val idx = old.currentMediaItemIndex
        val pos = old.currentPosition
        val list = (0 until old.mediaItemCount).map { old.getMediaItemAt(it) }
        val play = old.playWhenReady
        val speed = old.playbackParameters.speed
        val rep = old.repeatMode
        old.release()
        decoder = d
        decoderLabel = listOf("HW", "HW+", "SW")[d]
        resumedFrom = 0L
        exo = buildPlayer(d).also {
            it.setMediaItems(list, idx, pos)
            it.repeatMode = rep
            it.setPlaybackSpeed(speed)
            it.prepare()
            it.playWhenReady = play
        }
        PlaylistHolder.player = exo
        playerVersion++
    }

    /** Bilah sistem (status + navigasi) tampil bersama kontrol, sembunyi saat kontrol hilang. */
    fun showSystemBars(show: Boolean) {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        if (show) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun displayName(uri: Uri): String {
        var name: String? = null
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) name = it.getString(0)
            }
        }
        return (name ?: uri.lastPathSegment ?: "Video").substringBeforeLast('.')
    }

    // ---- kontrol yang dipakai UI ----
    fun saveResume() {
        if (!::exo.isInitialized) return
        val m = exo.currentMediaItem ?: return
        val d = exo.duration
        val p = exo.currentPosition
        if (d != C.TIME_UNSET && d > 0 && p >= d - 8000) Prefs.markDone(m.mediaId)
        else Prefs.setResume(m.mediaId, p)
    }

    /** Tidak lagi memaksa orientasi: HP portrait tetap portrait, walau videonya lebar. */
    fun autoOrient(w: Int, h: Int) {
        // sengaja kosong; orientasi hanya berubah lewat tombol putar layar atau rotasi HP
    }

    fun toggleOrientation() {
        orientationSet = true
        requestedOrientation =
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    fun brightness(): Float {
        val b = window.attributes.screenBrightness
        if (b >= 0f) return b
        val sys = runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
        return (sys / 255f).coerceIn(0.05f, 1f)
    }

    fun setBrightness(v: Float) {
        val lp = window.attributes
        lp.screenBrightness = v
        window.attributes = lp
    }

    fun volumeLevel(): Float =
        am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    fun setVolumeLevel(v: Float) {
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (v * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
    }

    fun enterPip() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val s = exo.videoSize
        val ratio = if (s.width > 0 && s.height > 0) Rational(s.width, s.height).let {
            // batasi rasio yang diizinkan sistem (0.418 .. 2.39)
            val f = it.toFloat()
            if (f < 0.42f || f > 2.39f) Rational(16, 9) else it
        } else Rational(16, 9)
        runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (::exo.isInitialized && exo.isPlaying) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    override fun onStop() {
        super.onStop()
        if (::exo.isInitialized) {
            saveResume()
            exo.pause()
        }
    }

    override fun onDestroy() {
        if (::exo.isInitialized) {
            saveResume()
            if (PlaylistHolder.player === exo) PlaylistHolder.player = null
            exo.release()
        }
        super.onDestroy()
    }
}
