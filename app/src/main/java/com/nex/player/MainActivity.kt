package com.nex.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var videos by mutableStateOf<List<Video>>(emptyList())
    private var loading by mutableStateOf(false)
    private var granted by mutableStateOf(false)
    private var tick by mutableIntStateOf(0)
    private var initialPlaylist by mutableStateOf<Long?>(null)

    private val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
    else Manifest.permission.READ_EXTERNAL_STORAGE

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) refresh()
    }

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            startActivity(
                Intent(this, PlayerActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        granted = hasAccess()
        readPlaylistExtra(intent)
        setContent {
            NexTheme {
                LibraryScreen(
                    videos = videos,
                    loading = loading,
                    granted = granted,
                    tick = tick,
                    onRequestPermission = { permLauncher.launch(perm) },
                    onRefresh = { refresh() },
                    onOpenFile = { openFile.launch(arrayOf("video/*", "audio/*")) },
                    initialPlaylist = initialPlaylist,
                    onPlay = { list, index, decoder ->
                        PlaylistHolder.items = list.map { PlayItem(it.uri, it.title, it.subs) }
                        startActivity(
                            Intent(this, PlayerActivity::class.java)
                                .putExtra("index", index)
                                .putExtra("decoder", decoder)
                        )
                    },
                )
            }
        }
    }

    private fun hasAccess(): Boolean =
        ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED ||
            android.os.Environment.isExternalStorageManager()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readPlaylistExtra(intent)
    }

    private fun readPlaylistExtra(i: Intent?) {
        val id = i?.getLongExtra("playlist", -1L) ?: -1L
        if (id != -1L) initialPlaylist = id
    }

    override fun onResume() {
        super.onResume()
        tick++
        granted = hasAccess()
        if (granted) refresh()
    }

    private fun refresh() {
        if (loading) return
        lifecycleScope.launch {
            loading = true
            videos = VideoRepo.load(this@MainActivity)
            loading = false
        }
    }
}
