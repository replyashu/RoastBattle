package com.roastbattle.app.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.roastbattle.app.BuildConfig
import com.roastbattle.app.premium.Pro
import com.roastbattle.app.telemetry.Telemetry
import java.time.LocalDate

/**
 * A full-screen ad between battles (1.4.0), never in the middle of one. Kept gentle so it doesn't cost players:
 * not for Pro, not before the player's 3rd battle ever, only every 2nd battle, at least [MIN_GAP_MS] apart and
 * at most [MAX_PER_DAY] a day. Uses the consent and SDK start done by [RewardedAds].
 */
object InterstitialAds {
    private const val TAG = "InterstitialAds"
    private const val PREFS = "roastbattle"
    const val MIN_GAP_MS = 3 * 60_000L
    const val MAX_PER_DAY = 6
    const val FREE_BATTLES_FIRST = 2

    @Volatile private var ad: InterstitialAd? = null
    @Volatile private var loading = false

    fun load(context: Context) {
        if (ad != null || loading || !RewardedAds.ready) return
        loading = true
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            InterstitialAd.load(context, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(loaded: InterstitialAd) {
                    ad = loaded
                    loading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Load failed: ${error.code} ${error.message}")
                    loading = false
                }
            })
        }
    }

    /** Pure rule, unit-tested: may an interstitial show before this battle? */
    internal fun allowed(battlesStarted: Int, sinceLastMs: Long, shownToday: Int, pro: Boolean): Boolean =
        !pro && battlesStarted >= FREE_BATTLES_FIRST && battlesStarted % 2 == 0 &&
            sinceLastMs >= MIN_GAP_MS && shownToday < MAX_PER_DAY

    /**
     * Called as a battle starts: counts it, and maybe shows the ad first. [then] always runs once (after the ad
     * is closed, or straight away).
     */
    fun beforeBattle(activity: Activity?, then: () -> Unit) {
        val context = activity?.applicationContext ?: return then()
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val started = p.getInt("battles_started", 0)
        val today = LocalDate.now().toEpochDay()
        val shownToday = if (p.getLong("inter_day", -1) == today) p.getInt("inter_count", 0) else 0
        val since = System.currentTimeMillis() - p.getLong("inter_last", 0L)
        p.edit().putInt("battles_started", started + 1).apply()
        val current = ad
        if (current == null || !allowed(started, since, shownToday, Pro.isPro)) {
            if (current == null) load(context)
            then()
            return
        }
        ad = null
        p.edit().putLong("inter_last", System.currentTimeMillis()).putLong("inter_day", today).putInt("inter_count", shownToday + 1).apply()
        var done = false
        fun finish() {
            if (done) return
            done = true
            load(context)
            then()
        }
        current.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = finish()
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "Show failed: ${error.message}")
                finish()
            }
        }
        Telemetry.event("interstitial_shown", "battles" to started)
        current.show(activity)
    }
}
