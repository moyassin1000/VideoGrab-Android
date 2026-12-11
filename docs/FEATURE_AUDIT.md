# VideoGrab feature audit and module map

Audit scope: repository default branch at the time of this commit, including the Android application source, manifest, unit tests, instrumentation smoke runner, and GitHub Actions workflow.

## User-requested features: implementation status

### 1. Media library — already implemented

- `LibraryStore` writes completed media into Android MediaStore under the app's Download folder and maintains a lightweight JSON index in app preferences.
- `MainActivity` renders the library with search, media/source filters, sorting, thumbnails, saved-file count and total size.
- Items can be opened, shared, removed from history, or deleted from device storage.
- Video items can be opened in the timeline studio or quick media tools.
- The app uses MediaStore content URIs; it does not require broad storage access.

Relevant files: `LibraryStore.java`, `MainActivity.java`, `MediaIdentity.java`.

### 2. Background download manager — already implemented

- `DownloadService` is a user-visible foreground service with a persistent queue.
- Queue state is saved across process restarts; interrupted `running` jobs are restored to the queue and yt-dlp uses `--continue` for partial files.
- The UI supports queue status, progress, speed/ETA, pause, resume/retry, cancel/discard and removal of completed entries. Temporary network failures use a bounded exponential retry policy (up to six retries), preserve yt-dlp partial files, and wait for a validated internet connection before resuming. Wi-Fi-only jobs remain paused until an allowed Wi-Fi connection is available.
- Notifications expose current activity and a Pause all action.
- Existing controls include Wi-Fi-only downloads, a configurable parallel-job limit, battery-saver behavior, rate limiting, and optional subtitle retrieval.
- The service acquires a bounded partial wake lock only while work is active and releases it when idle.
- The current scheduled-download feature is deliberately a reminder: when a scheduled time is reached it prompts the user to open VideoGrab; it does not silently start a download while the app is closed.

Relevant files: `DownloadService.java`, `MainActivity.java`, `ScheduleReceiver.java`, `ScheduleRules.java`, `BatchLinks.java`.

Android platform note: the current implementation uses a `dataSync` foreground service. Android's current guidance recommends User-Initiated Data Transfer jobs for eligible long-running, user-started transfers on Android 14 and later. Android 15/16 impose additional foreground-service and job quota rules. A future migration should be designed and tested as a separate reliability change; do not add a second competing download engine.

### 3. Video studio and quick media tools — already implemented

- `TimelineStudio` provides source preview, start/end selection, crop ratio, rotation, brightness, contrast, saturation, volume and export quality.
- Export uses the bundled FFmpeg engine and writes the result through `LibraryStore`.
- `ExtraMedia` and `LocalTools` already cover quick media operations such as trimming, mute, audio extraction, frame capture, conversion/compression, GIF creation and multi-file merge.
- The editor and quick tools share the existing output/library path; a duplicate editor pipeline is not needed.

Relevant files: `TimelineStudio.java`, `StudioPlan.java`, `ExtraMedia.java`, `LocalTools.java`, `LibraryStore.java`.

## Validation already present

- `LibraryStoreTest`: MIME mapping for common saved media.
- `StudioPlanTest`: edit-plan validation, quality presets and filter composition.
- `ScheduleRulesTest`: scheduled-time and subtitle-language rules.
- `MediaSmokeRunner`: FFmpeg startup, generated test media, merge/decode checks, timeline export, rotation/speed/GIF and silent-video edit.
- `ci/smoke.sh`: emulator startup/navigation, language toggle, analysis-button gate and main tab checks.
- `lintDebug` and `testDebugUnitTest` run in GitHub Actions.

The latest successful validation for the recovery and media-grid implementation was Build 22 / app version 3.3.0. The next package increments to Build 23 / app version 3.3.1. Its logs report successful lint/test Gradle tasks, successful emulator startup/navigation and manual-analysis gate, and `MEDIA_SMOKE_PASS`.

## Cleanup decision

The media library, background queue and video tools were already connected to the app. The library now presents saved media as a responsive thumbnail grid. Background downloads distinguish internet loss, Wi-Fi-only waiting and transient server/transport errors; they preserve partial files and retry temporary failures with bounded exponential backoff. No rename feature was added because the user wants renaming to remain available through the phone's file manager.

No platform-specific extraction options or downloader engine logic were changed. The confirmed working YouTube, Facebook, Instagram and TikTok flows remain on the same yt-dlp engine and request configuration.

## Follow-up engineering items (not silently claimed as complete)

1. Evaluate a JobScheduler User-Initiated Data Transfer implementation for Android 14+ while preserving the existing queue and yt-dlp execution semantics.
2. Add device-level tests for real queue pause/resume and MediaStore library deletion; current smoke coverage is not a substitute for testing long downloads on a physical phone.
3. The grid currently shows the first 60 filtered records; pagination or incremental loading remains a possible future enhancement.
4. Replace native switches with AppCompat SwitchCompat controls and keep lint output clean on the next CI run. Build 22 reported three switch-style warnings; no unused-class finding was reported in the captured lint output.
5. Keep release signing deferred until the user is ready to restore the permanent signing key. A delta patch is not directly installable; Android still requires the reconstructed APK to match the installed app's signing certificate.
