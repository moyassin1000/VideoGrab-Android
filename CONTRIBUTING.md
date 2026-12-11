# Contributing to VideoGrab

## Source conventions
- Keep Android UI work on the main thread and media/network work on a worker or service.
- Keep media writes routed through `LibraryStore.save` so MediaStore pending-state handling and the library index stay consistent.
- Keep long-running downloads inside `DownloadService`; do not move extraction into `MainActivity`.
- Keep timeline export options in immutable `StudioPlan` values and route rendering through `TimelineStudio`.
- Preserve the application ID and do not change signing identity during development.
- Do not commit generated APK/AAB files, keystores, private keys, passwords or local Firebase configuration.

## Before merging
Run:
```bash
gradle --no-daemon lintDebug testDebugUnitTest assembleDebug
```
For media changes, also run the Android emulator smoke test configured in `.github/workflows/build.yml`. Verify a real device for background behavior, storage access and platform extraction; emulator success alone does not establish source compatibility.
