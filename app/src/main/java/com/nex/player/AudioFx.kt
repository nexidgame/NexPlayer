package com.nex.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.*

/** File audio luar (disimpan di tag MediaItem) digabung dengan video. */
class NexSources(private val c: Context) : MediaSource.Factory by DefaultMediaSourceFactory(c) {
    private val base = DefaultMediaSourceFactory(c)
    override fun createMediaSource(item: MediaItem): MediaSource {
        val video = base.createMediaSource(item)
        val audio = item.localConfiguration?.tag as? Uri ?: return video
        return MergingMediaSource(true, video,
            ProgressiveMediaSource.Factory(DefaultDataSource.Factory(c)).createMediaSource(MediaItem.fromUri(audio)))
    }
}
