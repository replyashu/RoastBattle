package com.roastbattle.app.telemetry

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Thin wrapper over Firebase Analytics + Crashlytics.
 *
 * - Does nothing until app/google-services.json is added (then Firebase initializes itself at startup).
 * - Respects the "Share usage and crash reports" switch in Settings.
 * - Never send roasts, audio or names here: only modes, languages and counts.
 */
object Telemetry {
    private const val PREFS = "roastbattle"
    private const val KEY_ENABLED = "telemetry_enabled"

    private var analytics: FirebaseAnalytics? = null
    private var crashlytics: FirebaseCrashlytics? = null

    fun init(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            Log.w("RoastBattle", "Firebase not configured (no google-services.json): add it, the app needs it")
            return
        }
        analytics = FirebaseAnalytics.getInstance(context)
        crashlytics = FirebaseCrashlytics.getInstance()
        apply(isEnabled(context))
    }

    val isAvailable: Boolean get() = analytics != null

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        apply(enabled)
    }

    private fun apply(enabled: Boolean) {
        analytics?.setAnalyticsCollectionEnabled(enabled)
        crashlytics?.setCrashlyticsCollectionEnabled(enabled)
    }

    /** Logs an analytics event. Values: String, Boolean, Int, Long, Float, Double. */
    fun event(name: String, vararg params: Pair<String, Any?>) {
        val a = analytics ?: return
        val bundle = Bundle()
        for ((key, value) in params) {
            when (value) {
                is String -> bundle.putString(key, value.take(100))
                is Boolean -> bundle.putString(key, value.toString())
                is Int -> bundle.putLong(key, value.toLong())
                is Long -> bundle.putLong(key, value)
                is Float -> bundle.putDouble(key, value.toDouble())
                is Double -> bundle.putDouble(key, value)
                null -> Unit
                else -> bundle.putString(key, value.toString().take(100))
            }
        }
        a.logEvent(name, bundle)
    }

    /** Reports a handled error (e.g. an export failure) to Crashlytics. */
    fun recordError(t: Throwable) {
        crashlytics?.recordException(t)
    }
}
