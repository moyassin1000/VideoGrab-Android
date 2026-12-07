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
  adb shell pidof "$pkg" > smoke-results/pid.txt
  grep -Eq '[0-9]+' smoke-results/pid.txt
  adb shell dumpsys activity activities > smoke-results/activities.txt
  grep -E 'mResumedActivity|topResumedActivity|ResumedActivity' smoke-results/activities.txt | grep "$pkg" >/dev/null
  adb logcat -b crash -d > smoke-results/crash.txt
  adb logcat -b events -d -s am_anr am_crash > smoke-results/anr.txt
  if grep -q "$pkg" smoke-results/crash.txt smoke-results/anr.txt; then cat smoke-results/crash.txt smoke-results/anr.txt; exit 1; fi
}
dump_ui() {
  for attempt in 1 2 3 4; do
    adb shell uiautomator dump /sdcard/vg-ui.xml >/dev/null
    adb pull /sdcard/vg-ui.xml smoke-results/ui.xml >/dev/null
    if grep -Fq "Pixel Launcher isn't responding" smoke-results/ui.xml; then
      echo "Recovering from unrelated Pixel Launcher ANR; app crash checks remain mandatory."
      cp smoke-results/ui.xml smoke-results/launcher-anr.xml
      coords=$(python3 - <<'PY'
import re,xml.etree.ElementTree as E
for n in E.parse("smoke-results/ui.xml").iter("node"):
    if n.attrib.get("resource-id")=="android:id/aerr_close":
        p=list(map(int,re.findall(r"\d+",n.attrib["bounds"])))
        print((p[0]+p[2])//2,(p[1]+p[3])//2)
        break
else: raise SystemExit("Launcher close button missing")
PY
)
      adb shell input tap $coords
      adb shell am start -W -n "$pkg/.MainActivity" 
      sleep 4
    elif grep -Fq 'package="com.videograb.android"' smoke-results/ui.xml; then
      return 0
    else
      sleep 3
    fi
  done
  echo "Could not obtain VideoGrab UI"
  cat smoke-results/ui.xml
  return 1
}
tap_text() {
  dump_ui
  coords=$(python3 - "$1" <<'PY'
import sys,re,xml.etree.ElementTree as E
root=E.parse("smoke-results/ui.xml")
for n in root.iter("node"):
    if n.attrib.get("text")==sys.argv[1] and n.attrib.get("package")=="com.videograb.android":
        p=list(map(int,re.findall(r"\d+",n.attrib["bounds"])))
        print((p[0]+p[2])//2,(p[1]+p[3])//2)
        break
else: raise SystemExit("Missing control: "+sys.argv[1])
PY
)
  adb shell input tap $coords
  sleep 2
  dump_ui
  assert_alive
}
dump_ui
assert_alive
grep -q 'VideoGrab' smoke-results/ui.xml
tap_text '↓ Queue'
grep -q 'Download manager' smoke-results/ui.xml
tap_text '✂ Tools'
grep -q 'Media tools' smoke-results/ui.xml
tap_text '▣ Files'
grep -q 'Your downloads' smoke-results/ui.xml
tap_text '⌂ Home'
tap_text 'عربي'
grep -q '⌂ الرئيسية' smoke-results/ui.xml
tap_text 'EN'
grep -q '⌂ Home' smoke-results/ui.xml
adb shell am force-stop "$pkg"
adb shell am start -W -n "$pkg/.MainActivity" | tee smoke-results/relaunch.txt
sleep 5
dump_ui
assert_alive
echo "Startup, navigation, Arabic/English toggle and relaunch passed."
adb shell am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://example.com/test-video' -n "$pkg/.MainActivity"
sleep 4
dump_ui
assert_alive
grep -q 'press Analyze link' smoke-results/ui.xml
if grep -q 'Analyzing…' smoke-results/ui.xml; then echo "Unexpected auto-analysis"; exit 1; fi
echo "Manual analysis gate passed."
if [[ "$SMOKE_APK" == *"/release/"* ]]; then adb uninstall "$pkg"; adb install app/build/outputs/apk/debug/app-debug.apk; fi
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.videograb.android.test/com.videograb.android.MediaSmokeRunner | tee smoke-results/media.txt
grep -q 'MEDIA_SMOKE_PASS' smoke-results/media.txt
if grep -q 'MEDIA_SMOKE_FAIL' smoke-results/media.txt; then exit 1; fi
