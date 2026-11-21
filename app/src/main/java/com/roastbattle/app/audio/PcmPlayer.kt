package com.roastbattle.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Plays a PCM clip and reports the playback position, so the mouth stays in sync with the audio. */
class PcmPlayer {
    private var track: AudioTrack? = null
    private var length = 0

    fun play(pcm: ShortArray, sampleRate: Int) {
        release()
        if (pcm.isEmpty()) return
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        t.write(pcm, 0, pcm.size)
        t.play()
        track = t
        length = pcm.size
    }

    /** Samples played so far. */
    fun positionSamples(): Int = track?.playbackHeadPosition ?: 0

    fun isFinished(): Boolean = track == null || positionSamples() >= length

    fun release() {
        track?.let {
            runCatching { it.stop() }
            it.release()
        }
        track = null
        length = 0
    }
}
