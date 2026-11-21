package com.roastbattle.app.ai

import com.roastbattle.app.battle.Foul
import com.roastbattle.app.battle.GroupVerdict
import com.roastbattle.app.battle.PlayerResult
import com.roastbattle.app.battle.Scores
import com.roastbattle.app.battle.Side
import com.roastbattle.app.battle.Verdict
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/**
 * Turns the judge's JSON into a [Verdict] and makes it consistent, whatever the model wrote:
 * scores clamped to 0..10, fouled players zeroed, and the winner decided by the totals (so the bars on screen
 * always agree with the winner). Pure Kotlin, unit-tested.
 */
object VerdictParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(raw: String): Verdict? {
        val root = runCatching { json.parseToJsonElement(stripFences(raw)).jsonObject }.getOrNull() ?: return null
        val foul = when (root.str("foul")?.uppercase()) {
            "A" -> Foul.A
            "B" -> Foul.B
            "BOTH" -> Foul.BOTH
            else -> Foul.NONE
        }
        val a = player(root["a"] as? JsonObject, foul.includes(Side.A)) ?: return null
        val b = player(root["b"] as? JsonObject, foul.includes(Side.B)) ?: return null

        val winner = when {
            foul == Foul.BOTH -> null
            foul == Foul.A -> Side.B
            foul == Foul.B -> Side.A
            a.scores.total > b.scores.total -> Side.A
            b.scores.total > a.scores.total -> Side.B
            else -> null
        }

        var bestBy = when (root.str("best_line_by")?.uppercase()) {
            "A" -> Side.A
            "B" -> Side.B
            else -> null
        }
        var bestLine = root.str("best_line").orEmpty().trim()
        // Never show a fouled line as the best line.
        if (bestBy != null && foul.includes(bestBy)) {
            bestBy = null
            bestLine = ""
        }
        if (bestLine.isEmpty()) bestBy = null

        return Verdict(
            winner = winner,
            a = a,
            b = b,
            speech = root.str("speech").orEmpty().trim(),
            bestLine = bestLine,
            bestLineBy = bestBy,
            foul = foul,
            foulReason = if (foul == Foul.NONE) "" else root.str("foul_reason").orEmpty().trim(),
        )
    }

    /**
     * Group verdict for [players] players with ids P1..Pn. Scores clamped, fouled players zeroed. A player the
     * model left out scores 0 with no comment (rather than failing the whole battle); null only if the JSON is
     * unreadable or has no players at all.
     */
    fun parseGroup(raw: String, players: Int): GroupVerdict? {
        val root = runCatching { json.parseToJsonElement(stripFences(raw)).jsonObject }.getOrNull() ?: return null
        fun index(id: String?): Int? {
            val n = id?.trim()?.uppercase()?.removePrefix("P")?.toIntOrNull() ?: return null
            return (n - 1).takeIf { it in 0 until players }
        }
        val fouls = (root["fouls"] as? JsonArray).orEmpty()
            .mapNotNull { index((it as? JsonPrimitive)?.contentOrNull) }
            .toSet()
        val byIndex = HashMap<Int, PlayerResult>()
        for (el in (root["players"] as? JsonArray).orEmpty()) {
            val obj = el as? JsonObject ?: continue
            val i = index(obj.str("player")) ?: continue
            if (i in byIndex) continue
            byIndex[i] = player(obj, i in fouls) ?: continue
        }
        if (byIndex.isEmpty()) return null
        val results = (0 until players).map { byIndex[it] ?: PlayerResult(Scores.ZERO, "") }

        var bestBy = index(root.str("best_line_by"))
        var bestLine = root.str("best_line").orEmpty().trim()
        if (bestBy != null && bestBy in fouls) {
            bestBy = null
            bestLine = ""
        }
        if (bestLine.isEmpty()) bestBy = null
        return GroupVerdict(
            results = results,
            fouls = fouls,
            foulReason = if (fouls.isEmpty()) "" else root.str("foul_reason").orEmpty().trim(),
            bestLine = bestLine,
            bestLineBy = bestBy,
            speech = root.str("speech").orEmpty().trim(),
        )
    }

    private fun player(obj: JsonObject?, fouled: Boolean): PlayerResult? {
        obj ?: return null
        val scores = if (fouled) {
            Scores.ZERO
        } else {
            Scores(obj.score("wit"), obj.score("burn"), obj.score("originality"), obj.score("comeback"))
        }
        return PlayerResult(scores, obj.str("comment").orEmpty().trim())
    }

    private fun JsonObject.score(key: String): Int {
        val p = this[key] as? JsonPrimitive ?: return 0
        val v = p.intOrNull ?: p.doubleOrNull?.let { Math.round(it).toInt() } ?: p.contentOrNull?.trim()?.toIntOrNull() ?: 0
        return v.coerceIn(0, Scores.MAX_EACH)
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** Models sometimes wrap JSON in ```json fences even when asked not to. */
    internal fun stripFences(raw: String): String {
        val t = raw.trim()
        if (!t.startsWith("```")) return t
        return t.removePrefix("```json").removePrefix("```JSON").removePrefix("```").removeSuffix("```").trim()
    }

    /** Reads {"transcript": "...", "heard_speech": true}. Null if nothing usable was heard. */
    fun parseTranscript(raw: String): String? {
        val root = runCatching { json.parseToJsonElement(stripFences(raw)).jsonObject }.getOrNull() ?: return null
        val heard = (root["heard_speech"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: true
        val text = root.str("transcript")?.trim().orEmpty()
        return if (!heard || text.isEmpty()) null else text
    }

    /** Reads {"roast": "..."}. */
    fun parseRoast(raw: String): String? {
        val root = runCatching { json.parseToJsonElement(stripFences(raw)).jsonObject }.getOrNull() ?: return null
        return root["roast"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }
}
