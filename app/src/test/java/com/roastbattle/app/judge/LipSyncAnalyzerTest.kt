package com.roastbattle.app.judge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class LipSyncAnalyzerTest {
    private val rate = 16_000

    /** Vowel-like signal: glottal pulses through formant resonators (Hz, bandwidth). */
    private fun vowel(formants: List<Pair<Double, Double>>, f0: Double = 130.0, seconds: Double = 0.6): ShortArray {
        val n = (rate * seconds).toInt()
        var x = DoubleArray(n)
        var t = 0.0
        while (t < n) { x[t.toInt()] = 1.0; t += rate / f0 }
        for ((f, bw) in formants) {
            val r = exp(-PI * bw / rate)
            val a1 = -2 * r * cos(2 * PI * f / rate)
            val a2 = r * r
            val y = DoubleArray(n)
            for (i in 0 until n) y[i] = x[i] - a1 * (if (i > 0) y[i - 1] else 0.0) - a2 * (if (i > 1) y[i - 2] else 0.0)
            x = y
        }
        val peak = x.maxOf { abs(it) }
        return ShortArray(n) { (x[it] / peak * 8000).toInt().toShort() }
    }

    /** Most common shape in the middle of a clip (edges are affected by attack/release). */
    private fun dominant(shapes: List<MouthShape>) =
        shapes.subList(shapes.size / 4, shapes.size * 3 / 4).groupingBy { it }.eachCount().maxBy { it.value }.key

    /** Silence, then the vowel, so the loudness normalization has a quiet reference like real speech. */
    private fun withLeadIn(v: ShortArray) = ShortArray(rate / 2) + v

    @Test
    fun silenceKeepsMouthAtRest() {
        val oneSecond = rate / LipSyncAnalyzer.FPS * LipSyncAnalyzer.FPS // exact multiple of the frame length
        val shapes = LipSyncAnalyzer.analyze(ShortArray(oneSecond), rate)
        assertEquals(LipSyncAnalyzer.FPS, shapes.size)
        assertTrue(shapes.all { it == MouthShape.REST })
    }

    @Test
    fun loudToneOpensMouthAfterSilence() {
        val pcm = ShortArray(rate) { i ->
            if (i < rate / 2) 0.toShort() else (sin(2 * PI * 220 * i / rate) * 12_000).toInt().toShort()
        }
        val shapes = LipSyncAnalyzer.analyze(pcm, rate)
        assertEquals(MouthShape.REST, shapes.first())
        assertTrue(shapes.takeLast(5).none { it == MouthShape.REST })
    }

    private fun assertVowel(expected: MouthShape, formants: List<Pair<Double, Double>>) {
        val shapes = LipSyncAnalyzer.analyze(withLeadIn(vowel(formants)), rate)
        val voiced = shapes.drop(shapes.size / 2) // the vowel half
        assertEquals(expected, dominant(voiced))
    }

    @Test fun aaIsWide() = assertVowel(MouthShape.WIDE, listOf(750.0 to 90.0, 1150.0 to 100.0, 2500.0 to 150.0))
    @Test fun ehIsOpen() = assertVowel(MouthShape.OPEN, listOf(550.0 to 90.0, 1800.0 to 100.0, 2550.0 to 150.0))
    @Test fun eeShowsTeeth() = assertVowel(MouthShape.TEETH, listOf(290.0 to 80.0, 2250.0 to 100.0, 2900.0 to 150.0))
    @Test fun ooIsPuckered() = assertVowel(MouthShape.PUCKER, listOf(320.0 to 80.0, 870.0 to 90.0, 2250.0 to 150.0))
    @Test fun awIsRound() = assertVowel(MouthShape.ROUND, listOf(570.0 to 90.0, 850.0 to 90.0, 2400.0 to 150.0))

    @Test
    fun hissIsNotAVowelShape() {
        var seed = 1L
        val noise = ShortArray(rate / 2) {
            seed = seed * 6364136223846793005L + 1442695040888963407L
            ((seed shr 33).toInt() % 6000).toShort()
        }
        val shapes = LipSyncAnalyzer.analyze(ShortArray(rate / 2) + noise, rate)
        val d = dominant(shapes.drop(shapes.size / 2))
        assertTrue("got $d", d == MouthShape.TEETH || d == MouthShape.FV)
    }
}
