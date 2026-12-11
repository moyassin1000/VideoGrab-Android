# VideoGrab for Android

VideoGrab is a native Android media downloader and local media toolkit. It accepts a video URL, identifies the source, analyzes available media formats, and downloads content when the source permits it and the user is authorized to save it.

## Current version

- Version: **3.3.2**
- Version code: **24**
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
- Platform support is source- and network-dependent. It does not bypass logins, privacy, age restrictions, DRM or other access controls.

### Media library
- Index of downloaded and edited media saved through Android MediaStore.
- Video and image thumbnails, search, filters by media type/source and sorting by date, size or name.
- Open, share, remove from the index or delete the saved file.
- Library thumbnails use a byte-bounded memory cache, one low-priority worker and Android memory-pressure cleanup.
- The media library uses a recycled Android grid, creating views and requesting thumbnails for visible cells instead of building a view for every saved file; there is no fixed 60-item display cap.

### Background download manager
- Persistent queue, concurrent downloads, per-download pause/cancel/retry and supported partial-file resume.
- Wi-Fi-only mode, battery-saver mode, speed limits and foreground notification controls.
- Notification action to pause the queue; in-app controls pause or resume all queued jobs.
- A bounded partial wake lock is held only while active transfers need CPU time.
- Download concurrency adapts to memory class, processor count, battery saver and thermal status; fast mode also reduces fragment concurrency on constrained devices.
- Queue progress and notification updates are throttled to avoid unnecessary background writes and wakeups.
- Android and device manufacturers can still restrict background work. Android 15+ applies time limits to data-sync foreground services; interrupted jobs are kept resumable where possible and may need the user to reopen the app and resume them.

### Timeline studio and media tools
- Timeline trim with preview of the selected segment.
- Crop presets, rotation, brightness, contrast, saturation and volume control.
- Export presets for smaller files, balanced quality or higher quality.
- Separate tools for compression, MP4/MKV conversion, MP3 extraction, merge, rotate, speed changes and GIF creation.
- FFmpeg encoder threads are capped according to device resources, and concurrent FFmpeg processes/readers are bounded.
- Exports are saved as new files; source media is preserved.

## Project structure

- `MainActivity.java`: application navigation, link analysis, media library UI and queue controls.
- `Engine.java` and `ImpersonationInstaller.java`: yt-dlp runtime initialization and optional browser request compatibility.
- `DownloadService.java`: persistent foreground download queue and notification controls.
- `LibraryStore.java`: MediaStore persistence and library index.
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

## 3.3.2

- Added device-aware limits for parallel downloads, yt-dlp fragments and FFmpeg encoder threads.
- Added a byte-bounded thumbnail cache, a single low-priority thumbnail worker and Android memory-pressure cleanup.
- Changed the media library to incremental loading so large libraries do not create hundreds of thumbnail views at once.
- Bounded concurrent FFmpeg processes and their output-reader threads.
- Reduced unnecessary queue persistence and notification refreshes while downloads are active.
- Added resource-policy unit tests and pull-request build, lint, emulator and media-smoke validation.
