# VideoGrab for Android

VideoGrab is a native Android media downloader and local media toolkit. It accepts a video URL, identifies the source, analyzes available media formats, and downloads content when the source permits it and the user is authorized to save it.

## Current version

- Version: **3.8.0**
- Version code: **29**
- Application ID: `com.videograb.android`
- Minimum Android: 10 (API 29)
- Target Android: API 36
- Languages: Arabic and English

## Features

### Link analysis and downloads
- One URL field with explicit **Analyze** action.
- Source detection for YouTube, Facebook, Instagram, TikTok and other yt-dlp-supported sources.
- Video title, channel/uploader, duration and thumbnail when the source provides them.
- Available quality selection where the extractor exposes formats; other platforms use the best available source quality.
- Audio-only MP3 option where supported.
- Batch links, subtitles where provided by the source, duplicate checks and download progress.
- Public YouTube playlist import: analyze one playlist URL, review the available count, then queue every accessible video as an independent resumable job.
- Platform support is source- and network-dependent. It does not bypass logins, privacy, age restrictions, DRM or other access controls.

### Media library
- Index of downloaded and edited media saved through Android MediaStore.
- Video and image thumbnails, search, filters by media type/source and sorting by date, size or name.
- Open, share, remove from the index or delete the saved file.
- Library thumbnails are loaded asynchronously and cached in memory.

### Background download manager
- Persistent queue, concurrent downloads, per-download pause/cancel/retry and supported partial-file resume.
- Wi-Fi-only mode, battery-saver mode, speed limits and foreground notification controls.
- Notification action to pause the queue; in-app controls pause or resume all queued jobs.
- A bounded partial wake lock is held only while active transfers need CPU time.
- Android and device manufacturers can still restrict background work. Android 15+ applies time limits to data-sync foreground services; interrupted jobs are kept resumable where possible and may need the user to reopen the app and resume them.

### Timeline studio and media tools
- Timeline trim with preview of the selected segment.
- Crop presets, rotation, brightness, contrast, saturation and volume control.
- Export presets for smaller files, balanced quality or higher quality.
- Separate tools for compression, MP4/MKV conversion, MP3 extraction, merge, rotate, speed changes and GIF creation.
- Exports are saved as new files; source media is preserved.

## Project structure

- `MainActivity.java`: application navigation, link analysis, media library UI and queue controls.
- `Engine.java` and `ImpersonationInstaller.java`: yt-dlp runtime initialization and optional browser request compatibility.
- `DownloadService.java`: persistent foreground download queue and notification controls.
- `LibraryStore.java`: MediaStore persistence and library index.
- `DownloadScreenModel.java`: queue grouping, counters and download estimates.
- `LibraryCatalog.java` and `LibraryPlayer.java`: library filtering, favorites and playlist playback.
- `TimelineStudio.java` and `StudioPlan.java`: timeline editor UI and export settings.
- `ExtraMedia.java` and `LocalTools.java`: local media processing.
- `ci/`: reproducible engine packaging, build verification and update metadata tooling.

## Build and verification

GitHub Actions builds the APK/AAB, runs unit tests and Android lint, and performs an Android emulator media smoke test. Build outputs are attached to the `VideoGrab-delivery` workflow artifact.

For local builds use JDK 17, Gradle 8.13 and Android SDK 36:

```bash
gradle --no-daemon lintDebug testDebugUnitTest assembleDebug
```

The emulator smoke test additionally requires the Android emulator and packaged native runtime assets as configured in `.github/workflows/build.yml`.

## Signing and updates

The permanent production signing key is intentionally deferred during active development. Debug-signed APKs from different CI runners may have different certificates and cannot necessarily update one another in place. Delta preview files are not APK installers: the app must reconstruct the target APK and Android still enforces the signing-certificate match. Keep the full APK for clean installs and backups until the permanent signing key and in-app delta update path are validated end to end.

Never commit keystores, private keys, passwords or Firebase service credentials to this repository.

## Dependencies and compliance

- yt-dlp via youtubedl-android 0.18.1.
- FFmpeg via youtubedl-android 0.18.1.
- AndroidX Core, Firebase (optional configuration), Google Mobile Ads sample integration and Google Play Billing.

Review the upstream licenses and distribution obligations before distributing binaries. Download only media you own or are authorized to save, and follow the source platform's terms and applicable law.

## 3.3.0

- Expanded the media library with thumbnails, media filters, source filters and sorting.
- Connected downloaded videos directly to the timeline studio from the library.
- Added smaller/balanced/high-quality timeline export presets and bounded FFmpeg thread usage.
- Hardened foreground downloads with sticky service recovery, queue restoration, notification pause/resume actions, and a bounded partial wake lock.
- Removed unused duplicate save helpers and stale analysis state from the main activity.
- Added Android lint to the CI verification path.

## 3.4.0 (Build 24)

- Normalize recognized YouTube short/Shorts links and remove selected share tracking on known public video routes; preserve unknown parameters and signed/direct URLs.
- Retry temporary analysis network/server failures at most twice, with cancellable backoff and a 150-second overall analysis deadline.
- Resolve known same-platform public share redirects for eligible extraction failures; stop on access restrictions and rate limiting.
- Show specific Arabic/English failure categories, engine version, attempt count and a copyable redacted diagnostic report.
- Bundle stable yt-dlp 2026.12.12 with its pinned SHA-256; APK builds verify the checksum. Source restrictions still apply.

## 3.5.0 (Build 25)

- Detect public YouTube playlist URLs, extract all accessible non-live entries and add the complete playlist to the persistent download queue.
- Preserve per-video pause, resume, retry, duplicate detection, quality, scheduling and subtitle settings.
- Skip private, deleted, restricted and live entries with a visible skipped-item count; no login, DRM or access-control bypass is attempted.

## 3.6.0 (Build 26)

- Keep the download manager focused on active and actionable jobs.
- Remove completed jobs from the download and analysis views automatically after the file is saved.
- Show completed media exclusively in the dedicated downloaded-files library.

## 3.8.0 (Build 29)
- Side-by-side Video (MP4) and Audio (MP3) choices across single links, playlists and batches.
- Playlist preparation, duplicate detection and queue persistence run in the background.
- Queue rendering is limited to pages of 12 jobs per section; hidden screens are not rebuilt during downloads.

## 3.7.1 (Build 28)
- MP3 extraction and MP4 remuxing for supported sources.

## 3.7.0 (Build 27)

- Split download and library state decisions into dedicated presentation components.
- Add queue badges and separate active, paused/scheduled and attention sections.
- Show estimated download size and time before confirmation when metadata permits.
- Add favorites, visible-media playlist playback, resume progress and missing-file cleanup.
- Organize new downloaded media into source folders under the selected VideoGrab folder.


## 3.9.1 (Build 32) — reliability and library improvements

- Keep completed playlist entries in the persisted playlist queue so playlist totals and completion percentages remain stable after each item finishes and after app restarts.
- Add a playlist-level **Retry failed** action that retries only jobs whose state is `failed`; completed and canceled items are not restarted.
- Replace the fixed 60-item media-library ceiling with incremental 60-item pages. Search, filters and sorting reset the visible page.
- Existing download speed, ETA, per-job pause/resume, global queue controls and storage preflight checks are retained; no duplicate versions of these features were added.

### Validation notes

- The release version is bumped to 3.9.1 / versionCode 32.
- CI and emulator startup checks must pass before release.
- Permanent production signing remains dependent on the owner's private keystore and GitHub Actions secrets. No signing key or credentials are added to source control.
- Physical-device storage pressure and high-volume download stress tests still require representative Android devices.


### Scope note
- Backup and restore functionality was intentionally removed from the 3.9.1 scope; storage overview remains available independently.
