plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Roast Battle needs Firebase (the AI judge, challenges, sign-in). Put app/google-services.json in place
// before building; see SETUP.md. The plugins are applied only when the file exists so the project still syncs.
val hasFirebaseConfig = file("google-services.json").exists()
if (hasFirebaseConfig) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

// Firebase Hosting site that serves challenge links, e.g. roastbattle-12345.web.app (gradle.properties).
// Tolerates "https://" and a trailing slash, since only the bare host is valid in links and the manifest.
val linkHost = (findProperty("roastbattle.linkHost") as String?)?.trim().orEmpty()
    .removePrefix("https://").removePrefix("http://").trimEnd('/')

// Privacy policy page (e.g. GitHub Pages); defaults to the copy on Firebase Hosting.
val privacyUrl = (findProperty("roastbattle.privacyUrl") as String?)?.trim().orEmpty()
    .ifEmpty { if (linkHost.isEmpty()) "" else "https://$linkHost/privacy" }

// AdMob (rewarded ads for extra battles). Put your real ids in gradle.properties; until then Google's test ids
// are used, which show "Test ad" and earn nothing.
val admobAppId = (findProperty("roastbattle.admobAppId") as String?)?.trim().orEmpty()
    .ifEmpty { "ca-app-pub-3940256099942544~3347511713" }
val admobRewardedId = (findProperty("roastbattle.admobRewardedId") as String?)?.trim().orEmpty()
    .ifEmpty { "ca-app-pub-3940256099942544/5224354917" }
val admobInterstitialId = (findProperty("roastbattle.admobInterstitialId") as String?)?.trim().orEmpty()
    .ifEmpty { "ca-app-pub-3940256099942544/1033173712" }
val admobBannerId = (findProperty("roastbattle.admobBannerId") as String?)?.trim().orEmpty()
    .ifEmpty { "ca-app-pub-3940256099942544/9214589741" }

// Play Console > Monetize > Monetization setup > Licensing key, to check purchase signatures (optional).
val playLicenseKey = (findProperty("roastbattle.playLicenseKey") as String?)?.trim().orEmpty()

android {
    namespace = "com.roastbattle.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.roastbattle.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.4.0"

        buildConfigField("String", "LINK_HOST", "\"$linkHost\"")
        buildConfigField("String", "PRIVACY_URL", "\"$privacyUrl\"")
        manifestPlaceholders["linkHost"] = linkHost.ifEmpty { "links.invalid" }
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_REWARDED_ID", "\"$admobRewardedId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$admobInterstitialId\"")
        buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobBannerId\"")
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"$playLicenseKey\"")
    }

    bundle {
        // Keep every language in the bundle so the in-app language picker always works.
        language { enableSplit = false }
    }

    androidResources {
        // No generated per-app language list (locales_config). On Android 16 the system trims the app's
        // locales to that list (framework bug 400163083); when nothing matches (e.g. a phone language we don't ship, or he/iw and
        // id/in spelled differently) the list comes out empty and the app crashes at launch with an NPE in
        // ConfigurationController.updateLocaleListFromAppContext. The in-app language picker still works.
        generateLocaleConfig = false
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Kotlin 2.2: the old kotlinOptions {} block is an error now.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.installreferrer)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.billing)
    implementation(libs.play.services.ads)
    implementation(libs.ump)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
}
