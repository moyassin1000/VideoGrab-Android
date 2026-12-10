# Android browser-impersonation build provenance

The cross-compilation recipe in `ci/build-impersonate.sh` is adapted for VideoGrab's app-assets layout from the public Sieve Android project's `engine/build-impersonate/build.sh`, pinned at commit `9058614e4693f36d2f7fe305161783f35bbfce8b`.

Upstream: https://github.com/Massivemiike/sieve-android
Upstream license: GNU GPL version 3. The corresponding license text is included as `ci/licenses/GPL-3.0.txt`.

The generated Android bundle contains separately licensed components; their license texts are generated into `app/src/main/assets/licenses/IMPERSONATE_LICENSES.txt` during CI and included in the APK. The bundle is not downloaded or executed from a third-party server at runtime.
