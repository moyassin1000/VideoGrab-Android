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

The latest previously validated package is Build 23 / app version 3.3.1. The device-resource and recycled-library changes are being prepared as Build 24 / app version 3.3.2 on the `perf/lightweight-device-budget` branch. Build 24 must pass lint, unit tests, emulator startup/navigation and `MEDIA_SMOKE_PASS` before it is considered validated; physical-device memory, heat and long-download behavior still require testing.

## Cleanup decision

The media library, background queue and video tools were already connected to the app. The library presents saved media in a recycled Android GridView. It can display all indexed records without a fixed 60-item cap while reusing visible cells and loading thumbnails asynchronously. Background downloads distinguish internet loss, Wi-Fi-only waiting and transient server/transport errors; they preserve partial files and retry temporary failures with bounded exponential backoff. No rename feature was added because the user wants renaming to remain available through the phone's file manager.

No platform-specific extraction options or downloader engine logic were changed. The confirmed working YouTube, Facebook, Instagram and TikTok flows remain on the same yt-dlp engine and request configuration.

## Follow-up engineering items (not silently claimed as complete)

1. Evaluate a JobScheduler User-Initiated Data Transfer implementation for Android 14+ while preserving the existing queue and yt-dlp execution semantics.
2. Add device-level tests for real queue pause/resume and MediaStore library deletion; current smoke coverage is not a substitute for testing long downloads on a physical phone.
3. Run Build 24 CI and review the generated APK/AAB artifacts before installing on the physical phone.
4. Measure memory, CPU, thermal status and battery during library browsing, concurrent downloads, FFmpeg export and a long-running download; tune only from measured device behavior.
5. Keep release signing deferred until the user is ready to restore the permanent signing key. A delta patch is not directly installable; Android still requires the reconstructed APK to match the installed app's signing certificate.

## Performance guardrails added for Build 24

- ResourcePolicy centralizes conservative limits using Android memory class, processor count, battery saver, power saver and thermal status.
- The media library uses a recycled GridView, a weighted thumbnail cache capped at 6 MiB, a single low-priority thumbnail worker and memory-pressure cache eviction.
- Preview images are decoded to a device-dependent maximum dimension and the compressed preview payload is capped at 2 MiB.
- Download concurrency is capped at one job on low-memory/two-core devices, two on mid-range devices and at most the user's selected limit (up to three) on higher-capacity devices. Battery saver, power saver or moderate thermal pressure caps new work at one job.
- yt-dlp fragment concurrency and FFmpeg encoder threads are reduced on constrained devices. FFmpeg process readers and active processes are bounded.
- Queue checkpoints are written immediately on state transitions and otherwise at most every ten seconds; notification refreshes are throttled to five seconds unless state changes.
- These are code-level safeguards, not a claim that every phone has passed physical-device performance testing.
