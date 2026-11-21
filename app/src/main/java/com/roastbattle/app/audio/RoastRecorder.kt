package com.roastbattle.app.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Records a roast as a small AAC file (about 120 KB for 30 s), the format Gemini takes directly.
 * Up to [MAX_SECONDS]; [level] gives a 0..1 loudness for the on-screen meter.
 */
class RoastRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    /** Starts recording; [onMaxReached] runs (on the main thread) if the time limit stops it. */
    fun start(onMaxReached: () -> Unit) {
        stop()
        val out = File(context.cacheDir, "roast_${System.currentTimeMillis()}.m4a")
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(32_000)
            r.setMaxDuration(MAX_SECONDS * 1000)
            r.setOutputFile(out.absolutePath)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onMaxReached()
            }
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release()
            out.delete()
            throw e
        }
        recorder = r
        file = out
        startedAt = System.currentTimeMillis()
    }

    /** Stops and returns the recording, or null if it was too short or failed. */
    fun stop(): File? {
        val r = recorder ?: return null
        recorder = null
        val out = file
        file = null
        val ok = runCatching { r.stop() }.isSuccess // throws if stopped right after start
        r.release()
        val long = System.currentTimeMillis() - startedAt >= MIN_MS
        return if (ok && long && out != null && out.length() > 0) out else {
            out?.delete()
            null
        }
    }

    fun elapsedMs(): Long = if (recorder != null) System.currentTimeMillis() - startedAt else 0L

    /** 0..1 loudness since the last call. */
    fun level(): Float {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (kotlin.math.sqrt(amp / 32767f)).coerceIn(0f, 1f)
    }

    companion object {
        const val MAX_SECONDS = 30
        const val MIN_MS = 700L
        const val MIME = "audio/mp4"
    }
}
