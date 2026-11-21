package com.roastbattle.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.roastbattle.app.battle.Links
import com.roastbattle.app.growth.InstallAttribution
import com.roastbattle.app.ui.RoastBattleApp
import com.roastbattle.app.ui.theme.RoastBattleTheme

/** AppCompatActivity (not ComponentActivity) so in-app language changes apply on Android 12 and below. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        // First launch after installing from a challenge link: open that battle.
        InstallAttribution.checkOnce(
            this,
            onBattle = { code -> AppEvents.openBattle.value = code },
            onGroup = { code -> AppEvents.openGroup.value = code },
        )
        setContent { RoastBattleTheme { RoastBattleApp() } }
        // Consent (where required), then the ads SDK and one preloaded rewarded ad.
        com.roastbattle.app.ads.RewardedAds.prepare(this)
    }

    override fun onResume() {
        super.onResume()
        // Renewals, cancellations and purchases made on another phone.
        com.roastbattle.app.premium.Pro.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        Links.codeFromLink(intent.data)?.let { AppEvents.openBattle.value = it }
        Links.groupFromLink(intent.data)?.let { AppEvents.openGroup.value = it }
    }
}
