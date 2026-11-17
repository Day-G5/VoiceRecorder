# Google Play Data Safety and Declarations (draft)

Use this as a worksheet when filling in the Play Console forms. Google's definitions take precedence. Recheck the form against the current Play Console help pages before submitting.

Key Play definitions used below:
- "Collected" means data is transmitted off the device to the developer or a third party. Data that stays on the device is not "collected."
- "Shared" means transferred to a third party.

## 1. Data collected and shared

Voice Recorder itself collects no personal data. Recordings, their metadata, favourites and settings stay on the device in app-private storage. The Google AdMob SDK (ads) collects some data on the device. Answer as follows, following Google's AdMob data-disclosure guidance:

| Data type (Play category) | Collected | Shared | Purpose | Notes |
|---|---|---|---|---|
| Device or other IDs (advertising ID) | Yes | Yes | Advertising or marketing | Collected and shared by AdMob for ads and measurement. Resettable by the user in Android settings. |
| Approximate location | Yes (AdMob, derived from IP address) | Yes | Advertising or marketing | This is the ad SDK only. The app itself does not use location. |
| App interactions | Yes | Yes | Advertising or marketing | Ad interactions as reported by AdMob. |

Data NOT collected by the developer:
- Audio recordings and voice or sound data. Recordings are made and kept on the device and are not transmitted to the developer or any third party. Audio leaves the device only when the user shares or exports it.
- Recording metadata, favourites and settings (stored only on the device).
- Contacts, messages, photos, files, and installed apps.
- Personal info, account info, financial info, health info.
- Purchase details (Google Play Billing processes the "Remove ads" purchase; the developer does not receive payment details).

Declare "No" for the developer collecting personal info. Declare the ad SDK data above, because it is collected by a third-party SDK integrated in the app. Confirm in the merged manifest that no audio data is sent by any SDK other than AdMob.

## 2. Data encrypted in transit

Answer for the data the app transmits off the device: "Yes, all data is encrypted in transit." Confirm that AdMob and Play Billing are called over HTTPS before submitting. If any endpoint is plain HTTP, change the answer. Note that user-initiated shares are sent by the receiving app, not by Voice Recorder.

## 3. Data deletion

- Users can delete individual recordings in the app at any time.
- Uninstalling the app removes its data on the device, including recordings and the database.
- Developer-side deletion: not applicable, because the developer does not store user data. Advertising data is handled by Google under its own policies, and users can reset or delete their advertising ID in Android settings.

## 4. Account

- Does the app allow account creation? No.
- Does the app provide a way to request account deletion? Not applicable. No accounts exist.

## 5. Play Console declarations

### Ads declaration

- Does the app contain ads? Yes.
- Ads are shown through Google AdMob: a banner on the recording list and an occasional full-screen interstitial. Interstitials are never shown while recording and are capped at most once after every third saved recording.
- Google UMP consent is used where required.

### Target audience and content

- Suggested target age group: 13 and over (general audience).
- Do not designate the app as primarily directed at children. Do not opt into the Designed for Families program.
- Keep AdMob child-directed treatment set to "no" (not child-directed).

### In-app purchases

- Contains in-app purchases: Yes. One-time "Remove ads" purchase (product id remove_ads) through Google Play Billing.

### Permissions declarations

Declared and used:
- RECORD_AUDIO (microphone access for recording, requested when the user starts a recording).
- POST_NOTIFICATIONS (recording notification with pause and stop controls).
- FOREGROUND_SERVICE and FOREGROUND_SERVICE_MICROPHONE (recording continues with the screen off or the app in the background).
- WAKE_LOCK (keeps the device awake during a recording).
- INTERNET (ads and the one-time purchase only).
- com.android.vending.BILLING (Remove ads purchase).
- Added by libraries in the merged manifest (verify in the release build): com.google.android.gms.permission.AD_ID and ACCESS_ADSERVICES_AD_ID / ATTRIBUTION / TOPICS (AdMob; declare the Advertising ID in Play Console's Ads ID question as used for advertising).

Not used, and must not be declared:
- Location, contacts, camera, storage and media permissions (READ_MEDIA_AUDIO, READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE).
- MANAGE_EXTERNAL_STORAGE ("All files access") and QUERY_ALL_PACKAGES.

Check the merged manifest before submission. If any "not used" permission is present, remove it or justify it.

### Foreground service declaration (Play Console)

The app declares a foreground service of type "microphone". Play Console asks for a use-case video and a justification. Suggested text:

> Voice Recorder lets the user start an audio recording from the app or the quick-settings tile. The foreground service of type microphone keeps that recording running while the screen is off or the app is in the background. A persistent notification shows the recording state with pause and stop controls. The service runs only while the user's recording is in progress and stops when the user taps stop. The app does not record in the background without a user-started recording.

Demo video (suggested): start a recording from the quick-settings tile, lock the screen, wait 15 seconds, unlock, show the notification controls, and stop the recording.

### FOREGROUND_SERVICE_MICROPHONE permission declaration (Play Console)

Suggested declaration text for the Play Console permission declaration form:

> Our app uses the FOREGROUND_SERVICE_MICROPHONE permission to continue a user-started audio recording while the app is in the background or the screen is off. The recording is started by the user in the app or from the quick-settings tile, is visible through an ongoing notification with pause and stop controls, and ends when the user stops it. We do not use the microphone in the background without a recording the user started.

## 6. Permissions rationale (for the Play Console and reviewers)

- Record audio: the core feature. Recording starts only when the user starts it.
- Notifications, foreground service and wake lock: keep a user-started recording running and show its controls.
- Internet: load ads and process the one-time purchase. Recording and playback work without the internet.
- Billing: the one-time "Remove ads" purchase.
- No location, contacts, camera, storage or media permissions.

## 7. Store listing requirements

- Privacy policy URL: the published version of PRIVACY_POLICY.md. Fill in [CONTACT EMAIL] and [DATE] first.
- App access: no login needed; all features are available without an account.
- Ads: declared (see above).
- Contact details: use the placeholder contact address (support@example.com) until the real one is set.
