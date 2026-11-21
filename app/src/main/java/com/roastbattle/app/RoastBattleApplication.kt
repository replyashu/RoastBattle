package com.roastbattle.app

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import com.roastbattle.app.i18n.Settings
import com.roastbattle.app.telemetry.Telemetry

class RoastBattleApplication : Application() {
    lateinit var settings: Settings
        private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        if (FirebaseApp.getApps(this).isNotEmpty()) {
            // Before any Firebase AI / Firestore call, so every request carries an App Check token.
            AppCheckSetup.install()
        } else {
            Log.e("RoastBattle", "No app/google-services.json: battles and the AI judge won't work. See SETUP.md.")
        }
        Telemetry.init(this)
        com.roastbattle.app.premium.Pro.init(this)
    }
}
