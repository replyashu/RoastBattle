# Roast Battle (Android)

Friends roast each other by voice or text; **Judge Tadka**, an AI judge, scores the roasts and names the winner. He reads the verdict out loud with lip-sync. Native Kotlin + Jetpack Compose.

**First-time setup** (Firebase, AI Logic, App Check, links): see `SETUP.md`.

## Modes

| Mode | How it works |
| --- | --- |
| Challenge a friend | You roast first and share a WhatsApp link or 6-letter code. Your friend roasts back on their phone, Gemini judges, and the verdict is saved for both in Firestore. |
| Pass the phone | Two players on one phone, 1 to 3 rounds, judged at the end (stored on the phone only). |
| Roast the AI | Roastbot (Gemini) opens; you answer; two rounds; then the verdict. |

## Features

- **Input:** speak (up to 30 s, AAC, transcribed by Gemini, editable before sending) or type (400 characters).
- **Verdict:**
  - wit, burn, originality and comeback, each scored 0–10;
  - a short comment for each player and the best line;
  - a spoken speech in the battle language.
  The winner is always computed from the scores, so the bars and the winner always agree.
- **Safety:**
  - house rules on first launch;
  - fouls for religion, caste, race, bodies, gender, sexuality, disability, threats and sexual content: a fouled roast scores 0 and is hidden;
  - Gemini safety filters;
  - prompt-injection-safe tagging of roasts;
  - Report and block;
  - a per-phone daily cap.
- **Languages:**
  - Battles: Hinglish, English, Hindi, Bengali, Tamil, Telugu, Marathi.
  - App screens: English, Hindi, Bengali, Tamil, Telugu, Marathi. German, French, Italian, Korean and Spanish are planned; see SETUP.md for how to add them.
- **Sharing:** a 1080×1350 verdict card image goes to WhatsApp with a link. The Install Referrer opens the battle after a fresh install.

## Code map

```
app/src/main/java/com/roastbattle/app/
  RoastBattleApplication, MainActivity, AppEvents
  ai/        Prompts (unit tested), VerdictParser (unit tested), RoastAi (Firebase AI Logic / Gemini), DailyUsage
  battle/    Models, BattleCodec (unit tested), BattleRepository (Firestore + local history), Links (unit tested)
  audio/     RoastRecorder (AAC), TextToVoice (judge's voice, unit tested), PcmPlayer
  judge/     JudgeView (Judge Tadka drawn in code), JudgeVoice (TTS + lip-sync), LipSync (unit tested)
  share/     Sharer, VerdictCard
  safety/    Blocked, ReportReason
  i18n/      AppLanguage, BattleLanguage, UiLanguage, Settings
  growth/    InstallAttribution
  ui/        RoastBattleApp (nav), theme/, components/ (RoastInput, VerdictView, …), screens/
app/src/debug|release/.../AppCheckSetup.kt   App Check provider per build type
firestore.rules                              Firestore security rules
hosting/                                     Firebase Hosting: challenge link page, assetlinks.json, privacy policy
tools/gen_strings.py                         All UI text in every language
store/                                       Play Store icon and feature graphic
```

Run unit tests with `./gradlew test`.

Translations are machine-quality drafts. Have a native speaker check each language, Tamil especially, before release.
