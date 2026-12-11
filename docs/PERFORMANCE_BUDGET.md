# VideoGrab performance budget and acceptance checks

The app must remain responsive on low- and mid-range Android phones. Performance is a release gate, not an optional polish task.

## Runtime safeguards

- Determine the Android memory class and available processor count at runtime.
- Use a recycled GridView so only visible media cells are created and rebound; the library must have no fixed 60-item cap.
- Keep thumbnail decoding on one low-priority worker with a bounded task queue.
- Bound the bitmap cache by allocated bytes (1–6 MiB, based on memory class), not by item count; evict it when Android reports memory pressure.
- Decode the link-preview image to at most 480 px on devices with a memory class of 128 MiB or less, otherwise at most 720 px; reject preview payloads above 2 MiB.
- Limit active downloads to one on low-memory/two-core devices, two on mid-range devices and at most three on higher-capacity devices. The user's selected parallel limit remains an upper bound.
- Force one active download when battery saver, system power saver or moderate-or-higher thermal pressure is active.
- Limit yt-dlp fragment concurrency to 1/2/4 based on device capacity; cap FFmpeg encoding threads to 1 or 2.
- Bound simultaneous FFmpeg processes and output readers.
- Persist queue progress at most every 10 seconds unless a job state changes; refresh the foreground notification at most every 5 seconds unless state changes.
- Avoid reparsing the saved-media index during every queue poll; cache the library count and byte total, and reload the index only when media changes. Poll the UI queue every 2.5 seconds while work is active and every 10 seconds while idle.

## Release validation

Every performance-related change must pass:

1. `gradle --no-daemon lintDebug testDebugUnitTest assembleDebug`.
2. The Android emulator startup and media smoke tests in GitHub Actions.
3. Library browsing with at least 500 indexed media entries, confirming GridView recycles cells, loads thumbnails for visible items, and does not create one view per saved file.
4. Download tests at 1, 2 and 3 parallel jobs where the device permits them; verify low-memory, power-save and thermal restrictions reduce concurrency.
5. FFmpeg compression, merge and timeline export tests; confirm no more than the device policy's configured thread/process limits are used.
6. Physical-device checks for responsiveness, memory growth, CPU usage, temperature and battery drain during a long download and while browsing the library.

## Acceptance rule

Do not describe the app as lightweight or performance-validated solely because the code contains limits. The build and emulator checks must pass, and the final physical-device checks must be completed on the user's phone. If any of these checks cause noticeable lag, excessive heat, sustained memory growth or abnormal battery drain, the release is not accepted until corrected.
