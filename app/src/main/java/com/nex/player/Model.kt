package com.nex.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

data class PlayItem(val uri: Uri, val title: String)

/** Daftar putar dipegang di memori agar tidak membebani Intent. */
object PlaylistHolder {
    @Volatile var items: List<PlayItem> = emptyList()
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
        out
    }
}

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
