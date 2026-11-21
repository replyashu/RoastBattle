package com.roastbattle.app.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/**
 * The judge's voice: the phone's own text-to-speech engine (on-device, e.g. Speech Services by Google) reads the
 * text into a WAV file, which becomes 16 kHz PCM for lip-sync. Nothing is uploaded.
 */
class TextToVoice(context: Context) {

    enum class Status { READY, MISSING_DATA, NOT_SUPPORTED, NO_ENGINE }

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null

    /** Connects to the default engine. Returns false if the phone has no TTS engine at all. */
    suspend fun connect(): Boolean {
        if (tts != null) return true
        return suspendCancellableCoroutine { cont ->
            var engine: TextToSpeech? = null
            engine = TextToSpeech(appContext) { status ->
                // Left the screen while the engine was starting: don't keep it.
                if (status == TextToSpeech.SUCCESS && cont.isActive) {
                    tts = engine
                    cont.resume(true)
                } else {
                    engine?.shutdown()
                    if (cont.isActive) cont.resume(false)
                }
            }
            cont.invokeOnCancellation { if (tts == null) engine.shutdown() }
        }
    }

    fun status(locale: Locale): Status {
        val engine = tts ?: return Status.NO_ENGINE
        return when (engine.isLanguageAvailable(locale)) {
            TextToSpeech.LANG_MISSING_DATA -> Status.MISSING_DATA
            TextToSpeech.LANG_NOT_SUPPORTED -> Status.NOT_SUPPORTED
            else -> Status.READY
        }
    }

    /**
     * Speaks [text] into PCM at [SAMPLE_RATE], capped at [MAX_SECONDS].
     * Returns null if the engine failed.
     */
    suspend fun synthesize(text: String, locale: Locale): ShortArray? {
        val engine = tts ?: return null
        engine.language = locale
        val file = File(appContext.cacheDir, "tts_${System.currentTimeMillis()}.wav")
        val id = UUID.randomUUID().toString()
        val ok = suspendCancellableCoroutine { cont ->
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == id && cont.isActive) cont.resume(false)
                }
            })
            val queued = engine.synthesizeToFile(text, Bundle(), file, id)
            if (queued != TextToSpeech.SUCCESS && cont.isActive) cont.resume(false)
            cont.invokeOnCancellation { engine.stop() }
        }
        return try {
            if (!ok || !file.exists()) return null
            withContext(Dispatchers.Default) {
                val wav = WavReader.parse(file.readBytes()) ?: return@withContext null
                val pcm = Resampler.linear(wav.samples, wav.sampleRate, SAMPLE_RATE)
                val max = SAMPLE_RATE * MAX_SECONDS
                if (pcm.size > max) pcm.copyOf(max) else pcm
            }
        } finally {
            file.delete()
        }
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        const val SAMPLE_RATE = 16_000

        /** The judge's verdict speech is short (under 60 words), so 40 s is plenty. */
        const val MAX_SECONDS = 40
    }
}

/** Mono 16-bit PCM read from a WAV file. */
class WavAudio(val samples: ShortArray, val sampleRate: Int)

/** Minimal RIFF/WAVE reader for what TTS engines write: PCM 8/16-bit, mono or stereo (stereo is mixed down). */
object WavReader {
    fun parse(bytes: ByteArray): WavAudio? {
        if (bytes.size < 12 || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" || String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") {
            return null
        }
        var channels = 0
        var rate = 0
        var bits = 0
        var format = 0
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = le32(bytes, pos + 4)
            val body = pos + 8
            if (size < 0) return null
            when (id) {
                "fmt " -> if (body + 16 <= bytes.size) {
                    format = le16(bytes, body)
                    channels = le16(bytes, body + 2)
                    rate = le32(bytes, body + 4)
                    bits = le16(bytes, body + 14)
                }
                "data" -> {
                    // Some engines write 0 or a too-large size while streaming: take what's there.
                    val end = if (size == 0 || body + size > bytes.size) bytes.size else body + size
                    return decode(bytes, body, end, format, channels, rate, bits)
                }
            }
            pos = body + size + (size and 1) // chunks are word-aligned
        }
        return null
    }

    private fun decode(b: ByteArray, start: Int, end: Int, format: Int, channels: Int, rate: Int, bits: Int): WavAudio? {
        // 1 = PCM, 0xFFFE = WAVE_FORMAT_EXTENSIBLE (PCM inside for TTS output)
        if ((format != 1 && format != 0xFFFE) || channels !in 1..2 || rate <= 0 || (bits != 16 && bits != 8)) return null
        val bytesPerSample = bits / 8
        val frameSize = bytesPerSample * channels
        val frames = (end - start) / frameSize
        val out = ShortArray(frames)
        for (i in 0 until frames) {
            var sum = 0
            for (ch in 0 until channels) {
                val p = start + i * frameSize + ch * bytesPerSample
                sum += if (bits == 16) le16s(b, p) else ((b[p].toInt() and 0xFF) - 128) shl 8
            }
            out[i] = (sum / channels).toShort()
        }
        return WavAudio(out, rate)
    }

    private fun le16(b: ByteArray, p: Int) = (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8)
    private fun le16s(b: ByteArray, p: Int) = le16(b, p).toShort().toInt()
    private fun le32(b: ByteArray, p: Int) =
        (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8) or ((b[p + 2].toInt() and 0xFF) shl 16) or (b[p + 3].toInt() shl 24)
}

object Resampler {
    /** Linear-interpolation resampling; fine for speech going down to 16 kHz for lip-sync and sharing. */
    fun linear(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (fromRate == toRate || input.isEmpty()) return input
        // Going down: low-pass first so hiss above the new Nyquist doesn't fold back as noise.
        val src = if (toRate < fromRate) lowPass(input, 0.45 * toRate / fromRate) else input
        return interpolate(src, fromRate, toRate)
    }

    private fun interpolate(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        val outSize = (input.size.toLong() * toRate / fromRate).toInt()
        val out = ShortArray(outSize)
        val step = fromRate.toDouble() / toRate
        for (i in 0 until outSize) {
            val x = i * step
            val i0 = x.toInt()
            val i1 = minOf(i0 + 1, input.size - 1)
            val frac = x - i0
            out[i] = (input[i0] * (1 - frac) + input[i1] * frac).toInt().toShort()
        }
        return out
    }

    /** Windowed-sinc FIR low-pass. [cutoff] is a fraction of the input rate (0..0.5). */
    internal fun lowPass(input: ShortArray, cutoff: Double, taps: Int = 31): ShortArray {
        val half = taps / 2
        val kernel = DoubleArray(taps) { k ->
            val n = k - half
            val sinc = if (n == 0) 2 * cutoff else kotlin.math.sin(2 * Math.PI * cutoff * n) / (Math.PI * n)
            val window = 0.54 - 0.46 * kotlin.math.cos(2 * Math.PI * k / (taps - 1)) // Hamming
            sinc * window
        }
        val gain = kernel.sum()
        val out = ShortArray(input.size)
        for (i in input.indices) {
            var acc = 0.0
            for (k in 0 until taps) {
                val j = i + k - half
                if (j in input.indices) acc += input[j] * kernel[k]
            }
            out[i] = (acc / gain).coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
        return out
    }
}
