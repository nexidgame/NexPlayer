package com.nex.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.*
import java.nio.ByteBuffer

/** Mode stereo (0 stereo, 1 terbalik, 2 kiri, 3 kanan, 4 mono) dan jeda audio. */
class AudioFx : BaseAudioProcessor() {
    companion object {
        @Volatile var mode = 0
        @Volatile var delayMs = 0
        val needed get() = mode != 0 || delayMs != 0
    }
    private var applied = 0

    override fun onConfigure(f: AudioProcessor.AudioFormat) =
        if (f.encoding == androidx.media3.common.C.ENCODING_PCM_16BIT) f else AudioProcessor.AudioFormat.NOT_SET
    override fun onFlush() { applied = 0 }

    override fun queueInput(input: ByteBuffer) {
        val ch = inputAudioFormat.channelCount
        val frame = ch * 2
        // selisih jeda: positif = sisipkan hening, negatif = buang sampel
        var diff = (delayMs - applied).toLong() * inputAudioFormat.sampleRate / 1000
        if (diff < 0) {
            val skip = minOf(-diff, (input.remaining() / frame).toLong()).toInt()
            input.position(input.position() + skip * frame)
            diff = -skip.toLong()
        }
        applied += (diff * 1000 / inputAudioFormat.sampleRate).toInt()
        if (kotlin.math.abs(delayMs - applied) <= 1) applied = delayMs
        val silence = maxOf(diff, 0L).toInt() * frame
        val out = replaceOutputBuffer(silence + input.remaining())
        repeat(silence) { out.put(0) }
        if (ch == 2 && mode != 0) while (input.remaining() >= 4) {
            val l = input.short
            val r = input.short
            val m = ((l + r) / 2).toShort()
            out.putShort(when (mode) { 1 -> r; 2 -> l; 3 -> r; else -> m })
            out.putShort(when (mode) { 1 -> l; 2 -> l; 3 -> r; else -> m })
        } else out.put(input)
        out.flip()
    }
}

open class NexRenderers(c: Context) : DefaultRenderersFactory(c) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        // jalur audio bawaan tidak disentuh selama fitur ini tidak dipakai
        if (!AudioFx.needed) super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)!!
        else DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf<AudioProcessor>(AudioFx()))
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams).build()
}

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
