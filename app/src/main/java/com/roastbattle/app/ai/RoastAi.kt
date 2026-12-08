package com.roastbattle.app.ai

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.GroupBattle
import com.roastbattle.app.battle.GroupVerdict
import com.roastbattle.app.battle.Mode
import com.roastbattle.app.battle.RoastbotLevel
import com.roastbattle.app.battle.Verdict
import com.roastbattle.app.i18n.BattleLanguage
import com.roastbattle.app.telemetry.Telemetry
import java.time.LocalDate

/** Outcome of an AI call, for one clear message in the UI. */
sealed interface AiResult<out T> {
    data class Ok<T>(val value: T) : AiResult<T>

    /** Gemini's safety filter refused: treat as "crossed the line". */
    data object Blocked : AiResult<Nothing>

    /** This phone used today's free AI calls. */
    data object DailyLimit : AiResult<Nothing>

    /** Nothing usable came back (no speech heard, unreadable answer). */
    data object Empty : AiResult<Nothing>

    /** Network, quota or server problem: try again. */
    data class Failed(val error: Throwable?) : AiResult<Nothing>
}

/**
 * The AI judge, transcriber and Roastbot: Gemini through Firebase AI Logic, called straight from the app.
 * No API key ships in the app: Firebase holds it, and App Check (Play Integrity) keeps other apps out.
 * When usage grows, move these calls behind a Cloud Function (see SETUP.md).
 */
object RoastAi {
    private const val TAG = "RoastAi"

    /**
     * Gemini model. Flash-Lite is the cheapest and runs on Firebase's free Spark plan; switch to a Flash model
     * for sharper humour once billing is on. Model list: firebase.google.com/docs/ai-logic/models
     */
    const val MODEL = "gemini-3.5-flash-lite"

    private val ai by lazy {
        // Standard (cached) App Check tokens: limited-use tokens add a Play Integrity check to every call,
        // which costs latency and quota. Switch to true if you see replayed requests in the console.
        Firebase.ai(backend = GenerativeBackend.googleAI(), useLimitedUseAppCheckTokens = false)
    }

    // Roasting is harassment by design, so that filter only stops the worst; hate and the rest stay strict.
    private val safety = listOf(
        SafetySetting(HarmCategory.HARASSMENT, HarmBlockThreshold.ONLY_HIGH),
        SafetySetting(HarmCategory.HATE_SPEECH, HarmBlockThreshold.MEDIUM_AND_ABOVE),
        SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, HarmBlockThreshold.MEDIUM_AND_ABOVE),
        SafetySetting(HarmCategory.DANGEROUS_CONTENT, HarmBlockThreshold.MEDIUM_AND_ABOVE),
    )

    // "reason" comes first: the judge explains, then scores to match (more accurate verdicts, 1.4.0).
    private val playerSchema = Schema.obj(
        mapOf(
            "reason" to Schema.string(),
            "wit" to Schema.integer(),
            "burn" to Schema.integer(),
            "originality" to Schema.integer(),
            "comeback" to Schema.integer(),
            "comment" to Schema.string(),
            "title" to Schema.string(),
        ),
    )

    private val reactionSchema = Schema.obj(
        mapOf(
            "player" to Schema.enumeration(listOf("A", "B")),
            "round" to Schema.integer(),
            "reaction" to Schema.string(),
        ),
    )

    private val verdictSchema = Schema.obj(
        mapOf(
            "a" to playerSchema,
            "b" to playerSchema,
            "foul" to Schema.enumeration(listOf("NONE", "A", "B", "BOTH")),
            "foul_reason" to Schema.string(),
            "best_line" to Schema.string(),
            "best_line_by" to Schema.enumeration(listOf("A", "B", "NONE")),
            "reactions" to Schema.array(reactionSchema),
            "speech" to Schema.string(),
        ),
    )

    private val ideasSchema = Schema.obj(mapOf("ideas" to Schema.array(Schema.string())))

    private val groupPlayerSchema = Schema.obj(
        mapOf(
            "player" to Schema.string(),
            "wit" to Schema.integer(),
            "burn" to Schema.integer(),
            "originality" to Schema.integer(),
            "comeback" to Schema.integer(),
            "comment" to Schema.string(),
        ),
    )

    private val groupVerdictSchema = Schema.obj(
        mapOf(
            "players" to Schema.array(groupPlayerSchema),
            "fouls" to Schema.array(Schema.string()),
            "foul_reason" to Schema.string(),
            "best_line" to Schema.string(),
            "best_line_by" to Schema.string(),
            "speech" to Schema.string(),
        ),
    )

    private val transcriptSchema = Schema.obj(
        mapOf("transcript" to Schema.string(), "heard_speech" to Schema.boolean()),
    )

    private val roastSchema = Schema.obj(mapOf("roast" to Schema.string()))

    /**
     * Points the crowd adds to the human against Roastbot (1.4.0). The judge alone kept giving Roastbot's polished
     * lines the win; this makes close battles go to the human, more so on easier levels. Shown on the verdict.
     */
    fun crowdBonus(level: RoastbotLevel): Int = when (level) {
        RoastbotLevel.EASY -> 10
        RoastbotLevel.NORMAL -> 6
        RoastbotLevel.SAVAGE -> 2
    }

    /**
     * Judges a battle (any mode). [appeal]: re-judge by Judge Masala for [appeal]'s side, after the loser
     * watched an ad; the result is marked GRANTED if the winner changed, else DENIED.
     */
    suspend fun judge(context: Context, battle: Battle, appeal: com.roastbattle.app.battle.Side? = null): AiResult<Verdict> = call(context, if (appeal == null) "judge" else "appeal") {
        val vsAiLevel = if (battle.mode == Mode.VS_AI) battle.aiLevel ?: RoastbotLevel.NORMAL else null
        val first = battle.verdict
        val appealInfo = appeal?.let { Prompts.AppealInfo(battle.name(it), first?.winner?.let { w -> battle.name(w) }) }
        val model = ai.generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = verdictSchema
                // Gemini 3 models work best at their default temperature (1.0); lower values can loop.
            },
            safetySettings = safety,
            systemInstruction = content {
                text(Prompts.judgeSystem(battle.language, vsAiLevel, com.roastbattle.app.season.Season.current(), appealInfo))
            },
        )
        val text = model.generateContent(Prompts.judgeUser(battle.copy(verdict = null))).text
        val bonus = vsAiLevel?.let { crowdBonus(it) } ?: 0
        val favour = if (vsAiLevel != null) com.roastbattle.app.battle.Side.B else null
        text?.let { VerdictParser.parse(it, bonus, favour) }?.let { v ->
            if (appeal == null) v else v.copy(appeal = if (v.winner != first?.winner) com.roastbattle.app.battle.Appeal.GRANTED else com.roastbattle.app.battle.Appeal.DENIED)
        }
    }

    /** Three quick roast angles for a stuck player (1.4.0). */
    suspend fun ideas(
        context: Context,
        language: BattleLanguage,
        opponent: String,
        about: String,
        theirLastRoast: String?,
        theme: String?,
    ): AiResult<List<String>> = call(context, "ideas") {
        val model = ai.generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = ideasSchema
            },
            safetySettings = safety,
            systemInstruction = content { text(Prompts.ideasSystem(language)) },
        )
        model.generateContent(Prompts.ideasUser(opponent, about, theirLastRoast, theme)).text?.let { VerdictParser.parseIdeas(it) }
    }

    /** Judges a group roast (3 to 6 players) in one call and ranks everyone. */
    suspend fun judgeGroup(context: Context, group: GroupBattle): AiResult<GroupVerdict> = call(context, "judge_group") {
        val model = ai.generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = groupVerdictSchema
            },
            safetySettings = safety,
            systemInstruction = content { text(Prompts.groupJudgeSystem(group.language, com.roastbattle.app.season.Season.current())) },
        )
        val text = model.generateContent(Prompts.groupJudgeUser(group)).text
        text?.let { VerdictParser.parseGroup(it, group.players.size) }
    }

    /** Speech-to-text for a recorded roast (m4a/AAC from [com.roastbattle.app.audio.RoastRecorder]). */
    suspend fun transcribe(context: Context, audio: ByteArray, mimeType: String, language: BattleLanguage): AiResult<String> =
        call(context, "transcribe") {
            val model = ai.generativeModel(
                modelName = MODEL,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = transcriptSchema
                },
                safetySettings = safety,
            )
            val prompt = content {
                inlineData(audio, mimeType)
                text(Prompts.transcribe(language))
            }
            model.generateContent(prompt).text?.let { VerdictParser.parseTranscript(it) }
        }

    /** Roastbot's next roast at the player. */
    suspend fun aiRoast(
        context: Context,
        language: BattleLanguage,
        name: String,
        about: String,
        theirLastRoast: String?,
        round: Int,
        level: RoastbotLevel = RoastbotLevel.NORMAL,
        theme: String? = null,
    ): AiResult<String> = call(context, "ai_roast") {
        val model = ai.generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = roastSchema
            },
            safetySettings = safety,
            systemInstruction = content { text(Prompts.roasterSystem(language, level, com.roastbattle.app.season.Season.current())) },
        )
        model.generateContent(Prompts.roasterUser(name, about, theirLastRoast, round, theme)).text?.let { VerdictParser.parseRoast(it) }
    }

    private suspend fun <T> call(context: Context, kind: String, block: suspend () -> T?): AiResult<T> {
        if (!DailyUsage.tryUse(context)) {
            Telemetry.event("ai_daily_limit", "kind" to kind)
            return AiResult.DailyLimit
        }
        return try {
            val value = block()
            if (value == null) AiResult.Empty else AiResult.Ok(value)
        } catch (e: PromptBlockedException) {
            Telemetry.event("ai_blocked", "kind" to kind)
            AiResult.Blocked
        } catch (e: ResponseStoppedException) {
            Telemetry.event("ai_blocked", "kind" to kind)
            AiResult.Blocked
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI $kind failed", e)
            Telemetry.recordError(e)
            AiResult.Failed(e)
        }
    }
}

/**
 * A soft daily cap per phone, so one person can't burn the free quota. The hard limit is Firebase AI Logic's
 * per-user rate limit in the console.
 */
object DailyUsage {
    /** AI calls (roasts, transcriptions, verdicts) per phone per day; a battle uses 1 to 6. */
    const val FREE_CALLS_PER_DAY = 100
    const val PRO_CALLS_PER_DAY = 300
    private const val PREFS = "roastbattle"

    @Synchronized
    fun tryUse(context: Context, today: LocalDate = LocalDate.now()): Boolean {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val day = today.toEpochDay()
        val used = if (p.getLong("ai_day", -1) == day) p.getInt("ai_used", 0) else 0
        val limit = if (com.roastbattle.app.premium.Pro.isPro) PRO_CALLS_PER_DAY else FREE_CALLS_PER_DAY
        if (used >= limit) return false
        p.edit().putLong("ai_day", day).putInt("ai_used", used + 1).apply()
        return true
    }
}
