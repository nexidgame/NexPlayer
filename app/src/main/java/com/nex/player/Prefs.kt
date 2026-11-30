package com.nex.player

import android.content.Context
import android.content.SharedPreferences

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

    fun getResume(key: String): Long = rp.getLong(key, 0L)
    fun setResume(key: String, ms: Long) {
        if (ms < 5000) rp.edit().remove(key).apply() else rp.edit().putLong(key, ms).apply()
    }
    fun clearResume(key: String) = rp.edit().remove(key).apply()
    fun isPlayed(key: String): Boolean = rp.contains("p_$key")
    fun markPlayed(key: String) {
        if (!rp.contains("p_$key")) rp.edit().putBoolean("p_$key", true).apply()
    }
}
