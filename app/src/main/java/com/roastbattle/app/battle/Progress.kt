package com.roastbattle.app.battle

import android.content.Context
import androidx.annotation.StringRes
import com.roastbattle.app.R
import java.time.LocalDate

/**
 * Things that make people come back (1.4.0): a rank that grows with wins against Roastbot, a daily roast
 * challenge with a streak, and a small daily allowance of roast ideas. All stored on the phone.
 */
object Progress {
    private const val PREFS = "roastbattle"
    private const val KEY_WINS = "bot_wins"
    private const val KEY_DAILY_LAST = "daily_last_win"
    private const val KEY_DAILY_STREAK = "daily_streak"
    private const val KEY_IDEAS_DAY = "ideas_day"
    private const val KEY_IDEAS_USED = "ideas_used"
    private const val KEY_IDEAS_BONUS = "ideas_bonus"

    enum class Rank(val minWins: Int, @StringRes val label: Int, val emoji: String) {
        ROOKIE(0, R.string.rank_rookie, "🌱"),
        SPICY(3, R.string.rank_spicy, "🌶️"),
        SAVAGE(10, R.string.rank_savage, "🔥"),
        LEGEND(25, R.string.rank_legend, "👑");

        val next: Rank? get() = entries.getOrNull(ordinal + 1)

        companion object {
            fun forWins(wins: Int): Rank = entries.last { wins >= it.minWins }
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun wins(context: Context): Int = prefs(context).getInt(KEY_WINS, 0)

    fun rank(context: Context): Rank = Rank.forWins(wins(context))

    /** A win against Roastbot. Returns the new rank if this win moved the player up, else null. */
    @Synchronized
    fun recordWin(context: Context): Rank? {
        val before = wins(context)
        prefs(context).edit().putInt(KEY_WINS, before + 1).apply()
        val old = Rank.forWins(before)
        val now = Rank.forWins(before + 1)
        return now.takeIf { it != old }
    }

    // ---------------------------------------------------------------- daily challenge

    /** One theme a day, the same on every phone (the list repeats every two weeks). */
    val TOPICS = listOf(
        R.string.topic_monday, R.string.topic_phone, R.string.topic_cooking, R.string.topic_late,
        R.string.topic_gym, R.string.topic_exams, R.string.topic_selfies, R.string.topic_shopping,
        R.string.topic_groupchat, R.string.topic_sleep, R.string.topic_dance, R.string.topic_fashion,
        R.string.topic_sports, R.string.topic_holidays,
    )

    @StringRes
    fun topicFor(date: LocalDate): Int = TOPICS[Math.floorMod(date.toEpochDay(), TOPICS.size.toLong()).toInt()]

    /** Current streak: counts while the last daily win was today or yesterday. */
    fun dailyStreak(context: Context, today: LocalDate = LocalDate.now()): Int {
        val last = prefs(context).getLong(KEY_DAILY_LAST, Long.MIN_VALUE)
        return if (last >= today.toEpochDay() - 1) prefs(context).getInt(KEY_DAILY_STREAK, 0) else 0
    }

    fun dailyWonToday(context: Context, today: LocalDate = LocalDate.now()): Boolean =
        prefs(context).getLong(KEY_DAILY_LAST, Long.MIN_VALUE) == today.toEpochDay()

    /** Won today's challenge: returns the streak (unchanged if already won today). */
    @Synchronized
    fun recordDailyWin(context: Context, today: LocalDate = LocalDate.now()): Int {
        val p = prefs(context)
        val last = p.getLong(KEY_DAILY_LAST, Long.MIN_VALUE)
        val day = today.toEpochDay()
        if (last == day) return p.getInt(KEY_DAILY_STREAK, 1)
        val streak = nextStreak(last, day, p.getInt(KEY_DAILY_STREAK, 0))
        p.edit().putLong(KEY_DAILY_LAST, day).putInt(KEY_DAILY_STREAK, streak).apply()
        return streak
    }

    internal fun nextStreak(lastDay: Long, today: Long, streak: Int): Int = if (lastDay == today - 1) streak + 1 else 1

    // ---------------------------------------------------------------- roast ideas

    const val FREE_IDEAS_PER_DAY = 3
    const val AD_IDEAS = 3

    fun ideasLeft(context: Context, today: LocalDate = LocalDate.now()): Int {
        val p = prefs(context)
        if (p.getLong(KEY_IDEAS_DAY, -1) != today.toEpochDay()) return FREE_IDEAS_PER_DAY
        return (FREE_IDEAS_PER_DAY + p.getInt(KEY_IDEAS_BONUS, 0) - p.getInt(KEY_IDEAS_USED, 0)).coerceAtLeast(0)
    }

    @Synchronized
    fun useIdea(context: Context, today: LocalDate = LocalDate.now()) {
        val p = prefs(context)
        val day = today.toEpochDay()
        val fresh = p.getLong(KEY_IDEAS_DAY, -1) != day
        p.edit()
            .putLong(KEY_IDEAS_DAY, day)
            .putInt(KEY_IDEAS_USED, (if (fresh) 0 else p.getInt(KEY_IDEAS_USED, 0)) + 1)
            .putInt(KEY_IDEAS_BONUS, if (fresh) 0 else p.getInt(KEY_IDEAS_BONUS, 0))
            .apply()
    }

    @Synchronized
    fun rewardIdeas(context: Context, today: LocalDate = LocalDate.now()) {
        val p = prefs(context)
        val day = today.toEpochDay()
        val fresh = p.getLong(KEY_IDEAS_DAY, -1) != day
        p.edit()
            .putLong(KEY_IDEAS_DAY, day)
            .putInt(KEY_IDEAS_USED, if (fresh) 0 else p.getInt(KEY_IDEAS_USED, 0))
            .putInt(KEY_IDEAS_BONUS, (if (fresh) 0 else p.getInt(KEY_IDEAS_BONUS, 0)) + AD_IDEAS)
            .apply()
    }
}
