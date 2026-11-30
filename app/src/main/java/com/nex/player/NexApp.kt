package com.nex.player

import android.app.Application

class NexApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
    }
}
