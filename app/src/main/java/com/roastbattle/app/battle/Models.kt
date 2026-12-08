package com.roastbattle.app.battle

import com.roastbattle.app.i18n.BattleLanguage

/** The two corners of a battle. A always roasts first. */
enum class Side { A, B;

    val other: Side get() = if (this == A) B else A
}

enum class Mode { CHALLENGE, PASS_PHONE, VS_AI }

/**
 * How hard Roastbot plays. The judge is also told how strictly to treat Roastbot, so humans win a fair share:
 * EASY = Roastbot plays corny and the judge favours the human; NORMAL = close calls go to the human;
 * SAVAGE = both judged the same.
 */
enum class RoastbotLevel {
    EASY, NORMAL, SAVAGE;

    val easier: RoastbotLevel get() = if (this == SAVAGE) NORMAL else EASY

    companion object {
        /** After this many losses in a row against Roastbot, it goes one level easier until the player wins. */
        const val EASE_AFTER_LOSSES = 2

        fun fromName(name: String?): RoastbotLevel = entries.firstOrNull { it.name == name } ?: NORMAL

        /** The level actually played: the chosen one, one step easier while the player is on a losing streak. */
        fun effective(chosen: RoastbotLevel, lossStreak: Int): RoastbotLevel =
            if (lossStreak >= EASE_AFTER_LOSSES) chosen.easier else chosen
    }
}

/** One roast. [round] starts at 1. */
data class Roast(val side: Side, val text: String, val round: Int)

/** Judge scores, each 0..10. */
data class Scores(val wit: Int, val burn: Int, val originality: Int, val comeback: Int) {
    val total: Int get() = wit + burn + originality + comeback

    companion object {
        val ZERO = Scores(0, 0, 0, 0)
        const val MAX_EACH = 10
        const val MAX_TOTAL = 4 * MAX_EACH
    }
}

data class PlayerResult(val scores: Scores, val comment: String)

/** The judge's one-line reaction to a single roast ("🔥 Burnt!"), shown under it on the verdict (1.4.0). */
data class Reaction(val side: Side, val round: Int, val label: String)

/** What a second judge (Judge Masala) decided when the loser appealed (1.4.0). */
enum class Appeal { GRANTED, DENIED }

/** Who broke the rules (a roast about religion, caste, bodies, etc.). */
enum class Foul { NONE, A, B, BOTH;

    fun includes(side: Side): Boolean = this == BOTH || name == side.name
}

/**
 * The judge's decision.
 * @param winner null = tie (or both fouled)
 * @param speech what the judge says out loud, in the battle language
 * @param bestLine the funniest line of the battle (never from a fouled side)
 */
data class Verdict(
    val winner: Side?,
    val a: PlayerResult,
    val b: PlayerResult,
    val speech: String,
    val bestLine: String,
    val bestLineBy: Side?,
    val foul: Foul,
    val foulReason: String,
    /** A fun title each player earned in this battle ("Pun Master"), may be blank. */
    val titleA: String = "",
    val titleB: String = "",
    val reactions: List<Reaction> = emptyList(),
    /** Vs Roastbot: points the crowd adds to the human (side B), so people win close battles. */
    val crowdBonus: Int = 0,
    /** Equal totals were decided by the tie-break (best line, or the human vs Roastbot). */
    val tieBreak: Boolean = false,
    /** Set when this verdict came from an appeal. */
    val appeal: Appeal? = null,
) {
    fun result(side: Side) = if (side == Side.A) a else b

    fun title(side: Side) = if (side == Side.A) titleA else titleB

    /** Score that decides the battle: the judge's total plus the crowd bonus for the human. */
    fun total(side: Side): Int = result(side).scores.total + if (side == Side.B) crowdBonus else 0

    fun reaction(side: Side, round: Int): String? = reactions.firstOrNull { it.side == side && it.round == round }?.label
}

/**
 * A battle in any mode. Challenges live in Firestore under battles/[id]; pass-the-phone and vs-AI battles
 * only exist on this phone.
 */
data class Battle(
    val id: String,
    val mode: Mode,
    val language: BattleLanguage,
    val nameA: String,
    val nameB: String,
    val roasts: List<Roast>,
    val verdict: Verdict? = null,
    val uidA: String? = null,
    val uidB: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Vs-AI only: how hard Roastbot played (the judge is told). Not stored. */
    val aiLevel: RoastbotLevel? = null,
    /** Daily challenge theme ("Monday mornings"), told to Roastbot and the judge. Local battles only. */
    val theme: String? = null,
) {
    fun name(side: Side) = if (side == Side.A) nameA else nameB

    val isJudged: Boolean get() = verdict != null

    /** Rounds played so far (a round is complete when both sides have roasted). */
    val rounds: Int get() = roasts.maxOfOrNull { it.round } ?: 0

    companion object {
        const val MAX_ROAST_CHARS = 400
        const val MAX_ROUNDS = 3
    }
}
