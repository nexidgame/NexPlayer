package com.nex.player

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaScannerConnection
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

data class InfoSection(val header: String?, val rows: List<Pair<String, String>>)
data class InfoData(val title: String, val subtitle: String?, val sections: List<InfoSection>)

object FileOps {
    private val idLocale = Locale("id", "ID")

    val root: File get() = Environment.getExternalStorageDirectory()
    fun hasAllFiles(): Boolean = Environment.isExternalStorageManager()

    // ---------- util ----------
    private fun mediaPaths(f: File): List<String> =
        if (f.isDirectory) f.walkTopDown().filter { it.isFile }.map { it.path }.toList() else listOf(f.path)

    private suspend fun scan(ctx: Context, paths: List<String>) {
        if (paths.isEmpty()) return
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Unit> { cont ->
                val left = AtomicInteger(paths.size)
                MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null) { _, _ ->
                    if (left.decrementAndGet() == 0 && cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    private fun unique(dir: File, name: String, isDir: Boolean): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val hasExt = !isDir && name.contains('.')
        val base = if (hasExt) name.substringBeforeLast('.') else name
        val ext = if (hasExt) "." + name.substringAfterLast('.') else ""
        var i = 1
        while (true) {
            f = File(dir, "$base ($i)$ext")
            if (!f.exists()) return f
            i++
        }
    }

    // ---------- operasi berkas ----------
    suspend fun rename(ctx: Context, src: File, newName: String): Boolean = withContext(Dispatchers.IO) {
        val name = newName.trim()
        val parent = src.parentFile
        if (name.isEmpty() || name.contains('/') || parent == null) return@withContext false
        val dst = File(parent, name)
        if (dst.exists()) return@withContext false
        val old = mediaPaths(src)
        if (!src.renameTo(dst)) return@withContext false
        scan(ctx, old + mediaPaths(dst))
        true
    }

    suspend fun delete(ctx: Context, files: List<File>): Int = withContext(Dispatchers.IO) {
        var n = 0
        val paths = ArrayList<String>()
        for (f in files) {
            paths += f.path
            if (f.delete()) n++
        }
        scan(ctx, paths)
        n
    }

    private fun transferOne(src: File, destDir: File, move: Boolean, touched: MutableList<String>): Boolean {
        val srcParent = src.parentFile?.canonicalPath
        val destPath = destDir.canonicalPath
        if (move && srcParent == destPath) return false
        if (src.isDirectory) {
            val sp = src.canonicalPath
            if (destPath == sp || destPath.startsWith(sp + File.separator)) return false
        }
        val target = unique(destDir, src.name, src.isDirectory)
        val before = mediaPaths(src)
        if (move) {
            if (!src.renameTo(target)) {
                src.copyRecursively(target, false)
                src.deleteRecursively()
            }
        } else {
            src.copyRecursively(target, false)
        }
        touched += before
        touched += mediaPaths(target)
        return true
    }

    suspend fun transfer(ctx: Context, sources: List<File>, destDir: File, move: Boolean): Int =
        withContext(Dispatchers.IO) {
            var ok = 0
            val touched = ArrayList<String>()
            for (src in sources) {
                val done = runCatching { transferOne(src, destDir, move, touched) }.getOrDefault(false)
                if (done) ok++
            }
            scan(ctx, touched)
            ok
        }

    fun listDirs(dir: File): List<Pair<File, Int>> =
        (dir.listFiles() ?: emptyArray())
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .sortedBy { it.name.lowercase() }
            .map { d -> d to (d.listFiles()?.count { it.isDirectory } ?: 0) }

    fun mkdir(dir: File, name: String): Boolean {
        val n = name.trim()
        return n.isNotEmpty() && !n.contains('/') && File(dir, n).mkdirs()
    }

    // ---------- info ----------
    private fun dateText(ms: Long): String =
        SimpleDateFormat("d MMMM yyyy 'pukul' h.mm a", idLocale).format(Date(ms))

    private fun sizeText(b: Long): String =
        "${fmtSize(b)} (${String.format(idLocale, "%,d", b)} bita)"

    private fun bitrate(bps: Long): String =
        if (bps >= 1_000_000) String.format(Locale.US, "%.1f Mbits/sec", bps / 1_000_000.0)
        else "${bps / 1000} kbits/sec"

    private fun container(mime: String): String = when (mime) {
        "video/mp4" -> "MPEG-4"
        "video/x-matroska" -> "Matroska"
        "video/webm" -> "WebM"
        "video/3gpp" -> "3GPP"
        "video/quicktime" -> "QuickTime"
        else -> mime.substringAfter('/').uppercase()
    }

    private fun codec(mime: String): String = when (mime) {
        "video/avc" -> "H.264 / AVC"
        "video/hevc" -> "H.265 / HEVC"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/av01" -> "AV1"
        "video/mp4v-es" -> "MPEG-4 Visual"
        "audio/mp4a-latm" -> "AAC (Advanced Audio Coding)"
        "audio/mpeg" -> "MP3"
        "audio/ac3" -> "AC-3"
        "audio/eac3" -> "E-AC-3"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        else -> mime
    }

    private fun MediaFormat.intOrNull(k: String): Int? =
        if (containsKey(k)) runCatching { getInteger(k) }.getOrNull() else null

    private fun streamSections(path: String): List<InfoSection> {
        val out = ArrayList<InfoSection>()
        val ex = MediaExtractor()
        try {
            ex.setDataSource(path)
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                val rows = ArrayList<Pair<String, String>>()
                when {
                    mime.startsWith("video/") -> {
                        rows += "Tipe" to "Video"
                        rows += "Codec" to codec(mime)
                        val w = f.intOrNull(MediaFormat.KEY_WIDTH)
                        val h = f.intOrNull(MediaFormat.KEY_HEIGHT)
                        if (w != null && h != null) rows += "Resolusi" to "$w x $h"
                        f.intOrNull(MediaFormat.KEY_FRAME_RATE)?.let { rows += "Laju frame" to "$it" }
                        f.intOrNull(MediaFormat.KEY_BIT_RATE)?.let { rows += "Laju bit" to bitrate(it.toLong()) }
                    }
                    mime.startsWith("audio/") -> {
                        rows += "Tipe" to "Audio"
                        rows += "Codec" to codec(mime)
                        f.intOrNull(MediaFormat.KEY_SAMPLE_RATE)?.let { rows += "Laju sampel" to "$it Hz" }
                        f.intOrNull(MediaFormat.KEY_CHANNEL_COUNT)?.let {
                            rows += "Saluran" to when (it) { 1 -> "Mono"; 2 -> "Stereo"; else -> "$it saluran" }
                        }
                        f.intOrNull(MediaFormat.KEY_BIT_RATE)?.let { rows += "Laju bit" to bitrate(it.toLong()) }
                    }
                    else -> {
                        rows += "Tipe" to "Subtitel"
                        rows += "Codec" to mime
                    }
                }
                f.getString(MediaFormat.KEY_LANGUAGE)?.takeIf { it.isNotBlank() && it != "und" }?.let {
                    rows += "Bahasa" to Locale.forLanguageTag(it).displayLanguage.ifBlank { it }
                }
                out += InfoSection("Mengalirkan #${out.size + 1}", rows)
            }
        } catch (_: Exception) {
        } finally {
            runCatching { ex.release() }
        }
        return out
    }

    private fun videoInfo(v: Video): InfoData {
        val f = File(v.path)
        val key = v.key
        val last = Prefs.lastPlayed(key)
        val resume = Prefs.getResume(key)
        val sections = ArrayList<InfoSection>()
        sections += InfoSection(
            null, listOf(
                "Berkas" to f.name,
                "Lokasi" to (f.parent ?: "-"),
                "Ukuran" to sizeText(v.size),
                "Tanggal" to dateText(f.lastModified()),
            )
        )
        val media = arrayListOf("Format" to container(v.mime))
        if (v.width > 0) media += "Resolusi" to "${v.width} x ${v.height}"
        media += "Durasi" to fmtTime(v.durationMs)
        sections += InfoSection("Media", media)
        sections += InfoSection(
            "Riwayat Pemutaran", listOf(
                "Selesai" to if (Prefs.isDone(key)) "Selesai" else "Belum Selesai",
                "Waktu pemutaran terakhir" to if (last > 0) dateText(last) else "-",
                "Posisi terakhir" to if (resume > 0) fmtTime(resume) else "-",
            )
        )
        sections += streamSections(v.path)
        return InfoData(f.nameWithoutExtension, null, sections)
    }

    private fun folderInfo(fo: FolderItem, vids: List<Video>): InfoData {
        val f = File(fo.path)
        val total = vids.sumOf { it.size }
        return InfoData(
            fo.name, "Folder", listOf(
                InfoSection(
                    null, listOf(
                        "Lokasi" to fo.path,
                        "Tanggal" to dateText(f.lastModified()),
                        "Ukuran total" to sizeText(total),
                        "Ditemukan" to "${vids.size} video",
                    )
                )
            )
        )
    }

    /** Info untuk seleksi: satu folder / satu video / banyak item. */
    fun buildInfo(folders: List<FolderItem>, videos: List<Video>, isFolders: Boolean): InfoData {
        if (isFolders && folders.size == 1) return folderInfo(folders[0], videos)
        if (!isFolders && videos.size == 1) return videoInfo(videos[0])
        val count = if (isFolders) folders.size else videos.size
        return InfoData(
            "$count item dipilih", null, listOf(
                InfoSection(
                    null, listOf(
                        "Ukuran total" to sizeText(videos.sumOf { it.size }),
                        "Ditemukan" to "${videos.size} video",
                    )
                )
            )
        )
    }
}
