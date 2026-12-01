package com.nex.player

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object Prefs {
    private lateinit var sp: SharedPreferences
    private lateinit var rp: SharedPreferences

    fun init(c: Context) {
        sp = c.getSharedPreferences("nex", Context.MODE_PRIVATE)
        rp = c.getSharedPreferences("nex_resume", Context.MODE_PRIVATE)
    }

    var autoResume: Boolean
        get() = sp.getBoolean("autoResume", true)
        set(v) = sp.edit().putBoolean("autoResume", v).apply()
    var subScale: Int
        get() = sp.getInt("subScale", 100)
        set(v) = sp.edit().putInt("subScale", v).apply()
    var loop: Int
        get() = sp.getInt("loop", 0)
        set(v) = sp.edit().putInt("loop", v).apply()
    var fileSort: Int
        get() = sp.getInt("fileSort", 0)
        set(v) = sp.edit().putInt("fileSort", v).apply()
    var folderSort: Int
        get() = sp.getInt("folderSort", 1)
        set(v) = sp.edit().putInt("folderSort", v).apply()
    var sortRev: Boolean
        get() = sp.getBoolean("sortRev", false)
        set(v) = sp.edit().putBoolean("sortRev", v).apply()
    var showHidden: Boolean
        get() = sp.getBoolean("showHidden", false)
        set(v) = sp.edit().putBoolean("showHidden", v).apply()

    // ---- posisi lanjut & status putar ----
    fun getResume(key: String): Long = rp.getLong(key, 0L)
    fun setResume(key: String, ms: Long) {
        if (ms < 5000) rp.edit().remove(key).apply() else rp.edit().putLong(key, ms).apply()
    }
    fun clearResume(key: String) = rp.edit().remove(key).apply()
    fun isPlayed(key: String): Boolean = rp.contains("p_$key")
    fun isDone(key: String): Boolean = rp.contains("d_$key")
    fun lastPlayed(key: String): Long = rp.getLong("t_$key", 0L)

    /** Dipanggil saat video mulai diputar. */
    fun markPlayed(key: String) {
        rp.edit().putBoolean("p_$key", true).putLong("t_$key", System.currentTimeMillis()).apply()
    }

    // ---- Tandai sebagai ----
    fun markNew(key: String) {
        rp.edit().remove("p_$key").remove("d_$key").remove("t_$key").remove(key).apply()
    }
    fun markDone(key: String) {
        rp.edit().putBoolean("p_$key", true).putBoolean("d_$key", true).remove(key).apply()
    }
    fun markLast(key: String) {
        rp.edit().putBoolean("p_$key", true).remove("d_$key")
            .putLong("t_$key", System.currentTimeMillis()).apply()
    }
    fun markNone(key: String) {
        rp.edit().putBoolean("p_$key", true).remove("d_$key").remove(key).apply()
    }

    // ---- sembunyikan ----
    private fun longSet(k: String): Set<Long> =
        (sp.getStringSet(k, emptySet()) ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet()

    private fun updateSet(k: String, ids: Collection<Long>, add: Boolean) {
        val cur = longSet(k).toMutableSet()
        if (add) cur.addAll(ids) else cur.removeAll(ids.toSet())
        sp.edit().putStringSet(k, cur.map { it.toString() }.toSet()).apply()
    }

    fun hiddenFolders(): Set<Long> = longSet("hidFolders")
    fun hiddenVideos(): Set<Long> = longSet("hidVideos")
    fun setHiddenFolders(ids: Collection<Long>, hide: Boolean) = updateSet("hidFolders", ids, hide)
    fun setHiddenVideos(ids: Collection<Long>, hide: Boolean) = updateSet("hidVideos", ids, hide)

    // ---- Daftar putar (banyak, bernama) ----
    fun playlists(): List<Playlist> {
        val raw = sp.getString("playlists", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val a = o.getJSONArray("ids")
                Playlist(o.getLong("id"), o.getString("name"), (0 until a.length()).map { a.getLong(it) })
            }
        }.getOrDefault(emptyList())
    }

    private fun savePlaylists(l: List<Playlist>) {
        val arr = JSONArray()
        l.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("ids", JSONArray(it.ids))) }
        sp.edit().putString("playlists", arr.toString()).apply()
    }

    private fun mutate(id: Long, f: (Playlist) -> Playlist) =
        savePlaylists(playlists().map { if (it.id == id) f(it) else it })

    fun createPlaylist(name: String): Playlist {
        val p = Playlist(System.currentTimeMillis(), name.trim(), emptyList())
        savePlaylists(playlists() + p)
        return p
    }

    fun renamePlaylist(id: Long, name: String) = mutate(id) { it.copy(name = name.trim()) }
    fun deletePlaylist(id: Long) = savePlaylists(playlists().filter { it.id != id })
    fun clearPlaylist(id: Long) = mutate(id) { it.copy(ids = emptyList()) }

    /** @return jumlah video yang benar-benar baru ditambahkan */
    fun addToPlaylist(id: Long, ids: Collection<Long>): Int {
        var added = 0
        mutate(id) { p ->
            val cur = p.ids.toMutableList()
            for (v in ids) if (v !in cur) { cur.add(v); added++ }
            p.copy(ids = cur)
        }
        return added
    }

    fun removeFromPlaylist(id: Long, ids: Collection<Long>) {
        val rm = ids.toSet()
        mutate(id) { p -> p.copy(ids = p.ids.filter { it !in rm }) }
    }

    fun removeVideosEverywhere(ids: Collection<Long>) {
        val rm = ids.toSet()
        savePlaylists(playlists().map { p -> p.copy(ids = p.ids.filter { it !in rm }) })
    }
}

data class Playlist(val id: Long, val name: String, val ids: List<Long>)
