package com.roastbattle.app.growth

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import com.roastbattle.app.R
import com.roastbattle.app.telemetry.Telemetry

/**
 * The developer's other apps (1.4.0: more than TalkSticker). Opens an app if it's installed, else its Play Store
 * page with a referrer so installs show up as "roastbattle / crosspromo" in each app's analytics.
 * Every package here must also be listed under <queries> in the manifest, or Android 11+ can't see it.
 */
object CrossPromo {
    const val TALKSTICKER = "com.talksticker.app"

    data class PromoApp(val pkg: String, val id: String, val name: String, @StringRes val body: Int, val emoji: String, val color: Long)

    val APPS = listOf(
        PromoApp(TALKSTICKER, "talksticker", "TalkSticker", R.string.promo_talksticker_body, "🎤", 0xFFFF5A36),
        PromoApp("com.ashutosh.ballsort", "ballsort", "Ball Sort", R.string.promo_ballsort_body, "🧪", 0xFF7C4DFF),
        PromoApp("com.ashutosh.railswitch", "railswitch", "Rail Switch", R.string.promo_railswitch_body, "🚂", 0xFF00A884),
        PromoApp("com.voicejot.app", "voicejot", "VoiceJot", R.string.promo_voicejot_body, "📝", 0xFF1E88E5),
        PromoApp("com.fareglobe.app", "fareglobe", "FareGlobe", R.string.promo_fareglobe_body, "🚕", 0xFFFFB300),
    )

    fun isInstalled(context: Context, pkg: String): Boolean = context.packageManager.getLaunchIntentForPackage(pkg) != null

    /** The apps this player doesn't have yet, TalkSticker first (it fits roasters best). */
    fun notInstalled(context: Context): List<PromoApp> = APPS.filterNot { isInstalled(context, it.pkg) }

    /** One app for a single promo slot, rotating with [seed] so people see different ones. */
    fun pick(context: Context, seed: Int): PromoApp? = notInstalled(context).let { if (it.isEmpty()) null else it[Math.floorMod(seed, it.size)] }

    fun open(context: Context, app: PromoApp, placement: String) {
        Telemetry.event("crosspromo_click", "to" to app.id, "placement" to placement)
        context.packageManager.getLaunchIntentForPackage(app.pkg)?.let {
            runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onSuccess { return }
        }
        val referrer = "utm_source%3Droastbattle%26utm_medium%3Dcrosspromo%26utm_campaign%3D$placement"
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app.pkg}&referrer=$referrer"))
        try {
            context.startActivity(market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${app.pkg}&referrer=$referrer"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    fun openTalkSticker(context: Context) = open(context, APPS.first(), "verdict")
}
