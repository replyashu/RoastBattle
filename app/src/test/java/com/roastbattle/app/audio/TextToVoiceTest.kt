package com.roastbattle.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class TextToVoiceTest {
    private fun wav(samples: ShortArray, rate: Int, channels: Int = 1, extraChunk: Boolean = false, dataSize: Int? = null): ByteArray {
        val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { samples.forEach { putShort(it) } }.array()
        val out = ByteArrayOutputStream()
        fun i32(v: Int) = out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
        fun i16(v: Int) = out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array())
        out.write("RIFF".toByteArray()); i32(36 + data.size); out.write("WAVE".toByteArray())
        if (extraChunk) { out.write("LIST".toByteArray()); i32(3); out.write(byteArrayOf(1, 2, 3, 0)) } // odd size + pad byte
        out.write("fmt ".toByteArray()); i32(16); i16(1); i16(channels); i32(rate); i32(rate * 2 * channels); i16(2 * channels); i16(16)
        out.write("data".toByteArray()); i32(dataSize ?: data.size); out.write(data)
        return out.toByteArray()
    }

    @Test
    fun readsMono16() {
        val s = shortArrayOf(0, 1000, -1000, 32767, -32768)
        val w = WavReader.parse(wav(s, 24000))!!
        assertEquals(24000, w.sampleRate)
        assertTrue(s.contentEquals(w.samples))
    }

    @Test
    fun mixesStereoAndSkipsOtherChunks() {
        val interleaved = shortArrayOf(100, 300, -200, -400)
        val w = WavReader.parse(wav(interleaved, 22050, channels = 2, extraChunk = true))!!
        assertTrue(shortArrayOf(200, -300).contentEquals(w.samples))
    }

    @Test
    fun toleratesStreamingDataSize() {
        // Some engines leave the data size as 0 (or too big) while streaming to a file.
        val s = ShortArray(100) { it.toShort() }
        assertEquals(100, WavReader.parse(wav(s, 16000, dataSize = 0))!!.samples.size)
        assertEquals(100, WavReader.parse(wav(s, 16000, dataSize = Int.MAX_VALUE / 2))!!.samples.size)
    }

    @Test
    fun rejectsNonWav() {
        assertEquals(null, WavReader.parse(ByteArray(0)))
        assertEquals(null, WavReader.parse("hello world, not a wav file".toByteArray()))
    }

    @Test
    fun resamplesTo16k() {
        val tone = ShortArray(24000) { (sin(2 * PI * 440 * it / 24000) * 10000).toInt().toShort() }
        val out = Resampler.linear(tone, 24000, 16000)
        assertEquals(16000, out.size)
        // Still a 440 Hz tone at about the same level.
        val rms = sqrt(out.map { it.toDouble() * it }.average())
        assertTrue("rms $rms", abs(rms - 7071) < 400)
    }

    @Test
    fun lowPassRemovesHissAboveNewNyquist() {
        // 10 kHz can't exist at 16 kHz: it must be filtered, not folded back to 6 kHz.
        val hiss = ShortArray(24000) { (sin(2 * PI * 10000 * it / 24000) * 10000).toInt().toShort() }
        val out = Resampler.linear(hiss, 24000, 16000)
        val rms = sqrt(out.drop(100).dropLast(100).map { it.toDouble() * it }.average())
        assertTrue("alias rms $rms", rms < 1000)
    }
}
