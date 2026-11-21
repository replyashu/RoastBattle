package com.roastbattle.app.safety

import android.content.Context
import com.roastbattle.app.battle.Battle
import com.roastbattle.app.battle.BattleRepository
import com.roastbattle.app.telemetry.Telemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * People this user blocked (by their anonymous id). Challenges from them are hidden.
 * Kept on the phone; reports go to Firestore through [Reports].
 */
object Blocked {
    private const val PREFS = "roastbattle"
    private const val KEY = "blocked_uids"

    fun isBlocked(context: Context, uid: String?): Boolean =
        uid != null && uid in prefs(context).getStringSet(KEY, emptySet()).orEmpty()

    fun block(context: Context, uid: String?) {
        uid ?: return
        val set = prefs(context).getStringSet(KEY, emptySet()).orEmpty() + uid
        prefs(context).edit().putStringSet(KEY, set).apply()
    }

    fun count(context: Context): Int = prefs(context).getStringSet(KEY, emptySet()).orEmpty().size

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Reasons shown in the report dialog; the key is what's stored. */
enum class ReportReason(val key: String) { HATE("hate"), SEXUAL("sexual"), THREAT("threat"), BULLYING("bullying"), OTHER("other") }

/**
 * Sends reports in an app-wide scope, so leaving the screen right after reporting doesn't cancel them.
 * Reporting a player also blocks them on this phone.
 */
object Reports {
    const val TARGET_AI = "AI"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun send(context: Context, battle: Battle, target: String, reason: ReportReason, text: String) {
        when (target) {
            "A" -> Blocked.block(context, battle.uidA)
            "B" -> Blocked.block(context, battle.uidB)
        }
        scope.launch {
            runCatching { BattleRepository.report(battle, target, reason.key, text) }
                .onFailure { Telemetry.recordError(it) }
            Telemetry.event("report_sent", "reason" to reason.key, "target" to target, "mode" to battle.mode.name)
        }
    }
}
