package com.roastbattle.app.premium

import android.content.Context
import java.time.LocalDate

/**
 * Free battles per day. Starting a battle (Roast the AI, pass the phone, sending a challenge, a group roast)
 * uses one; answering a friend's challenge or joining a friend's group is always free, so invites keep spreading.
 * A rewarded ad adds [AD_BONUS] more (up to [MAX_ADS_PER_DAY] ads a day); Pro is unlimited.
 * Pure state + a thin SharedPreferences wrapper, unit-tested.
 */
data class AllowanceState(val day: Long, val used: Int, val bonus: Int, val adsWatched: Int) {
    val left: Int get() = (FREE_PER_DAY + bonus - used).coerceAtLeast(0)
    val canWatchAd: Boolean get() = adsWatched < MAX_ADS_PER_DAY

    /** Same state, reset if [today] is a new day. */
    fun on(today: Long): AllowanceState = if (today == day) this else AllowanceState(today, 0, 0, 0)

    fun consume(): AllowanceState? = if (left > 0) copy(used = used + 1) else null

    fun rewarded(): AllowanceState = copy(bonus = bonus + AD_BONUS, adsWatched = adsWatched + 1)

    companion object {
        const val FREE_PER_DAY = 5
        const val AD_BONUS = 5
        const val MAX_ADS_PER_DAY = 5
    }
}

object Allowance {
    private const val PREFS = "roastbattle_allowance"

    private fun today() = LocalDate.now().toEpochDay()

    @Synchronized
    fun state(context: Context): AllowanceState {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return AllowanceState(p.getLong("day", -1), p.getInt("used", 0), p.getInt("bonus", 0), p.getInt("ads", 0)).on(today())
    }

    private fun save(context: Context, s: AllowanceState) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("day", s.day).putInt("used", s.used).putInt("bonus", s.bonus).putInt("ads", s.adsWatched).apply()
    }

    /** Uses one battle. Always true for Pro. */
    @Synchronized
    fun tryConsume(context: Context): Boolean {
        if (Pro.isPro) return true
        val next = state(context).consume() ?: return false
        save(context, next)
        return true
    }

    /** After a rewarded ad was watched to the end. */
    @Synchronized
    fun reward(context: Context) {
        save(context, state(context).rewarded())
    }
}
