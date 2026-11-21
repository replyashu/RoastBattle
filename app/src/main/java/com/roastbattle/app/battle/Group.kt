package com.roastbattle.app.battle

import com.roastbattle.app.i18n.BattleLanguage

/**
 * Group roasts: 3 to 6 friends. Either on one phone (round robin, everyone roasts the next person each round,
 * the target rotating so you roast someone new), or by invite link (each friend joins on their own phone and
 * roasts someone already in the group). One AI call judges everyone and ranks them.
 */
enum class GroupMode { LOCAL, ONLINE }

/**
 * One roast in a group. [by] and [target] are player indexes; [target] = -1 means "the whole group"
 * (the host's opening roast in an online group).
 */
data class GroupRoast(val by: Int, val target: Int, val text: String, val round: Int)

data class GroupVerdict(
    /** Same order as the players. */
    val results: List<PlayerResult>,
    val fouls: Set<Int>,
    val foulReason: String,
    val bestLine: String,
    val bestLineBy: Int?,
    val speech: String,
) {
    /** Player indexes from best to worst (ties keep player order). */
    val ranking: List<Int> get() = results.indices.sortedByDescending { results[it].scores.total }

    /** Everyone sharing the top score (empty if nobody scored, e.g. everyone fouled). */
    val winners: List<Int>
        get() {
            val top = results.maxOfOrNull { it.scores.total } ?: return emptyList()
            return if (top <= 0) emptyList() else results.indices.filter { results[it].scores.total == top }
        }
}

data class GroupBattle(
    val id: String,
    val mode: GroupMode,
    val language: BattleLanguage,
    val players: List<String>,
    val roasts: List<GroupRoast>,
    val verdict: GroupVerdict? = null,
    /** Online only: who made the group, and each player's anonymous uid (same order as [players]). */
    val hostUid: String? = null,
    val uids: List<String?> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isJudged: Boolean get() = verdict != null

    fun name(i: Int): String = players.getOrNull(i) ?: "?"

    companion object {
        const val MIN_PLAYERS = 3
        const val MAX_PLAYERS = 6
        const val MAX_ROUNDS = 2
    }
}

/** Turn order and targets for a group on one phone. Pure, unit-tested. */
object RoundRobin {
    /** Rounds possible: everyone roasts a different person each round, so at most players - 1. */
    fun maxRounds(players: Int): Int = (players - 1).coerceIn(1, GroupBattle.MAX_ROUNDS)

    /** In round r (from 1), player i roasts the player r seats to their left. */
    fun target(by: Int, round: Int, players: Int): Int = (by + round) % players

    /** The whole running order: round 1 everyone in seat order, then round 2, ... */
    fun turns(players: Int, rounds: Int): List<Pair<Int, Int>> =
        (1..rounds).flatMap { r -> (0 until players).map { it to r } }
}

/** One friend's roast in an online group, as stored in groups/<CODE>/entries/<uid>. */
data class GroupEntry(val uid: String, val name: String, val text: String, val target: String, val at: Long)

/**
 * Group battles <-> plain maps (Firestore and the phone's history). Pure Kotlin, unit-tested; field names and
 * sizes match firestore.rules.
 */
object GroupCodec {
    const val STATUS_OPEN = "open"
    const val STATUS_JUDGED = "judged"
    const val MAX_SPEECH = 600
    const val MAX_LINE = 400
    const val MAX_COMMENT = 300

    fun verdictToMap(v: GroupVerdict): Map<String, Any?> = mapOf(
        "results" to v.results.map {
            mapOf(
                "wit" to it.scores.wit.toLong(),
                "burn" to it.scores.burn.toLong(),
                "originality" to it.scores.originality.toLong(),
                "comeback" to it.scores.comeback.toLong(),
                "comment" to it.comment.take(MAX_COMMENT),
            )
        },
        "fouls" to v.fouls.sorted().map { it.toLong() },
        "foulReason" to v.foulReason.take(MAX_COMMENT),
        "bestLine" to v.bestLine.take(MAX_LINE),
        "bestLineBy" to v.bestLineBy?.toLong(),
        "speech" to v.speech.take(MAX_SPEECH),
    )

    fun verdictFromMap(m: Map<*, *>?): GroupVerdict? {
        m ?: return null
        val results = (m["results"] as? List<*>).orEmpty().map { r ->
            val p = r as? Map<*, *> ?: emptyMap<String, Any?>()
            fun n(k: String) = ((p[k] as? Number)?.toInt() ?: 0).coerceIn(0, Scores.MAX_EACH)
            PlayerResult(Scores(n("wit"), n("burn"), n("originality"), n("comeback")), p["comment"] as? String ?: "")
        }
        if (results.isEmpty()) return null
        return GroupVerdict(
            results = results,
            fouls = (m["fouls"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() }.toSet(),
            foulReason = m["foulReason"] as? String ?: "",
            bestLine = m["bestLine"] as? String ?: "",
            bestLineBy = (m["bestLineBy"] as? Number)?.toInt(),
            speech = m["speech"] as? String ?: "",
        )
    }

    fun roastToMap(r: GroupRoast): Map<String, Any> =
        mapOf("by" to r.by.toLong(), "target" to r.target.toLong(), "text" to r.text, "round" to r.round.toLong())

    fun roastFromMap(m: Map<*, *>): GroupRoast? {
        val by = (m["by"] as? Number)?.toInt() ?: return null
        val text = m["text"] as? String ?: return null
        return GroupRoast(by, (m["target"] as? Number)?.toInt() ?: -1, text, (m["round"] as? Number)?.toInt() ?: 1)
    }

    /** The judged snapshot written to groups/<CODE> (and the whole battle in the phone's history). */
    fun toMap(g: GroupBattle): Map<String, Any?> = mapOf(
        "mode" to g.mode.name,
        "lang" to g.language.code,
        "players" to g.players,
        "uids" to g.uids,
        "hostUid" to g.hostUid,
        "roasts" to g.roasts.map { roastToMap(it) },
        "verdict" to g.verdict?.let { verdictToMap(it) },
        "status" to if (g.verdict != null) STATUS_JUDGED else STATUS_OPEN,
        "created" to g.createdAt,
    )

    fun fromMap(id: String, m: Map<String, Any?>): GroupBattle? {
        val language = BattleLanguage.fromCode(m["lang"] as? String) ?: return null
        val players = (m["players"] as? List<*>).orEmpty().map { it as? String ?: "?" }
        return GroupBattle(
            id = id,
            mode = (m["mode"] as? String)?.let { runCatching { GroupMode.valueOf(it) }.getOrNull() } ?: GroupMode.ONLINE,
            language = language,
            players = players,
            roasts = (m["roasts"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let(::roastFromMap) },
            verdict = verdictFromMap(m["verdict"] as? Map<*, *>),
            hostUid = m["hostUid"] as? String,
            uids = (m["uids"] as? List<*>).orEmpty().map { it as? String },
            createdAt = (m["created"] as? Number)?.toLong() ?: 0L,
        )
    }

    /**
     * Turns an online group's entries into a battle to judge: the first [GroupBattle.MAX_PLAYERS] by join time,
     * one roast each, targets matched by name (-1 = the whole group).
     */
    fun fromEntries(id: String, language: BattleLanguage, hostUid: String?, entries: List<GroupEntry>): GroupBattle {
        val inGroup = joined(entries)
        val names = displayNames(inGroup)
        val roasts = inGroup.mapIndexed { i, e ->
            val target = if (e.target.isBlank()) -1 else names.indexOf(e.target).takeIf { it >= 0 && it != i } ?: -1
            GroupRoast(by = i, target = target, text = e.text, round = 1)
        }
        return GroupBattle(
            id = id,
            mode = GroupMode.ONLINE,
            language = language,
            players = names,
            roasts = roasts,
            hostUid = hostUid,
            uids = inGroup.map { it.uid },
        )
    }

    /** Who's in: the first [GroupBattle.MAX_PLAYERS] entries by join time. */
    fun joined(entries: List<GroupEntry>): List<GroupEntry> = entries.sortedBy { it.at }.take(GroupBattle.MAX_PLAYERS)

    /** Names as shown and judged: two friends both called "Rahul" become "Rahul" and "Rahul 2". */
    fun displayNames(joined: List<GroupEntry>): List<String> {
        val seen = HashMap<String, Int>()
        return joined.map { e ->
            val base = e.name.ifBlank { "?" }
            val n = (seen[base.lowercase()] ?: 0) + 1
            seen[base.lowercase()] = n
            if (n == 1) base else "$base $n"
        }
    }
}
