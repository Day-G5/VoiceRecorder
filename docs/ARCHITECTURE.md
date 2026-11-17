# Architecture

Single-module Android app (Kotlin, Compose, minSdk 26). Same conventions as UnitConverter: manual DI (`AppContainer`), no
ViewModels, Room or navigation library; the activity handles configuration changes itself. All logic that can be pure
Kotlin lives in `core/` and is unit tested on the JVM.

```
com.dextral.recorder
├── RecorderApp / AppContainer   lazy singletons: Prefs, RecordingsRepository, BillingManager, AdsManager; starts crash recovery
├── MainActivity                 permissions, "start recording" intent (QS tile), consent/ads, interstitial trigger
├── core/   (pure JVM, tested)
│   ├── QualityPreset            M4A 64/128/256 kbps, WAV
│   ├── RecordingNames           default names, sanitising, uniqueness, ".part" naming
│   ├── Adts / AdtsReader        write ADTS headers, read frames back (tolerates a truncated tail), AudioSpecificConfig
│   ├── Wav                      header build/parse, length recovery
│   ├── Recovery                 plan(): which ".part" files to recover or discard
│   ├── TrimMath                 range clamping/min length, PCM byte ranges, timestamp shifting
│   └── Library                  search/sort/filter, duration and size formatting
├── audio/
│   ├── Sinks.kt                 PcmSink: WavSink, AacSink (MediaCodec AAC-LC -> ADTS frames)
│   ├── RecorderEngine           AudioRecord thread, pause = really stops the mic, level meter
│   └── Files.kt                 AudioFiles: ADTS->M4A mux, WAV header fix, recoverAll, durations, trim (M4A and WAV)
├── service/
│   ├── RecorderService          foreground service (type microphone), notification, audio focus, wake lock
│   ├── RecorderState            StateFlow/SharedFlow bridge service -> UI
│   └── RecordTileService        quick-settings tile
├── data/   Prefs (quality, sort, favourites), RecordingsRepository (list, rename, delete, MediaStore/SAF export)
├── ads/ billing/                AdMob + UMP + interstitial policy; Play Billing "remove ads" (copied from UnitConverter)
└── ui/                          AppRoot (tabs + overlays), Record, Library, Player, Trim, Settings, Theme
```

## Recording pipeline and crash safety

`AudioRecord` (mono, 16-bit, 44.1 kHz) -> `PcmSink` -> file in `filesDir/recordings/<name>.part.<aac|wav>`.

- **WAV**: header written first with zero sizes, PCM appended and flushed about once a second; the header is patched on stop.
- **AAC**: `MediaCodec` encodes to AAC-LC and every frame is appended with an ADTS header. ADTS is a stream format: there is no
  index at the end (unlike M4A, whose `moov` box only exists after `MediaMuxer.stop()`), so a killed process leaves a file that is
  valid up to the last complete frame. On stop, `AudioFiles.adtsToM4a` remuxes the frames into M4A with `MediaMuxer` (no re-encode).
- **Recovery**: on every process start `RecorderApp` calls `RecordingsRepository.recover()`. `Recovery.plan` maps each `.part`
  file to a target name `<base> (recovered).<ext>` (or discards files with no usable audio); WAV headers are fixed from the file
  length, ADTS is remuxed (a truncated last frame is dropped). A part file the service is writing right now is registered in
  `RecordingsRepository.activeParts` before it is created and never recovered. A file that cannot be recovered is renamed
  `.unreadable.*`, never deleted.
- Worst-case loss on a hard kill: the last second of audio (the flush interval).

## Service and interruptions

`RecorderService` is started with `startForegroundService` from the foreground UI and calls `startForeground` (type `microphone`)
immediately. It is `START_NOT_STICKY`: the system never restarts it silently, so the mic can never reopen without the user. It holds
a partial wake lock (12 h cap) and an audio-focus request. Losing focus (phone call, other app) auto-pauses; it never auto-resumes.
The notification offers Pause/Resume and Stop and shows the elapsed time (updated each second). Stopping saves on a worker thread
(state `SAVING`), then emits `Saved`, which refreshes the list and triggers the interstitial policy.

The QS tile cannot start a microphone foreground service itself on Android 12+, so an idle tap opens the app with
`ACTION_START_RECORDING`, which handles the permission prompt and starts the service; a tap while recording stops it.

## Playback, trim, export

- Player: `MediaPlayer`, speed via `PlaybackParams` (applied only while playing, since setting it while paused can start playback).
- Trim: M4A uses `MediaExtractor` + `MediaMuxer` (copies encoded samples, cut lands on a ~23 ms frame boundary). WAV is a byte-range
  copy with a new header. Output is always a new file `<name> (trim).<ext>`.
- Export: Android 10+ inserts into `MediaStore.Audio` with `RELATIVE_PATH = Music/Recordings` (no permission). Android 8-9 would need
  `WRITE_EXTERNAL_STORAGE` for that, so those versions use the system "create document" picker instead. Share uses a `FileProvider`.

## Monetisation

Banner on the Recordings tab only. `InterstitialPolicy(3)`: the service counts each saved recording (`AdsManager.countSavedRecording`);
when the activity is visible, idle and the count is >= 3, one interstitial is shown and the counter resets. Never while recording,
never when ads are removed. Debug builds use Google test IDs; release IDs come from Gradle properties (see README).
