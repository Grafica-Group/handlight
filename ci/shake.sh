#!/usr/bin/env bash
# Shake to torch on the emulator, with injected shakes (Commissions 2379 and 2383). Runs inside the emulator.
# Usage: ci/shake.sh OLD_APK NEW_APK NOPERSIST_APK
#
# The verdict of every case is the torch's on and off events counted in `dumpsys media.camera`, the
# camera service's own record, which does not depend on the app logging anything (v0.1.1 has no Log
# call). This build's tagged lines (tag Handlight) are checked as well, and saved for the report.
#
# v0.1.1: default proximity (quoted, recorded, no verdict); proximity far (control: the injection and
# the emulated flash work, so the torch goes on and off); proximity 0, what the Honor VNE-LX3 reported
# in every event (the red: no torch on).
# This build: proximity 0 (the green: on, then off); then the sensitivity steps (C2383) with a 1.8 g
# shake, below the default High's 2.0 g: nothing at the default, nothing at Low (the red), on and off
# at Very high's 1.6 g (the green); far at the start then covered (the pocket guard still blocks);
# uncovered again (works); screen off (works); the chosen step survives a killed process, read on the
# screen, in the preferences file and by a 1.8 g shake; and NOPERSIST_APK, this build with the write
# of the sensitivity removed, must lose it (the red that proves the restart check can fail).
set -eu
old_apk=${1:?old apk}; new_apk=${2:?new apk}; nopersist_apk=${3:?nopersist apk}
pkg=group.grafica.shakelight
out=shake-evidence
mkdir -p "$out"
LOW="Low: only a hard shake"
HIGH="High: a light shake (the default)"
VERY_HIGH="Very high: a gentle shake is enough"
c() { python3 ci/console.py "$@"; }
fail() { echo "FAIL: $*"; adb exec-out screencap -p > "$out/failure.png" || true; exit 1; }

adb shell settings put global hide_error_dialogs 1
adb shell settings put system screen_off_timeout 1800000

# The emulated back camera must have a flash, or no case below can see a torch.
adb shell dumpsys media.camera > "$out/camera-start.txt"
if ! grep -q "Has a flash unit: true" "$out/camera-start.txt"; then
  grep -n -i "flash\|torch\|Camera ID\|Device 0\|Device 1" "$out/camera-start.txt" | head -40 || true
  fail "the emulator's camera service reports no flash unit"
fi
echo "flash: $(grep -m1 "Has a flash unit" "$out/camera-start.txt" | sed 's/^ *//')"

torch_counts() { # sets on and off from the camera service's event log
  adb shell dumpsys media.camera > "$out/camera-now.txt"
  on=$(grep -c "Torch for camera id .* turned on" "$out/camera-now.txt" || true)
  off=$(grep -c "Torch for camera id .* turned off" "$out/camera-now.txt" || true)
}
dump() { # the screen's node tree into $out/ui.xml; closes a system «isn't responding» dialog first
  # hide_error_dialogs stops new dialogs only. One raised during boot can already cover the screen
  # (run 48419394984: «Pixel Launcher isn't responding» hid v0.1.1's screen; C2297 met it in emulator.sh).
  local xy
  for j in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null || true
    adb pull /sdcard/ui.xml "$out/ui.xml" >/dev/null || true
    grep -q "isn't responding" "$out/ui.xml" 2>/dev/null || return 0
    echo "dialog: $(python3 -c "import sys,xml.etree.ElementTree as E;print([n.get('text') for n in E.parse(sys.argv[1]).iter('node') if n.get('text')])" "$out/ui.xml"); closing it"
    xy=$(python3 ci/tap.py "$out/ui.xml" "Close app") && adb shell input tap $xy
    sleep 3
  done
}
tap() { # text: retries, and scrolls down then up when the node is off screen
  local xy=""
  for i in 1 2 3 4 5 6 7 8 9 10; do
    dump
    if xy=$(python3 ci/tap.py "$out/ui.xml" "$1"); then break; fi
    xy=""
    case $i in
      3|4) adb shell input swipe 540 1800 540 700 300 ;;
      6|7) adb shell input swipe 540 700 540 1800 300 ;;
      *) sleep 2 ;;
    esac
  done
  [ -n "$xy" ] || fail "never found '$1' on screen"
  adb shell input tap $xy
}
chosen() { # prints the chosen sensitivity row's text, empty when none is visible
  local got=""
  for i in 1 2 3 4 5; do
    dump
    got=$(python3 ci/selected.py "$out/ui.xml" | grep -F -x -e "$LOW" -e "Medium" -e "$HIGH" -e "$VERY_HIGH" | sort -u || true)
    [ -n "$got" ] && break
    [ "$i" = 3 ] && adb shell input swipe 540 1800 540 700 300
    sleep 1
  done
  echo "$got"
}
wake() {
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell wm dismiss-keyguard
}
launch() {
  wake
  adb shell am start -W -n $pkg/.ui.MainActivity >/dev/null
}
start_detection() { launch; tap "Start shake detection"; sleep 3; }
stop_detection() { launch; tap "Stop shake detection"; sleep 2; }
choose() { launch; tap "$1"; sleep 2; }
install() { # apk
  adb uninstall $pkg >/dev/null 2>&1 || true
  adb install "$1"
  adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS
}
kill_app() { # force-stop, and prove the process is gone, so the restart reads storage and not memory
  adb shell am force-stop $pkg
  sleep 1
  if adb shell pidof $pkg >/dev/null 2>&1; then fail "the process survived force-stop"; fi
  echo "process: gone after force-stop"
}
prefs() { adb shell run-as $pkg cat shared_prefs/settings.xml 2>/dev/null || echo "(no settings.xml)"; }
# case NAME G: one shake of G g, then reads how many torch on and off events it caused
shake_case() {
  torch_counts; local on0=$on off0=$off
  c shake "$2"
  sleep 2
  torch_counts
  d_on=$((on - on0)); d_off=$((off - off0))
  echo "case $1: shake of $2 g -> torch on events +$d_on, off events +$d_off"
}
expect() { # name want_on want_off
  [ "$d_on" = "$2" ] && [ "$d_off" = "$3" ] || fail "$1: expected on +$2 off +$3, read on +$d_on off +$d_off"
  echo "ok   $1: on +$d_on, off +$d_off as expected"
}
cooldown() { c rest; sleep 2; }

c rest
echo "proximity at the emulator's default: $(c get proximity)"

echo "=== v0.1.1, the released APK ==="
install "$old_apk"
adb shell dumpsys package $pkg | grep -m1 versionName

start_detection
shake_case "v0.1.1 default proximity" 3.2; cooldown
default_on=$d_on
if [ "$default_on" -gt 0 ]; then shake_case "v0.1.1 default proximity, second shake" 3.2; cooldown; fi
echo "premise at the default proximity: v0.1.1 torch on events +$default_on (recorded, no verdict)"
stop_detection

c prox 5
start_detection
shake_case "v0.1.1 proximity far (control)" 3.2; expect "v0.1.1 far, first shake turns the torch on" 1 0; cooldown
shake_case "v0.1.1 proximity far (control)" 3.2; expect "v0.1.1 far, second shake turns it off" 0 1; cooldown
stop_detection

c prox 0
start_detection
shake_case "v0.1.1 proximity 0 (the red)" 3.2; expect "v0.1.1 proximity 0, no torch" 0 0; cooldown
shake_case "v0.1.1 proximity 0 (the red)" 3.2; expect "v0.1.1 proximity 0, still no torch" 0 0; cooldown
stop_detection

echo "=== the no-persistence build (the red for the restart check) ==="
install "$nopersist_apk"
launch
[ "$(chosen)" = "$HIGH" ] || fail "no-persistence build: the default row is not chosen at first start"
choose "$VERY_HIGH"
[ "$(chosen)" = "$VERY_HIGH" ] || fail "no-persistence build: the tap did not choose Very high"
echo "no-persistence build, before the restart: chosen '$VERY_HIGH'; preferences: $(prefs)"
kill_app
launch
after=$(chosen)
echo "no-persistence build, after the restart: chosen '$after'"
if [ "$after" = "$VERY_HIGH" ]; then
  fail "the restart check passed on a build that never writes the sensitivity, so it cannot catch a loss"
fi
[ "$after" = "$HIGH" ] || fail "no-persistence build: after the restart the screen shows '$after', not the default; the red is not read"
echo "ok   the restart check caught the build without persistence: Very high fell back to '$after'"

echo "=== this build ==="
install "$new_apk"
version=$(adb shell dumpsys package $pkg | grep -m1 -o 'versionName=[^ ]*' | tr -d '\r')
echo "$version"
[ "$version" = "versionName=0.1.3" ] || fail "this build is not 0.1.3"
adb logcat -c

c prox 0
start_detection
shake_case "proximity 0 (the green)" 3.2; expect "proximity 0, torch on" 1 0; cooldown
shake_case "proximity 0 (the green)" 3.2; expect "proximity 0, torch off" 0 1; cooldown

launch
first=$(chosen)
[ "$first" = "$HIGH" ] || fail "the default step on a fresh install is '$first', not High"
echo "ok   a fresh install starts at '$first'"
shake_case "default High (2.0 g), 1.8 g" 1.8; expect "a 1.8 g shake below the default toggles nothing" 0 0; cooldown
choose "$LOW"
[ "$(chosen)" = "$LOW" ] || fail "the tap did not choose Low"
shake_case "Low (3.2 g), 1.8 g (the red)" 1.8; expect "the lowest step ignores a 1.8 g shake" 0 0; cooldown
choose "$VERY_HIGH"
[ "$(chosen)" = "$VERY_HIGH" ] || fail "the tap did not choose Very high"
shake_case "Very high (1.6 g), 1.8 g (the green)" 1.8; expect "the highest step turns the torch on with 1.8 g" 1 0; cooldown
shake_case "Very high (1.6 g), 1.8 g (the green)" 1.8; expect "the highest step turns it off with 1.8 g" 0 1; cooldown
stop_detection

echo "=== the chosen step across a restart ==="
echo "preferences before the restart: $(prefs)"
prefs | grep -q '<string name="sensitivity">VERY_HIGH</string>' || fail "settings.xml does not hold VERY_HIGH"
kill_app
launch
after=$(chosen)
[ "$after" = "$VERY_HIGH" ] || fail "after the restart the chosen step is '$after', not Very high"
echo "ok   after the restart the screen shows '$after'"
start_detection
shake_case "after the restart, 1.8 g" 1.8; expect "the restored step catches 1.8 g, torch on" 1 0; cooldown
shake_case "after the restart, 1.8 g" 1.8; expect "the restored step catches 1.8 g, torch off" 0 1; cooldown
stop_detection

c prox 5
start_detection
c prox 0; sleep 1
shake_case "trusted sensor, covered" 3.2; expect "pocket guard blocks a covered shake" 0 0; cooldown
c prox 5; sleep 1
shake_case "trusted sensor, uncovered" 3.2; expect "uncovered again, torch on" 1 0; cooldown
shake_case "trusted sensor, uncovered" 3.2; expect "uncovered again, torch off" 0 1; cooldown

adb shell input keyevent KEYCODE_SLEEP; sleep 3
echo "screen: $(adb shell dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*')"
shake_case "screen off" 3.2; expect "screen off, torch on" 1 0; cooldown
shake_case "screen off" 3.2; expect "screen off, torch off" 0 1; cooldown
stop_detection
c rest

adb logcat -d -s Handlight:I > "$out/handlight-log.txt"
echo "=== this build's tagged lines ==="
cat "$out/handlight-log.txt"
python3 - "$out/handlight-log.txt" <<'EOF'
import re, sys
log = open(sys.argv[1]).read()
def need(pattern, what):
    if not re.search(pattern, log):
        sys.exit(f"FAIL: the log lacks {what} ({pattern})")
    print(f"ok   the log has {what}")
need(r"trust DISTRUSTED \(decided by this first reading\)", "proximity 0 distrusted at the first reading")
need(r"trust TRUSTED \(decided by this first reading\)", "a far first reading trusted")
need(r"accelerometer: discarded, the pocket guard reads near", "a covered shake discarded")
need(r"shake: stroke .* torch on requested, accepted true", "a shake asking for the torch on")
need(r"shake: stroke .* torch off requested, accepted true", "a shake asking for the torch off")
need(r"torch state: on", "the system's torch callback reporting on")
need(r"screen: android.intent.action.SCREEN_OFF", "the screen going off while detecting")
need(r"settings: sensitivity HIGH \(2\.0 g\)", "the default step, High at 2.0 g")
need(r"settings: sensitivity LOW \(3\.2 g\)", "the Low step applied to the running service")
need(r"settings: sensitivity VERY_HIGH \(1\.6 g\)", "the Very high step applied to the running service")
need(r"stroke \d: 1\.\d+ g, threshold 1\.6 g", "a 1.8 g stroke counted against Very high's 1.6 g")
strokes = [float(x) for x in re.findall(r"stroke \d: ([\d.]+) g", log)]
peaks = [float(x) for x in re.findall(r"peak of the last second: ([\d.]+) g", log)]
print(f"stroke magnitudes read by the app: {sorted(set(strokes))}")
print(f"peak magnitudes read by the app: {sorted(set(peaks))}")
if not strokes or not all(1.7 <= g <= 1.9 or 3.0 <= g <= 3.4 for g in strokes):
    sys.exit("FAIL: a stroke arrived at neither 1.8 g nor 3.2 g as injected")
if not any(1.7 <= g <= 1.9 for g in peaks):
    sys.exit("FAIL: no peak of 1.7 to 1.9 g: the 1.8 g injection did not arrive, so its nothing proves nothing")
print("ok   the injected magnitudes arrived as injected")
EOF
echo "shake scenario passed"
