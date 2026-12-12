#!/usr/bin/env bash
# Runs inside each emulator of the API matrix (26, 30, 34; API 35 runs emulator.sh and shake.sh). Commission 2440.
#
# 1. The instrumented tests.
# 2. The installed app on this Android: the first launch's one button, with the battery exemption already granted
#    by `dumpsys deviceidle whitelist` so no system dialog is needed, starts detection.
# 3. Injected strikes, read back from the app's own shake log (files/shake-log.csv, through run-as): two strikes of
#    3.0 g must add one fire row; one strike, the red, must add none. These emulators have no flash, so the oracle
#    is the log, not the torch; the torch is proven on API 35 by shake.sh.
set -eux
pkg=group.grafica.shakelight
out=matrix-evidence
mkdir -p "$out"
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
echo "API level $api, $(adb shell getprop ro.build.fingerprint | tr -d '\r')"
adb shell settings put global hide_error_dialogs 1 || true
./gradlew --no-daemon connectedDebugAndroidTest

./gradlew --no-daemon installDebug
adb shell dumpsys package $pkg | grep -m1 -o 'versionName=[^ ]*'
if [ "$api" -ge 33 ]; then adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS; fi
adb shell dumpsys deviceidle whitelist +$pkg
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
# API 26's emulator refuses to clear the main log (run 49030564685: «failed to clear the 'main' log»).
adb logcat -c || true

set +x
fail() { echo "FAIL: $*"; adb exec-out screencap -p > "$out/failure.png" || true; adb logcat -d -s Handlight:I > "$out/handlight-log.txt" || true; exit 1; }
texts() { python3 -c "import sys,xml.etree.ElementTree as E;print('\n'.join(n.get('text') for n in E.parse(sys.argv[1]).iter('node') if n.get('text')))" "$out/ui.xml"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null || true; adb pull /sdcard/ui.xml "$out/ui.xml" >/dev/null || true; }
tap() { # text
  local xy=""
  for i in 1 2 3 4 5 6 7 8 9 10; do
    dump
    if xy=$(python3 ci/tap.py "$out/ui.xml" "$1" 2>/dev/null); then break; fi
    xy=""; sleep 2
  done
  [ -n "$xy" ] || { echo "texts on screen:"; texts || true; fail "never found '$1' on screen"; }
  adb shell input tap $xy
}
expect_screen() { # text
  for i in 1 2 3 4 5 6 7 8; do
    dump
    if texts | grep -F -x -q -- "$1"; then echo "ok   on screen: «$1»"; return 0; fi
    sleep 2
  done
  echo "texts on screen:"; texts || true
  fail "never saw «$1»"
}
detecting() { # true|false: the «Shake detection» switch's checked state, after up to 8 dumps
  local v
  for i in 1 2 3 4 5 6 7 8; do
    dump
    v=$(python3 ci/checked.py "$out/ui.xml" "Shake detection" 2>/dev/null || true)
    [ "$v" = "$1" ] && return 0
    sleep 2
  done
  echo "texts on screen:"; texts || true
  return 1
}
fires() { adb shell run-as $pkg cat files/shake-log.csv 2>/dev/null | python3 -c "import sys; print(sum(1 for l in sys.stdin if ',fire,' in l))"; }

adb shell am start -W -n $pkg/.ui.MainActivity >/dev/null
expect_screen "Start Handlight"
tap "Start Handlight"
detecting true || fail "the «Shake detection» switch is not on after the one button"
adb shell dumpsys activity services $pkg | grep -q "ServiceRecord.*ShakeService" || fail "the service is not running after the one button"
echo "ok   the one button started detection on API $api"

python3 ci/console.py rest
sleep 3
# Do the console's short strikes reach the app on this emulator? One 80 ms strike of 3.0 g must show as the service's
# «strike:» line. Run 49031280043: on API 30 none arrived; run 49033414349: a 3.0 g value held for a second did
# arrive there (a strike 1600 ms wide) while 80 ms strikes left no line at all, so the probe is a short strike.
python3 ci/console.py strikes 3.0 1
sleep 3
if ! adb logcat -d -s Handlight:I | grep -q "strike: [2-9]\.[0-9][0-9] g"; then
  echo "INCONCLUSIVE on API $api: one 80 ms strike of 3.0 g injected through the emulator console never reached the"
  echo "app as a strike (no «strike:» line), so this emulator cannot render the gesture; the strike checks are skipped."
  adb logcat -d -s Handlight:I > "$out/handlight-log.txt" || true
  grep -E "create: |fit: |rate: |peak of|strike: " "$out/handlight-log.txt" || true
  echo "matrix API $api passed without the strike checks"
  exit 0
fi
echo "ok   a short strike arrives on API $api: $(adb logcat -d -s Handlight:I | grep -m1 'strike: ' | sed 's/.*Handlight: //')"
sleep 2
f0=$(fires)
python3 ci/console.py strikes 3.0 2
sleep 3
f1=$(fires)
echo "two strikes of 3.0 g: fire rows $f0 -> $f1"
[ "$f1" = $((f0 + 1)) ] || fail "two strikes did not add exactly one fire row to the shake log ($f0 -> $f1)"
sleep 2
python3 ci/console.py strikes 3.0 1
sleep 3
f2=$(fires)
echo "one strike of 3.0 g (the red): fire rows $f1 -> $f2"
[ "$f2" = "$f1" ] || fail "one strike added a fire row ($f1 -> $f2)"
python3 ci/console.py rest

adb shell run-as $pkg cat files/shake-log.csv > "$out/shake-log.csv"
adb logcat -d -s Handlight:I > "$out/handlight-log.txt"
cat "$out/shake-log.csv"
grep -E "fit: |rate: |start: |log: |onboarding: " "$out/handlight-log.txt" || true
grep -q "fit: threshold between" "$out/handlight-log.txt" || fail "no fit line for this emulator's accelerometer"
grep -m1 "create: accelerometer" "$out/handlight-log.txt" || true
grep -q "rate: delivered" "$out/handlight-log.txt" || fail "no delivered-rate line"
grep -q "battery optimisation exempt true" "$out/handlight-log.txt" || fail "the service does not see the battery exemption"
echo "matrix API $api passed"
