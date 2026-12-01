package com.nex.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class Video(
    val id: Long,
    val uri: Uri,
    val title: String,
    val durationMs: Long,
    val size: Long,
    val folder: String,
    val folderId: Long,
    val added: Long,
    val width: Int,
    val height: Int,
    val path: String,
    val mime: String,
    /** Path file subtitel di folder yang sama (nama sama dengan video), hanya terisi bila izin semua file aktif. */
    val subs: List<String> = emptyList(),
) {
    val key: String get() = uri.toString()
}

data class FolderItem(
    val id: Long,
    val name: String,
    val count: Int,
    val newest: Long,
    val path: String,
    val size: Long,
)

data class PlayItem(val uri: Uri, val title: String, val subs: List<String> = emptyList())

/** Daftar putar dipegang di memori agar tidak membebani Intent. */
object PlaylistHolder {
    @Volatile var items: List<PlayItem> = emptyList()

    /** Pemutar yang sedang aktif (diisi PlayerActivity) untuk fitur "Mainkan Berikutnya". */
    @Volatile var player: ExoPlayer? = null

    fun playNext(v: Video): Boolean {
        val p = player ?: return false
        return runCatching {
            val item = MediaItem.Builder()
                .setUri(v.uri)
                .setMediaId(v.uri.toString())
                .setSubtitleConfigurations(subtitleConfigs(v.subs))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(v.title).build())
                .build()
            p.addMediaItem(p.currentMediaItemIndex + 1, item)
        }.isSuccess
    }
}

object VideoRepo {
    suspend fun load(ctx: Context): List<Video> = withContext(Dispatchers.IO) {
        val out = ArrayList<Video>()
        val base = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.MIME_TYPE,
        )
        runCatching {
            ctx.contentResolver.query(base, proj, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val iBid = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
                val iBname = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val iAdd = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val iW = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val iH = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val iPath = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val iMime = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val name = c.getString(iName) ?: "Video"
                    out.add(
                        Video(
                            id = id,
                            uri = ContentUris.withAppendedId(base, id),
                            title = name.substringBeforeLast('.'),
                            durationMs = c.getLong(iDur),
                            size = c.getLong(iSize),
                            folder = c.getString(iBname) ?: "Lainnya",
                            folderId = c.getLong(iBid),
                            added = c.getLong(iAdd),
                            width = c.getInt(iW),
                            height = c.getInt(iH),
                            path = c.getString(iPath) ?: "",
                            mime = c.getString(iMime) ?: "video/*",
                        )
                    )
                }
            }
        }
        if (FileOps.hasAllFiles()) attachSubs(out) else out
    }

    private val SUB_EXT = listOf("srt", "vtt", "ass", "ssa")
    private val SUB_REST = Regex("^([a-z]{2,3}(-[a-z0-9]{2,4})?\\.)?(srt|vtt|ass|ssa)$")

    /** Cari file subtitel bernama sama dengan video (film.srt, film.id.srt, ...). Tiap folder dibaca sekali. */
    private fun attachSubs(list: List<Video>): List<Video> {
        val dirCache = HashMap<String, List<String>>()
        return list.map { v ->
            val f = File(v.path)
            val dir = f.parent ?: return@map v
            val names = dirCache.getOrPut(dir) {
                runCatching { File(dir).list()?.filter { n -> SUB_EXT.any { n.lowercase().endsWith(".$it") } } }
                    .getOrNull() ?: emptyList()
            }
            if (names.isEmpty()) return@map v
            val base = f.nameWithoutExtension.lowercase()
            val found = names.filter { n ->
                val ln = n.lowercase()
                ln.startsWith("$base.") && SUB_REST.matches(ln.substring(base.length + 1))
            }.sorted()
            if (found.isEmpty()) v else v.copy(subs = found.map { "$dir/$it" })
        }
    }
}

/** Konfigurasi subtitel eksternal untuk ExoPlayer; bahasa Indonesia dipilih dulu bila ada. */
fun subtitleConfigs(paths: List<String>): List<MediaItem.SubtitleConfiguration> {
    if (paths.isEmpty()) return emptyList()
    val langs = paths.map { p ->
        val parts = File(p).nameWithoutExtension.split('.')
        val last = parts.lastOrNull()?.lowercase()
        if (parts.size > 1 && last != null && Regex("^[a-z]{2,3}(-[a-z0-9]{2,4})?$").matches(last)) last else null
    }
    val def = langs.indexOfFirst { it == "id" || it == "ind" }.takeIf { it >= 0 } ?: 0
    return paths.mapIndexed { i, p ->
        val mime = when (File(p).extension.lowercase()) {
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(File(p)))
            .setMimeType(mime)
            .setLanguage(langs[i])
            .setLabel(File(p).name)
            .setSelectionFlags(if (i == def) C.SELECTION_FLAG_DEFAULT else 0)
            .build()
    }
}

/** Teks lencana di daftar video: SRT / VTT / ASS / SSA. */
fun subBadge(v: Video): String = File(v.subs.first()).extension.uppercase()

fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
    else String.format(Locale.US, "%d:%02d", m, sec)
}

fun fmtSize(b: Long): String = when {
    b >= 1L shl 30 -> String.format(Locale.US, "%.2f GB", b / 1073741824.0)
    b >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
    else -> String.format(Locale.US, "%d KB", b / 1024)
}

/** "1 mnt 34 dtk" */
fun durWords(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return buildString {
        if (h > 0) append("$h jam ")
        if (m > 0 || h > 0) append("$m mnt ")
        append("$sec dtk")
    }
}
