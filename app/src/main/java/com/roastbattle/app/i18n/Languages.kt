package com.roastbattle.app.i18n

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.roastbattle.app.battle.RoastbotLevel
import java.util.Locale

/**
 * App UI languages. Adding one: add an entry here, a column in tools/gen_strings.py (or strings_more.py),
 * run it, and add a [BattleLanguage].
 */
enum class AppLanguage(val tag: String, val autonym: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी"),
    BENGALI("bn", "বাংলা"),
    TAMIL("ta", "தமிழ்"),
    TELUGU("te", "తెలుగు"),
    MARATHI("mr", "मराठी"),
    GERMAN("de", "Deutsch"),
    FRENCH("fr", "Français"),
    ITALIAN("it", "Italiano"),
    KOREAN("ko", "한국어"),
    SPANISH("es", "Español"),
    ARABIC("ar", "العربية"),
    RUSSIAN("ru", "Русский"),
    HEBREW("he", "עברית"),
    ;

    companion object {
        fun fromTag(tag: String?): AppLanguage? {
            // Older Android reports Hebrew as the legacy code "iw".
            val lang = tag?.let { Locale.forLanguageTag(it).language }?.let { if (it == "iw") "he" else it } ?: return null
            return entries.firstOrNull { it.tag == lang }
        }
    }
}

/**
 * The language a battle is fought (and judged) in. Hinglish is its own option: Hindi written in Latin
 * letters mixed with English, the way most Indian friends actually text.
 *
 * @param code stable id stored in battles and links; never change it
 * @param promptStyle how the AI should write, given to Gemini in English
 * @param ttsTag locale for the judge's voice (phone text-to-speech)
 */
enum class BattleLanguage(val code: String, val autonym: String, val promptStyle: String, val ttsTag: String) {
    HINGLISH(
        "hinglish", "Hinglish",
        "Hinglish: Hindi written in Latin letters, mixed with English words, the way Indian friends text " +
            "(for example: \"Bhai, ye roast toh ekdum kadak tha\"). Never use Devanagari.",
        "en-IN",
    ),
    ENGLISH("en", "English", "English, with an Indian flavour where it fits.", "en-IN"),
    HINDI("hi", "हिन्दी", "Hindi in Devanagari script. Common English words may stay in English.", "hi-IN"),
    BENGALI("bn", "বাংলা", "Bengali in Bengali script, casual Kolkata adda style.", "bn-IN"),
    TAMIL("ta", "தமிழ்", "Tamil in Tamil script, casual Chennai style.", "ta-IN"),
    TELUGU("te", "తెలుగు", "Telugu in Telugu script, casual Hyderabad style.", "te-IN"),
    MARATHI("mr", "मराठी", "Marathi in Devanagari script, casual Mumbai/Pune style.", "mr-IN"),
    GERMAN(
        "de", "Deutsch",
        "German, casual and cheeky, the way friends tease each other (du, not Sie). Use local German references where they fit.",
        "de-DE",
    ),
    FRENCH(
        "fr", "Français",
        "French, casual banter between friends (tu, not vous), with French slang and references where they fit.",
        "fr-FR",
    ),
    ITALIAN(
        "it", "Italiano",
        "Italian, casual teasing between friends (tu, not Lei), with Italian references where they fit.",
        "it-IT",
    ),
    KOREAN(
        "ko", "한국어",
        "Korean in Hangul, casual banter between friends (반말 is fine), with Korean references where they fit.",
        "ko-KR",
    ),
    SPANISH(
        "es", "Español (España)",
        "Spanish from Spain, casual banter between friends (tú, vosotros), with Spanish slang and references where they fit (tío, guay, flipar).",
        "es-ES",
    ),
    /** Latin American Spanish (1.4.0): most of our Spanish speakers are in Mexico, Colombia and Central America. */
    LATAM_SPANISH(
        "es-419", "Español (Latinoamérica)",
        "Latin American Spanish, casual banter between friends (tú, ustedes, never vosotros), with Latin American slang and " +
            "references where they fit (Mexican, Colombian, Argentinian and Central American), understood across the region.",
        "es-MX",
    ),
    ARABIC(
        "ar", "العربية",
        "Arabic in Arabic script: easy, casual Arabic understood across Egypt, the Gulf and the Levant (light dialect words are fine), " +
            "teasing like friends, with local references where they fit.",
        "ar",
    ),
    RUSSIAN(
        "ru", "Русский",
        "Russian, casual banter between friends (ты, not Вы), with Russian slang and references where they fit.",
        "ru-RU",
    ),
    HEBREW(
        "he", "עברית",
        "Hebrew in Hebrew script, casual Israeli slang the way friends tease each other, with local references where they fit.",
        "he-IL",
    ),
    ;

    companion object {
        fun fromCode(code: String?): BattleLanguage? = entries.firstOrNull { it.code == code }

        /** Sensible default from the UI language: Hindi speakers mostly roast in Hinglish. */
        fun defaultFor(ui: AppLanguage?): BattleLanguage = when (ui) {
            AppLanguage.BENGALI -> BENGALI
            AppLanguage.TAMIL -> TAMIL
            AppLanguage.TELUGU -> TELUGU
            AppLanguage.MARATHI -> MARATHI
            AppLanguage.ENGLISH -> ENGLISH
            AppLanguage.GERMAN -> GERMAN
            AppLanguage.FRENCH -> FRENCH
            AppLanguage.ITALIAN -> ITALIAN
            AppLanguage.KOREAN -> KOREAN
            // Spain gets Spain's Spanish; everyone else (Mexico, Colombia, Argentina, US...) Latin American.
            AppLanguage.SPANISH -> if (Locale.getDefault().country.uppercase() == "ES") SPANISH else LATAM_SPANISH
            AppLanguage.ARABIC -> ARABIC
            AppLanguage.RUSSIAN -> RUSSIAN
            AppLanguage.HEBREW -> HEBREW
            AppLanguage.HINDI, null -> HINGLISH
        }
    }
}

/** UI language, backed by AppCompat's per-app locale API (works back to minSdk 26). */
object UiLanguage {
    /** null = follow the phone's language. */
    fun current(): AppLanguage? {
        val locales = AppCompatDelegate.getApplicationLocales()
        return if (locales.isEmpty) null else AppLanguage.fromTag(locales[0]?.toLanguageTag())
    }

    fun effective(): AppLanguage? = current() ?: AppLanguage.fromTag(Locale.getDefault().toLanguageTag())

    fun set(language: AppLanguage?) {
        AppCompatDelegate.setApplicationLocales(
            if (language == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(language.tag),
        )
    }
}

/** Small user settings kept on the phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("roastbattle", Context.MODE_PRIVATE)

    var battleLanguage: BattleLanguage
        get() = BattleLanguage.fromCode(prefs.getString(KEY_BATTLE_LANG, null)) ?: BattleLanguage.defaultFor(UiLanguage.effective())
        set(value) = prefs.edit().putString(KEY_BATTLE_LANG, value.code).apply()

    /** Name shown to friends in challenges. */
    var myName: String
        get() = prefs.getString(KEY_NAME, null).orEmpty()
        set(value) = prefs.edit().putString(KEY_NAME, cleanName(value)).apply()

    /** Accepted the battle rules (shown on first launch). */
    var rulesAccepted: Boolean
        get() = prefs.getBoolean(KEY_RULES, false)
        set(value) = prefs.edit().putBoolean(KEY_RULES, value).apply()

    /** Roastbot difficulty the player picked (Normal by default). */
    var roastbotLevel: RoastbotLevel
        get() = RoastbotLevel.fromName(prefs.getString(KEY_BOT_LEVEL, null))
        set(value) = prefs.edit().putString(KEY_BOT_LEVEL, value.name).apply()

    /** Losses in a row against Roastbot; it eases off after [RoastbotLevel.EASE_AFTER_LOSSES]. */
    val vsAiLossStreak: Int get() = prefs.getInt(KEY_BOT_STREAK, 0)

    /** The level for the next battle against Roastbot. */
    val effectiveRoastbotLevel: RoastbotLevel get() = RoastbotLevel.effective(roastbotLevel, vsAiLossStreak)

    /** After a battle against Roastbot: [humanWon] null = tie (streak unchanged). */
    fun recordVsAiResult(humanWon: Boolean?) {
        val streak = when (humanWon) {
            true -> 0
            false -> vsAiLossStreak + 1
            null -> vsAiLossStreak
        }
        prefs.edit().putInt(KEY_BOT_STREAK, streak).apply()
    }

    companion object {
        private const val KEY_BOT_LEVEL = "roastbot_level"
        private const val KEY_BOT_STREAK = "roastbot_loss_streak"
        private const val KEY_BATTLE_LANG = "battle_language"
        private const val KEY_NAME = "my_name"
        private const val KEY_RULES = "rules_accepted_v1"
        const val MAX_NAME = 20

        /** Trims, drops control characters and angle brackets (they'd confuse the judge's prompt), caps length. */
        fun cleanName(raw: String): String =
            raw.filter { !it.isISOControl() && it != '<' && it != '>' }.trim().take(MAX_NAME)
    }
}
