#!/usr/bin/env bash
set -euo pipefail
pkg=com.videograb.android
mkdir -p smoke-results
trap 'adb logcat -d -v threadtime > smoke-results/logcat.txt || true; adb shell screencap -p /sdcard/vg-smoke.png >/dev/null 2>&1 && adb pull /sdcard/vg-smoke.png smoke-results/screen.png >/dev/null 2>&1 || true' EXIT
adb install -r "$SMOKE_APK"
adb shell pm clear "$pkg"
adb logcat -c
adb shell am start -W -n "$pkg/.MainActivity" | tee smoke-results/start.txt
grep -q 'Status: ok' smoke-results/start.txt
sleep 7
assert_alive() {
  adb shell pidof "$pkg" | grep -Eq '[0-9]+'
  adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity|ResumedActivity' | grep -q "$pkg"
  adb logcat -b crash -d > smoke-results/crash.txt
  if grep -q "$pkg" smoke-results/crash.txt; then cat smoke-results/crash.txt; exit 1; fi
}
assert_alive
dump_ui() {
  adb shell uiautomator dump /sdcard/vg-ui.xml >/dev/null
  adb pull /sdcard/vg-ui.xml smoke-results/ui.xml >/dev/null
}
tap_text() {
  dump_ui
  coords=$(python3 - "$1" <<'PY'
import sys,re,xml.etree.ElementTree as E
root=E.parse("smoke-results/ui.xml")
for n in root.iter("node"):
    if n.attrib.get("text")==sys.argv[1]:
        p=list(map(int,re.findall(r"\d+",n.attrib["bounds"])))
        print((p[0]+p[2])//2,(p[1]+p[3])//2)
        break
else: raise SystemExit("Missing control: "+sys.argv[1])
PY
)
  adb shell input tap $coords
  sleep 1
  assert_alive
}
dump_ui
grep -q 'VideoGrab' smoke-results/ui.xml
tap_text '↓ Queue'
tap_text '✂ Tools'
tap_text '▣ Files'
tap_text '⌂ Home'
tap_text 'عربي'
tap_text 'EN'
adb shell am force-stop "$pkg"
adb shell am start -W -n "$pkg/.MainActivity" | tee smoke-results/relaunch.txt
sleep 5
assert_alive
echo "Startup, navigation, Arabic/English toggle and relaunch passed."
