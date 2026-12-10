# VideoGrab delivery files

Every successful Android build now produces a `VideoGrab-delivery` artifact containing:
- The complete universal APK.
- ABI-specific APKs for arm64-v8a, armeabi-v7a and x86_64.
- The AAB (unsigned while production signing is deferred).
- A compact delta preview and JSON verification metadata when a previous build artifact is available.

The delta preview is a patch, not an APK and not something Android can install directly. It is reconstructed by the in-app `DeltaPatch` code into the target APK. Android then requires the target APK to have the same signing certificate as the installed app. Until the permanent signing key is configured, debug builds may have different certificates, so the workflow labels the preview as non-installable when certificates differ.

Once the permanent signing key is configured, the existing `ci/update_manifest.py` and `UpdateCenter` publish and consume the real per-ABI delta updates. Users then download only the matching patch; the app reconstructs and verifies the APK before asking Android to install it. The complete APK remains available as a fallback and for clean installs.
