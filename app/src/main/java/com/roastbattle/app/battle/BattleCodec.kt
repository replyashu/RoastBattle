package com.roastbattle.app.battle

import com.roastbattle.app.i18n.BattleLanguage
import kotlin.random.Random

/**
 * Battle <-> plain maps, the shape stored in Firestore (and on the phone for local battles).
 * Pure Kotlin so the round trip and the shape firestore.rules expects are unit-tested.
 */
object BattleCodec {
    /** Readable codes: no 0/O, 1/I/L, so people can type them from a message. */
    private const val CODE_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val CODE_LENGTH = 6

    fun newCode(random: Random = Random.Default): String =
        (1..CODE_LENGTH).map { CODE_CHARS[random.nextInt(CODE_CHARS.length)] }.joinToString("")

    /** Normalizes what someone typed ("ab c-12x" -> "ABC12X"); null if it can't be a code. */
    fun parseCode(input: String): String? {
        val code = input.uppercase().filter { it.isLetterOrDigit() }
        return code.takeIf { it.length == CODE_LENGTH && it.all { c -> c in CODE_CHARS } }
    }

    fun roastToMap(r: Roast): Map<String, Any> = mapOf("side" to r.side.name, "text" to r.text, "round" to r.round.toLong())

    fun roastFromMap(m: Map<*, *>): Roast? {
        val side = runCatching { Side.valueOf(m["side"] as String) }.getOrNull() ?: return null
        val text = m["text"] as? String ?: return null
        val round = (m["round"] as? Number)?.toInt() ?: 1
        return Roast(side, text, round)
    }

    /** Text is capped to the sizes firestore.rules allows, so a chatty model can't make the write fail. */
    fun verdictToMap(v: Verdict): Map<String, Any?> = mapOf(
        "winner" to v.winner?.name,
        "a" to playerToMap(v.a),
        "b" to playerToMap(v.b),
        "speech" to v.speech.take(600),
        "bestLine" to v.bestLine.take(400),
        "bestLineBy" to v.bestLineBy?.name,
        "foul" to v.foul.name,
        "foulReason" to v.foulReason.take(300),
    )

    fun verdictFromMap(m: Map<*, *>?): Verdict? {
        m ?: return null
        val a = playerFromMap(m["a"] as? Map<*, *>) ?: return null
        val b = playerFromMap(m["b"] as? Map<*, *>) ?: return null
        return Verdict(
            winner = (m["winner"] as? String)?.let { runCatching { Side.valueOf(it) }.getOrNull() },
            a = a,
            b = b,
            speech = m["speech"] as? String ?: "",
            bestLine = m["bestLine"] as? String ?: "",
            bestLineBy = (m["bestLineBy"] as? String)?.let { runCatching { Side.valueOf(it) }.getOrNull() },
            foul = (m["foul"] as? String)?.let { runCatching { Foul.valueOf(it) }.getOrNull() } ?: Foul.NONE,
            foulReason = m["foulReason"] as? String ?: "",
        )
    }

    /**
     * 1.4.0 verdict extras (titles, reactions, crowd bonus, appeal). Kept on the phone only ("verdictX"), because
     * firestore.rules allows exactly the fields of [verdictToMap] in a challenge.
     */
    fun verdictExtrasToMap(v: Verdict): Map<String, Any?> = mapOf(
        "titleA" to v.titleA,
        "titleB" to v.titleB,
        "reactions" to v.reactions.map { mapOf("side" to it.side.name, "round" to it.round.toLong(), "label" to it.label) },
        "crowdBonus" to v.crowdBonus.toLong(),
        "tieBreak" to v.tieBreak,
        "appeal" to v.appeal?.name,
    )

    fun withExtras(v: Verdict, m: Map<*, *>?): Verdict {
        m ?: return v
        return v.copy(
            titleA = m["titleA"] as? String ?: "",
            titleB = m["titleB"] as? String ?: "",
            reactions = (m["reactions"] as? List<*>).orEmpty().mapNotNull { r ->
                val rm = r as? Map<*, *> ?: return@mapNotNull null
                val side = (rm["side"] as? String)?.let { runCatching { Side.valueOf(it) }.getOrNull() } ?: return@mapNotNull null
                val label = rm["label"] as? String ?: return@mapNotNull null
                Reaction(side, (rm["round"] as? Number)?.toInt() ?: 1, label)
            },
            crowdBonus = (m["crowdBonus"] as? Number)?.toInt() ?: 0,
            tieBreak = m["tieBreak"] as? Boolean ?: false,
            appeal = (m["appeal"] as? String)?.let { runCatching { Appeal.valueOf(it) }.getOrNull() },
        )
    }

    private fun playerToMap(p: PlayerResult): Map<String, Any> = mapOf(
        "wit" to p.scores.wit.toLong(),
        "burn" to p.scores.burn.toLong(),
        "originality" to p.scores.originality.toLong(),
        "comeback" to p.scores.comeback.toLong(),
        "comment" to p.comment.take(300),
    )

    private fun playerFromMap(m: Map<*, *>?): PlayerResult? {
        m ?: return null
        fun n(k: String) = ((m[k] as? Number)?.toInt() ?: 0).coerceIn(0, Scores.MAX_EACH)
        return PlayerResult(Scores(n("wit"), n("burn"), n("originality"), n("comeback")), m["comment"] as? String ?: "")
    }

    /** Fields of a battle document (createdAt/judgedAt server timestamps are added by the repository). */
    fun toMap(b: Battle): Map<String, Any?> = mapOf(
        "mode" to b.mode.name,
        "lang" to b.language.code,
        "nameA" to b.nameA,
        "nameB" to b.nameB,
        "uidA" to b.uidA,
        "uidB" to b.uidB,
        "roasts" to b.roasts.map { roastToMap(it) },
        "verdict" to b.verdict?.let { verdictToMap(it) },
        "status" to if (b.verdict != null) STATUS_JUDGED else STATUS_OPEN,
        "created" to b.createdAt,
    )

    fun fromMap(id: String, m: Map<String, Any?>): Battle? {
        val language = BattleLanguage.fromCode(m["lang"] as? String) ?: return null
        val roasts = (m["roasts"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let(::roastFromMap) }
        if (roasts.isEmpty()) return null
        return Battle(
            id = id,
            mode = (m["mode"] as? String)?.let { runCatching { Mode.valueOf(it) }.getOrNull() } ?: Mode.CHALLENGE,
            language = language,
            nameA = m["nameA"] as? String ?: "?",
            nameB = m["nameB"] as? String ?: "",
            roasts = roasts,
            verdict = verdictFromMap(m["verdict"] as? Map<*, *>)?.let { withExtras(it, m["verdictX"] as? Map<*, *>) },
            theme = m["theme"] as? String,
            uidA = m["uidA"] as? String,
            uidB = m["uidB"] as? String,
            createdAt = (m["created"] as? Number)?.toLong() ?: 0L,
        )
    }

    const val STATUS_OPEN = "open"
    const val STATUS_JUDGED = "judged"
}
