# Roast Battle: setup and release

Package: `com.roastbattle.app`. Native Kotlin + Jetpack Compose, same toolchain as TalkSticker.

The app needs Firebase for three things:

- the AI judge (Gemini through Firebase AI Logic),
- challenges between phones (Firestore),
- anonymous sign-in.

Do steps 1 to 5 before the first run.

## 1. Firebase project (10 minutes)

1. Go to console.firebase.google.com and **create a project**, for example "Roast Battle". Analytics: yes.
2. **Add an Android app**:
   - Package name `com.roastbattle.app`.
   - Add your debug SHA-256. Get it in Android Studio's Gradle panel under **app → Tasks → android → signingReport**, or with `./gradlew signingReport`.
   - Download **google-services.json** into the `app/` folder.
3. **Build → Authentication → Get started → Sign-in method → Anonymous → Enable.**
4. **Build → Firestore Database → Create database**:
   - Database ID: leave it as (default).
   - Location: **asia-south1 (Mumbai)**.
   - Production mode.
   - Then open **Rules**, paste the contents of `firestore.rules`, and **Publish**.
   - If the console refuses to create the (default) database, create it at console.cloud.google.com/firestore instead.
5. **AI Services → AI Logic → Get started**:
   - Choose **Gemini Developer API**. It works on the free Spark plan with `gemini-3.5-flash-lite`, the model the app uses.
   - Follow the wizard.
   - Then open **AI Logic → Settings** and set a **per-user rate limit**, for example 30 requests per minute. This is the hard limit; the app also caps each phone at 60 AI calls a day.
6. **Security → App Check**:
   - Register the Android app with **Play Integrity**.
   - Debug builds use the debug provider. On the first run Logcat prints `Enter this debug secret into the allow list...`. Add that secret under **App Check → Apps → ⋮ → Manage debug tokens**.
   - Once everything works, click **Enforce** for AI Logic, Firestore and Authentication. AI Logic may already be enforced by the setup wizard.

## 2. Challenge links (Firebase Hosting, free)

Links like `https://<site>.web.app/b/ABC234` open the app directly when it's installed. Otherwise they go to the Play Store and open the battle right after install.

1. Install the Firebase CLI once: `npm install -g firebase-tools`, then run `firebase login`.
2. Run `cd hosting`, then `firebase use --add` and pick your project.
3. Edit `hosting/public/.well-known/assetlinks.json`. Replace the placeholders with:
   - the **app signing key SHA-256** from Play Console → Test and release → App integrity → App signing (available once the app exists in Play Console);
   - for testing, your upload or debug SHA-256.
4. Run `firebase deploy --only hosting`. Your site is `https://<project-id>.web.app`.
5. Put the host in the project's `gradle.properties`:
   ```
   roastbattle.linkHost=<project-id>.web.app
   ```

Without a link host the app still works. Share messages then contain a Play Store link plus the 6-letter code, and friends who already have the app type the code on Home.

The privacy policy is served at `https://<project-id>.web.app/privacy`. Fill in `[YOUR SUPPORT EMAIL]` and `[DATE OF FIRST RELEASE]` in `hosting/public/privacy.html` first.

## 3. Run it

Open the folder in Android Studio, sync Gradle, and run it on a phone. The emulator works too, but voice input is better on a real phone.

Quick test, with two phones or one phone plus an emulator:

1. Phone A: Challenge a friend → record a roast → send.
2. Phone B: open the link, or type the code on Home → roast back → see the verdict.
3. Phone A: Home shows the result after coming back to the app.

## 4. Costs and limits

- `gemini-3.5-flash-lite` on the Gemini Developer API runs on the free Spark plan, with Google's free-tier rate limits.
- Each battle uses 2 to 6 AI calls (transcribing voice, Roastbot's roasts, the verdict).
- When you outgrow the free tier, upgrade the project to Blaze (pay as you go). Optionally switch `RoastAi.MODEL` to a Flash model for sharper humour.
- **Moving to a backend later:** put `RoastAi.judge` behind a Cloud Function. The function writes the verdict so players can't fake it, and the API key never touches phones. The current Firestore rules trust the answering phone to write an honest verdict, which is fine for a launch.

## 5. Play Console

- **App content:**
  - **Target audience:** 16+ (16–17 and 18+). The app is not designed for children.
  - **User-generated content:** yes, users exchange roasts. The app has:
    - house rules on first launch;
    - the AI judge refusing and zeroing hateful roasts;
    - Gemini safety filters;
    - Report and block on every received roast;
    - reports stored in Firestore `reports`.
    Review them in the Firebase console and delete offending `battles/<code>` documents.
  - **Content rating questionnaire:** user interaction **yes** (users can exchange content). Crude humour may come up. No violence, sexual content or gambling.
  - **Ads:** no.
- **Data safety:**
  - **Collected and processed** (sent to Google Gemini to provide the feature, not shared with third parties beyond your service provider):
    - Messages → Other in-app messages (roasts), for App functionality, required;
    - Audio → Voice or sound recordings, for App functionality, optional because people can type instead.
  - **Collected:**
    - Personal info → Name (display name), for App functionality;
    - Device or other IDs (Firebase anonymous ID, app instance ID);
    - App interactions;
    - Crash logs and diagnostics, for Analytics, optional.
  - Encrypted in transit: **yes**.
  - Users can request deletion: **yes** (by email).
- **Privacy policy URL:** `https://<project-id>.web.app/privacy`.

## Adding a language later (German, French, Italian, Korean, Spanish)

1. **App screens:** add the code to `LOCALES` in `tools/gen_strings.py`, add one more column to every row, run `python3 tools/gen_strings.py`, and add an entry to `AppLanguage`.
2. **Battles:** add an entry to `BattleLanguage` with a `promptStyle`, for example "German, casual Berlin style.", and a `ttsTag` such as `de-DE`. The judge, Roastbot and transcription use it automatically.
