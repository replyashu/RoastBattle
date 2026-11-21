package com.roastbattle.app.judge

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.roastbattle.app.audio.PcmPlayer
import com.roastbattle.app.audio.TextToVoice
import com.roastbattle.app.i18n.BattleLanguage
import com.roastbattle.app.telemetry.Telemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Judge Tadka's voice: the phone's text-to-speech says the line, and the mouth follows the audio with the
 * same 9-shape lip-sync as TalkSticker. If the phone has no voice for the language, he stays silent and the
 * text is still on screen.
 */
class JudgeVoice(context: Context) {
    private val tts = TextToVoice(context)
    private val player = PcmPlayer()

    var mouth by mutableStateOf(MouthShape.REST)
        private set
    var speaking by mutableStateOf(false)
        private set

    private val lock = Mutex()

    /**
     * Says [text]; returns when finished, or false straight away if there's no usable voice or he's already
     * talking. Never throws (a failing audio device just means a silent judge).
     */
    suspend fun say(text: String, language: BattleLanguage): Boolean {
        if (!lock.tryLock()) return false
        return try {
            sayLocked(text, language)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Telemetry.recordError(e)
            false
        } finally {
            lock.unlock()
        }
    }

    private suspend fun sayLocked(text: String, language: BattleLanguage): Boolean {
        if (text.isBlank() || !tts.connect()) return false
        val locale = Locale.forLanguageTag(language.ttsTag)
        val usable = when (tts.status(locale)) {
            TextToVoice.Status.READY -> locale
            // No voice for this language on the phone: Indian English reads Latin-script text fine.
            else -> Locale.forLanguageTag("en-IN").takeIf { language == BattleLanguage.HINGLISH || language == BattleLanguage.ENGLISH }
        } ?: return false
        val pcm = tts.synthesize(text, usable) ?: return false
        val frames = LipSyncAnalyzer.analyze(pcm, TextToVoice.SAMPLE_RATE)
        speaking = true
        try {
            player.play(pcm, TextToVoice.SAMPLE_RATE)
            // Guard: if the audio track stalls, stop after the clip's length plus 2 s.
            withTimeoutOrNull(pcm.size * 1000L / TextToVoice.SAMPLE_RATE + 2000) {
                while (!player.isFinished()) {
                    withFrameNanos { }
                    val frame = player.positionSamples().toLong() * LipSyncAnalyzer.FPS / TextToVoice.SAMPLE_RATE
                    mouth = frames.getOrElse(frame.toInt()) { MouthShape.REST }
                }
            }
        } finally {
            player.release()
            mouth = MouthShape.REST
            speaking = false
        }
        return true
    }

    fun stop() {
        player.release()
        mouth = MouthShape.REST
        speaking = false
    }

    fun release() {
        stop()
        tts.release()
    }
}
