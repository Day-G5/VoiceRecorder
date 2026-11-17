# Voice Recorder (working name)

Android voice recorder. Kotlin + Jetpack Compose, minSdk 26, target/compile SDK 37. Free with ads (AdMob banner on the list,
interstitial at most after every 3rd saved recording, never while recording) and a one-time "Remove ads" in-app purchase.
Package `com.dextral.recorder` is a placeholder (change `namespace`/`applicationId` in `app/build.gradle.kts` and move the sources).

## Features

- Foreground-service recording (type `microphone`): keeps going with the screen off or the app in the background.
- Pause/resume, live waveform, timer. M4A (AAC) 64/128/256 kbps or WAV (16-bit, 44.1 kHz mono).
- Auto-pauses on phone calls / other apps taking audio focus (never auto-resumes).
- Crash-safe: audio is streamed to a `.part` file and recovered at the next launch (see `docs/ARCHITECTURE.md`).
- Notification with Pause/Resume and Stop; quick-settings tile ("Record").
- Recordings list: name, duration, date, size; rename, delete, search, sort, favourites.
- Player: seek bar, speed 0.5-2x, skip +/-10 s. Trim to a new file (M4A without re-encoding).
- Share sheet; save a copy to Music/Recordings (MediaStore on Android 10+, system file picker on Android 8-9).
- Permissions: `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE(_MICROPHONE)`, `WAKE_LOCK`, `INTERNET` (ads/billing). No storage permission.

## Build

Windows (Git Bash). JDK and SDK are not on PATH; set them per shell:

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
./gradlew test            # JVM unit tests
./gradlew assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` (git-ignored) holds `sdk.dir`; `gradle.properties` has long network timeouts.

## Testing

Automated (`./gradlew test`): `NamingTest` (file names, sanitising, rename, sort/filter, formatting), `RecoveryTest` (recovery planning,
WAV length/header, ADTS parsing incl. truncated tails), `TrimMathTest`, `InterstitialPolicyTest`.

Needs a device (install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`):

1. Record 30 s at each preset; screen off for part of it; check the notification timer and the file plays.
2. Pause/resume from the app and from the notification; Stop from the notification.
3. Call the phone while recording: it should pause (resume manually). Start music in another app: same.
4. Crash safety: record, then force-stop the app from Settings (or `adb shell am force-stop com.dextral.recorder`) and reopen: a
   "(recovered)" recording appears and plays. Repeat with WAV.
5. Rename, delete, search, sort, favourites; player seek, speeds, +/-10 s; trim (preview, save, new file plays); share; save to Music/Recordings
   (Android 8-9: file picker).
6. Quick-settings tile: add it from the tile editor; tapping opens the app and starts recording; tapping while recording stops it.
7. Ads (test IDs): banner on Recordings; an interstitial after the 3rd saved recording, never during recording.
8. Oppo A12 (Android 9, ColorOS): a 30+ minute screen-off recording; if it dies, the Settings tab explains battery/auto-start exemptions.

## Signed release AAB

Same approach as UnitConverter. Never commit a keystore; create one outside the repo:

```bash
"$JAVA_HOME/bin/keytool" -genkeypair -v -keystore ~/keys/recorder-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

`keystore.properties` in the repo root (git-ignored): `storeFile`, `storePassword`, `keyAlias`, `keyPassword`. Real IDs go in `~/.gradle/gradle.properties`:

```
ADMOB_APP_ID=ca-app-pub-xxxxxxxx~yyyyyyyy
ADMOB_BANNER_ID=ca-app-pub-xxxxxxxx/zzzzzzzz
ADMOB_INTERSTITIAL_ID=ca-app-pub-xxxxxxxx/wwwwwwww
IAP_REMOVE_ADS_ID=remove_ads
PRIVACY_POLICY_URL=https://your.domain/recorder/privacy
```

Without them release builds use Google test IDs and a placeholder URL (warnings; `-PSTRICT_RELEASE=true` makes that an error).
`./gradlew bundleRelease` -> `app/build/outputs/bundle/release/app-release.aab`. Bump `versionCode` per upload.

## Play Console notes

- Declare the foreground service type `microphone` (permission declaration + demo video); ads declaration: yes. Listing, data safety,
  design briefs: `store/`; policy: `PRIVACY_POLICY.md` (fill `[DATE]`/`[CONTACT EMAIL]`, host it publicly).
- Use real AdMob IDs in release only; never click your own live ads.

Architecture: `docs/ARCHITECTURE.md`.
