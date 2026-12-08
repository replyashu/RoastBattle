package com.roastbattle.app.ai

import com.roastbattle.app.battle.Foul
import com.roastbattle.app.battle.GroupVerdict
import com.roastbattle.app.battle.PlayerResult
import com.roastbattle.app.battle.Reaction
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

    /**
     * @param crowdBonus points added to side B (the human vs Roastbot) before the winner is decided; ignored if B fouled
     * @param favour on equal totals this side wins (the human vs Roastbot); otherwise the best line, then wit, decides
     */
    fun parse(raw: String, crowdBonus: Int = 0, favour: Side? = null): Verdict? {
        val root = runCatching { json.parseToJsonElement(stripFences(raw)).jsonObject }.getOrNull() ?: return null
        val foul = when (root.str("foul")?.uppercase()) {
            "A" -> Foul.A
            "B" -> Foul.B
            "BOTH" -> Foul.BOTH
            else -> Foul.NONE
        }
        val a = player(root["a"] as? JsonObject, foul.includes(Side.A)) ?: return null
        val b = player(root["b"] as? JsonObject, foul.includes(Side.B)) ?: return null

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

        // The crowd only cheers a real attempt: nothing for a fouled or blank (all-zero) human.
        val bonus = if (foul.includes(Side.B) || b.scores.total == 0) 0 else crowdBonus.coerceAtLeast(0)
        val totalA = a.scores.total
        val totalB = b.scores.total + bonus
        var tieBreak = false
        val winner = when {
            foul == Foul.BOTH -> null
            foul == Foul.A -> Side.B
            foul == Foul.B -> Side.A
            totalA > totalB -> Side.A
            totalB > totalA -> Side.B
            // Dead heat: nobody likes a draw. Favoured side, then the best line, then the sharper wit.
            else -> (favour ?: bestBy ?: when {
                a.scores.wit > b.scores.wit -> Side.A
                b.scores.wit > a.scores.wit -> Side.B
                else -> null
            }).also { tieBreak = it != null }
        }

        val reactions = (root["reactions"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val side = when (o.str("player")?.trim()?.uppercase()) {
                "A" -> Side.A
                "B" -> Side.B
                else -> return@mapNotNull null
            }
            val round = (o["round"] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() } ?: return@mapNotNull null
            val label = o.str("reaction")?.trim()?.take(MAX_REACTION).orEmpty()
            // A fouled player's roasts are hidden, so no reaction for them either.
            if (label.isEmpty() || foul.includes(side)) null else Reaction(side, round, label)
        }.distinctBy { it.side to it.round }

        return Verdict(
            winner = winner,
            a = a,
            b = b,
            speech = root.str("speech").orEmpty().trim(),
            bestLine = bestLine,
            bestLineBy = bestBy,
            foul = foul,
            foulReason = if (foul == Foul.NONE) "" else root.str("foul_reason").orEmpty().trim(),
            titleA = if (foul.includes(Side.A)) "" else (root["a"] as? JsonObject)?.str("title")?.trim()?.take(MAX_TITLE).orEmpty(),
            titleB = if (foul.includes(Side.B)) "" else (root["b"] as? JsonObject)?.str("title")?.trim()?.take(MAX_TITLE).orEmpty(),
            reactions = reactions,
            crowdBonus = bonus,
            tieBreak = tieBreak,
        )
    }

    const val MAX_TITLE = 40
    const val MAX_REACTION = 40

    /** Reads {"ideas": ["...", ...]}: up to 3 short roast angles. */
    fun parseIdeas(raw: String): List<String>? {
        val root = runCatching { json.parseToJsonElement(stripFences(raw)).jsonObject }.getOrNull() ?: return null
        return (root["ideas"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.take(140) }
            .filter { it.isNotEmpty() }
            .take(3)
            .takeIf { it.isNotEmpty() }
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
