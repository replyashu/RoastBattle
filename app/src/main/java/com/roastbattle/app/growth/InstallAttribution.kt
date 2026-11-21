package com.roastbattle.app.growth

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.roastbattle.app.battle.Links
import com.roastbattle.app.telemetry.Telemetry

/** Reads the Play Install Referrer once: if the app was installed from a challenge or group link, opens it. */
object InstallAttribution {
    private const val PREFS = "roastbattle"
    private const val KEY_DONE = "install_referrer_done"

    fun checkOnce(context: Context, onBattle: (String) -> Unit, onGroup: (String) -> Unit = {}) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return
        val client = InstallReferrerClient.newBuilder(context.applicationContext).build()
        val main = Handler(Looper.getMainLooper())
        runCatching {
            client.startConnection(object : InstallReferrerStateListener {
                override fun onInstallReferrerSetupFinished(responseCode: Int) {
                    when (responseCode) {
                        InstallReferrerClient.InstallReferrerResponse.OK -> {
                            val referrer = runCatching { client.installReferrer.installReferrer }.getOrNull()
                            val params = Links.parseReferrer(referrer)
                            params["utm_source"]?.let { Telemetry.event("install_attribution", "source" to it) }
                            Links.codeFromReferrer(referrer)?.let { code -> main.post { onBattle(code) } }
                            Links.groupFromReferrer(referrer)?.let { code -> main.post { onGroup(code) } }
                            prefs.edit().putBoolean(KEY_DONE, true).apply()
                        }
                        InstallReferrerClient.InstallReferrerResponse.FEATURE_NOT_SUPPORTED,
                        InstallReferrerClient.InstallReferrerResponse.DEVELOPER_ERROR ->
                            prefs.edit().putBoolean(KEY_DONE, true).apply()
                        else -> Unit // try again next launch
                    }
                    runCatching { client.endConnection() }
                }

                override fun onInstallReferrerServiceDisconnected() = Unit
            })
        }
    }
}
