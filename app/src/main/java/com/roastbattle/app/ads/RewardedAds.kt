package com.roastbattle.app.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.roastbattle.app.BuildConfig
import com.roastbattle.app.telemetry.Telemetry
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Rewarded ads (AdMob), only ever shown when the player asks for one ("watch an ad for 5 more battles").
 * Consent first (Google's UMP form, required in the EEA/UK), then the SDK, then one ad preloaded.
 * Ad unit id comes from gradle.properties (roastbattle.admobRewardedId); Google's test unit until then.
 */
object RewardedAds {
    private const val TAG = "RewardedAds"
    private val started = AtomicBoolean(false)
    @Volatile private var ad: RewardedAd? = null
    @Volatile private var loading = false

    /** Consent done and the SDK initialised: other formats (interstitial, banner) may request ads. */
    private val _readyState = kotlinx.coroutines.flow.MutableStateFlow(false)
    val readyState: kotlinx.coroutines.flow.StateFlow<Boolean> = _readyState
    val ready: Boolean get() = _readyState.value

    /** Call from the activity on start: asks for consent where needed, starts the SDK and preloads an ad. */
    fun prepare(activity: Activity) {
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                    if (error != null) Log.w(TAG, "Consent form: ${error.message}")
                    if (consent.canRequestAds()) start(activity.applicationContext)
                }
            },
            { error ->
                Log.w(TAG, "Consent info: ${error.message}")
                if (consent.canRequestAds()) start(activity.applicationContext)
            },
        )
        // A returning user who already answered can start right away.
        if (consent.canRequestAds()) start(activity.applicationContext)
    }

    private fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        Thread {
            MobileAds.initialize(context) {
                _readyState.value = true
                load(context)
                InterstitialAds.load(context)
            }
        }.start()
    }

    private fun load(context: Context) {
        if (ad != null || loading || !started.get()) return
        loading = true
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            RewardedAd.load(context, BuildConfig.ADMOB_REWARDED_ID, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
                override fun onAdLoaded(loaded: RewardedAd) {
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

    val isReady: Boolean get() = ad != null

    /**
     * Shows the preloaded ad. [onReward] runs only if the player watched it to the end; [onClosed] always runs
     * (with whether it was rewarded). Returns false if no ad is ready (a new one starts loading).
     */
    fun show(
        activity: Activity,
        onReward: () -> Unit,
        onClosed: (rewarded: Boolean) -> Unit = {},
        placement: String = "unknown",
    ): Boolean {
        Telemetry.event("ad_offer_tapped", "placement" to placement, "ready" to (ad != null))
        val current = ad ?: run {
            load(activity.applicationContext)
            return false
        }
        ad = null
        var rewarded = false
        current.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                onClosed(rewarded)
                load(activity.applicationContext)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "Show failed: ${error.message}")
                onClosed(false)
                load(activity.applicationContext)
            }
        }
        current.show(activity) {
            rewarded = true
            Telemetry.event("ad_rewarded", "placement" to placement)
            onReward()
        }
        return true
    }

    /** Logs that an ad offer was put in front of the player (to see which placements work). */
    fun offerShown(placement: String) = Telemetry.event("ad_offer_shown", "placement" to placement)

    /** True when the player is in a region (EEA/UK/CH) where they must be able to change their ad consent. */
    fun privacyOptionsRequired(context: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(context).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /** Re-opens Google's consent form so the player can change or withdraw ad consent. */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(TAG, "Privacy options: ${error.message}")
        }
    }
}
