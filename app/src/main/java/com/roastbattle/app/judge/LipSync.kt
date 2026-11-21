package com.roastbattle.app.judge

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The 9 mouth shapes used by Rhubarb Lip Sync (Preston Blair set). Letters in brackets are Rhubarb's names.
 */
enum class MouthShape {
    REST,   // [X] idle, lips together in a slight smile
    CLOSED, // [A] M, B, P: lips pressed shut
    TEETH,  // [B] most consonants (K, S, T) and "ee": slightly open, teeth together
    OPEN,   // [C] "e" as in "bed", "a" as in "cat"
    WIDE,   // [D] "aa" as in "father": wide open
    ROUND,  // [E] "o" as in "off", "er": slightly rounded
    PUCKER, // [F] "oo", "w": puckered lips
    FV,     // [G] F, V: upper teeth on lower lip
    TONGUE, // [H] L: open with the tongue raised
}

/**
 * Lip-sync without a speech recognizer: every 1/30 s it looks at loudness, zero-crossing rate
 * (hiss vs. voice) and the first two formants (estimated with LPC). Formants tell vowels apart the
 * same way in every language, so this works for Hindi, Bengali, Telugu etc. without language models.
 */
object LipSyncAnalyzer {
    const val FPS = 30

    private const val SILENCE = 0.08f
    private const val FRICATIVE_ZCR = 0.25f

    fun analyze(pcm: ShortArray, sampleRate: Int): List<MouthShape> {
        val frameLen = sampleRate / FPS
        if (pcm.isEmpty() || frameLen == 0) return emptyList()
        val frameCount = (pcm.size + frameLen - 1) / frameLen

        val rms = FloatArray(frameCount)
        val zcr = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            val start = f * frameLen
            val end = minOf(start + frameLen, pcm.size)
            var sum = 0.0
            var crossings = 0
            for (i in start until end) {
                val s = pcm[i].toDouble()
                sum += s * s
                if (i > start && (pcm[i] >= 0) != (pcm[i - 1] >= 0)) crossings++
            }
            val n = (end - start).coerceAtLeast(1)
            rms[f] = sqrt(sum / n).toFloat()
            zcr[f] = crossings.toFloat() / n
        }

        val sorted = rms.sorted()
        val floor = sorted[(frameCount * 0.10).toInt().coerceAtMost(frameCount - 1)]
        val peak = maxOf(sorted[(frameCount * 0.95).toInt().coerceAtMost(frameCount - 1)], floor + 400f)
        val raw = FloatArray(frameCount) { ((rms[it] - floor) / (peak - floor)).coerceIn(0f, 1f) }

        // Fast attack, slower release: mouths open quickly and close a bit more gently.
        val level = FloatArray(frameCount)
        var smoothed = 0f
        for (f in 0 until frameCount) {
            val k = if (raw[f] > smoothed) 0.7f else 0.35f
            smoothed += (raw[f] - smoothed) * k
            level[f] = smoothed
        }

        val window = sampleRate * 32 / 1000
        val shapes = MutableList(frameCount) { f ->
            when {
                level[f] < SILENCE -> MouthShape.REST
                zcr[f] > FRICATIVE_ZCR -> if (level[f] < 0.3f) MouthShape.FV else MouthShape.TEETH
                else -> {
                    val center = f * frameLen + frameLen / 2
                    val formants = estimateFormants(pcm, center - window / 2, window, sampleRate)
                    formants?.let { vowelShape(it.first, it.second) } ?: shapeForLevel(level[f])
                }
            }
        }

        // A sharp dip between two loud frames is a lip closure (m, b, p): show it even for one frame.
        for (f in 1 until frameCount - 1) {
            val around = minOf(raw[f - 1], raw[f + 1])
            if (around > 0.3f && raw[f] < around * 0.5f) shapes[f] = MouthShape.CLOSED
        }
        removeSingleFrameFlicker(shapes)
        return shapes
    }

    /** Live mapping used while recording, from the recorder's 0..1 input level. */
    fun shapeForLevel(level: Float): MouthShape = when {
        level < 0.12f -> MouthShape.REST
        level < 0.3f -> MouthShape.TEETH
        level < 0.55f -> MouthShape.OPEN
        else -> MouthShape.WIDE
    }

    /** Maps the first two formants (Hz) to a mouth shape, following Rhubarb's phoneme groups. */
    internal fun vowelShape(f1: Float, f2: Float?): MouthShape = when {
        f1 >= 720f -> MouthShape.WIDE                                   // aa
        f2 == null -> if (f1 < 450f) MouthShape.TEETH else MouthShape.OPEN
        f2 < 1050f -> if (f1 < 500f) MouthShape.PUCKER else MouthShape.ROUND // oo / o
        f1 < 400f && f2 < 1500f -> MouthShape.TONGUE                    // l
        f2 < 1500f -> MouthShape.ROUND                                  // er, uh
        f1 < 450f && f2 >= 2000f -> MouthShape.TEETH                    // ee
        else -> MouthShape.OPEN                                         // e, a
    }

    /**
     * First two formants of the window via LPC (order 14, autocorrelation + Levinson-Durbin),
     * read off as peaks of the LPC envelope. Returns null if the frame is too short or unstable.
     */
    internal fun estimateFormants(pcm: ShortArray, start: Int, len: Int, sampleRate: Int): Pair<Float, Float?>? {
        val from = start.coerceAtLeast(0)
        val to = (start + len).coerceAtMost(pcm.size)
        val n = to - from
        if (n < 64) return null
        val order = 14

        // Pre-emphasis + Hamming window.
        val x = DoubleArray(n)
        for (i in 0 until n) {
            val cur = pcm[from + i].toDouble()
            val prev = if (i > 0) pcm[from + i - 1].toDouble() else cur
            x[i] = (cur - 0.95 * prev) * (0.54 - 0.46 * cos(2 * PI * i / (n - 1)))
        }

        val r = DoubleArray(order + 1)
        for (k in 0..order) {
            var s = 0.0
            for (i in 0 until n - k) s += x[i] * x[i + k]
            r[k] = s
        }
        if (r[0] <= 0.0) return null
        r[0] *= 1.0001 // tiny white-noise floor for numerical stability

        val a = DoubleArray(order + 1)
        a[0] = 1.0
        var err = r[0]
        for (i in 1..order) {
            var acc = r[i]
            for (j in 1 until i) acc += a[j] * r[i - j]
            val k = -acc / err
            val prevA = a.copyOf()
            for (j in 1 until i) a[j] = prevA[j] + k * prevA[i - j]
            a[i] = k
            err *= (1 - k * k)
            if (err <= 0) return null
        }

        // Envelope peaks between 100 Hz and 4 kHz in 25 Hz steps.
        val steps = ((4000 - 100) / 25)
        val env = DoubleArray(steps) { idx ->
            val w = 2 * PI * (100 + idx * 25) / sampleRate
            var re = 0.0
            var im = 0.0
            for (k in 0..order) {
                re += a[k] * cos(w * k)
                im -= a[k] * sin(w * k)
            }
            -20 * log10(hypot(re, im) + 1e-12)
        }
        var f1: Float? = null
        var f2: Float? = null
        for (idx in 1 until steps - 1) {
            if (env[idx] > env[idx - 1] && env[idx] >= env[idx + 1]) {
                val hz = 100f + idx * 25f
                if (f1 == null) {
                    if (hz in 200f..1100f) f1 = hz
                } else if (hz > f1 + 150f && hz <= 3000f) {
                    f2 = hz
                    break
                }
            }
        }
        return f1?.let { it to f2 }
    }

    /** A pose held for only one frame (33 ms) looks like jitter; replace it with the previous pose. */
    private fun removeSingleFrameFlicker(shapes: MutableList<MouthShape>) {
        for (i in 1 until shapes.size - 1) {
            if (shapes[i] == MouthShape.CLOSED) continue // closures are meant to be brief
            if (shapes[i] != shapes[i - 1] && shapes[i] != shapes[i + 1]) shapes[i] = shapes[i - 1]
        }
    }
}
