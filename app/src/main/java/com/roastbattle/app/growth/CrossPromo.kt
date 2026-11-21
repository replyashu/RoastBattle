package com.roastbattle.app.growth

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.roastbattle.app.telemetry.Telemetry

/** Sends players to the developer's other app, TalkSticker: opens it if installed, else its Play Store page. */
object CrossPromo {
    const val TALKSTICKER = "com.talksticker.app"
    private const val REFERRER = "utm_source%3Droastbattle%26utm_medium%3Dcrosspromo%26utm_campaign%3Dverdict"

    fun openTalkSticker(context: Context) {
        Telemetry.event("crosspromo_click", "to" to "talksticker")
        context.packageManager.getLaunchIntentForPackage(TALKSTICKER)?.let {
            runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onSuccess { return }
        }
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$TALKSTICKER&referrer=$REFERRER"))
        try {
            context.startActivity(market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$TALKSTICKER&referrer=$REFERRER"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
