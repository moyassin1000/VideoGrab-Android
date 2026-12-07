# VideoGrab Android • 1.0.1
Native Android app with a single smart HTTPS link input, Arabic/English dark interface, platform detection, yt-dlp analysis, selected video resolution or MP3, download progress, cancel, sharing and MediaStore Downloads history. Android 10+. Use only for content you own or are authorized to download under applicable platform rules. No login, private-content bypass or DRM bypass. Source detection does not guarantee extraction. Some platforms restrict downloading; support depends on the bundled engine and network. One foreground UI task at a time; no background-service guarantee. Quality options are upper bounds, not guaranteed resolutions. No ads or payments. Debug APK is for testing; release bundle requires a persistent private signing key before distribution. This prototype has not been device-tested. 
## Build
GitHub Actions runs unit tests, creates a debug APK and unsigned release AAB. Requires JDK 17, Gradle 8.13, Android SDK 36.
## Dependencies
yt-dlp via youtubedl-android and FFmpeg (0.18.1). https://github.com/yausername/youtubedl-android (GPL-3.0); https://github.com/yt-dlp/yt-dlp. Review upstream license/source-distribution obligations before distributing binary builds. No claim of affiliation with named platforms.

Version 1.0.1 adds visible analysis status beside the input, request cancellation, timeout handling and readable engine errors. GitHub prereleases expose separate debug APK and unsigned AAB files. The bundled engine is unchanged; actual platform compatibility still requires device tests.

## 1.1.0
Animated branded intro, improved dark UI, Arabic/English labels and RTL, language and fast mode settings, engine warm-up, FFmpeg initialized only for downloads, up to 4 concurrent fragments in fast mode (supported fragmented streams only), and visible transfer speed. Actual speed and extractor compatibility depend on source and connection. No device benchmark yet.

## 1.2.0
Automatic analysis after link entry settles, single-line stage milestones (not measured network percentage), title/uploader/duration/thumbnail when available, actual reported YouTube resolution options and source-best selection for other platforms without intentional quality reduction. Preview opens original source for playback; image retrieval may fail independently. Download remains permission-gated. Device tests pending.

## 1.3.0
Quality buttons, nonblocking thumbnail retrieval, searchable media library with size/source/quality details for newly downloaded files, confirmed delete or remove from history, local exact-link and selected-quality duplicate detection, cancellation during MediaStore copying, and final 100% only after saving. Existing history remains compatible. Different aliases of the same source URL are not deduplicated. Device tests pending.

## 2.0.0
Foreground data-sync service, up to two jobs, persistent queue, pause/resume/retry for resumable sources, Wi-Fi-only setting, notifications, home/queue/tools/files/settings navigation, local trim (keyframe-aligned), mute, M4A extraction and JPG frame export on compatible Android codecs. No full device test yet; Android background time limits apply. Jobs interrupted by OS termination require manual resume. Source restrictions and network limitations still apply. Monetization, full re-encoding and production signing are separate follow-up work.

## 2.0.1
Adds opt-in demo AdMob banner (Google sample IDs only), Google Play Billing product queries/purchase flow for `remove_ads` and `premium_monthly`, restore and acknowledgement. Real billing needs products configured and a Play test track; entitlement verification is client-only prototype and needs server verification before production. Adds appearance modes, clipboard suggestion with user confirmation, native player, canonical extractor-ID deduplication, and experimental FFmpeg local compression/conversion/merge (compatible inputs for stream-copy merge). FFmpeg executable and codec support depend on packaged binaries/device. No live ads or Firebase collection enabled. Production signing config accepts external environment variables; never commit keystores or passwords. Firebase still requires a project configuration, consent and integration; no telemetry is claimed. Fixed signing and actual service/device tests pending.

## 2.0.2
Estimated size shown when extractor supplies usable data (approximate only), conservative storage guard, battery saver limits parallel jobs and fragments, configurable subfolder under Android Downloads, manual release update link. Firebase analytics and Crashlytics included; optional `VG_FIREBASE_JSON_B64` config, collection disabled by default with user opt-in. Production signing optional via GitHub Secrets `VG_KEYSTORE_B64`, `VG_STORE_PASSWORD`, `VG_KEY_ALIAS`, `VG_KEY_PASSWORD`; without them outputs are debug APK and unsigned AAB. Never post credentials publicly. No real Firebase project, signing key or ad account configured. No live platform/device speed tests. Play policy review required before publishing.

## 2.0.3 stability
Activity destruction invalidates analysis callbacks, cancels pending work and avoids posting to dead views; process cancellation runs outside the UI thread and queue lock; foreground service startup errors pause the queued job instead of crashing. CI verifies APK signature and package, installs the selected output on an Android 14 emulator and checks cold launch, tabs, language switching and relaunch against crash logs before publishing. This is a smoke test, not exhaustive physical device or real network media verification. Release uploads are retryable; build artifacts remain available if release publication fails.

## 2.0.4
Official stable yt-dlp update attempted before the first real analysis/download per process, with a 24-hour successful-check cooldown, serialized initialization, fallback to installed engine on update failure. The GitHub-distributed test build uses this updater; review Play dynamic-code policies before distributing it there. Audio downloads explicitly select bestaudio/best, and error summaries prioritize the actual ERROR line rather than preceding age warnings. New unit tests verify error extraction and URL redaction. Real YouTube and other network downloads remain subject to source availability and permission; device playback/download tests are still needed.
