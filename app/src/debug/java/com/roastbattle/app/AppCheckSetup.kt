package com.roastbattle.app

import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds: App Check debug provider. On first run, Logcat prints
 * "Enter this debug secret into the allow list in the Firebase Console ...": add it under
 * Firebase console > App Check > Apps > (your app) > Manage debug tokens, or AI calls will be refused.
 */
object AppCheckSetup {
    fun install() {
        Firebase.appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
    }
}
