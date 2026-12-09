#!/usr/bin/env bash
# Shake to torch on the emulator, with injected shakes (Commission 2379). Runs inside the emulator.
# Usage: ci/shake.sh OLD_APK NEW_APK
#
# The verdict of every case is the torch's on and off events counted in `dumpsys media.camera`, the
# camera service's own record, which does not depend on the app logging anything (v0.1.1 has no Log
# call). v0.1.2's tagged lines (tag Handlight) are checked as well, and saved for the report.
#
# v0.1.1: default proximity (quoted, recorded, no verdict); proximity far (control: the injection and
# the emulated flash work, so the torch goes on and off); proximity 0, what the Honor VNE-LX3 reported
# in every event (the red: no torch on).
# v0.1.2: proximity 0 (the green: on, then off); a 2.2 g shake below Medium's 2.6 g (nothing); far at
# the start then covered (the pocket guard still blocks); uncovered again (works); screen off (works).
set -eu
old_apk=${1:?old apk}; new_apk=${2:?new apk}
pkg=group.grafica.shakelight
out=shake-evidence
mkdir -p "$out"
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
tap() { # text
  local xy=""
  for i in 1 2 3 4 5 6 7 8 9 10; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null || true
    adb pull /sdcard/ui.xml "$out/ui.xml" >/dev/null || true
    if xy=$(python3 ci/tap.py "$out/ui.xml" "$1"); then break; fi
    xy=""; sleep 2
  done
  [ -n "$xy" ] || fail "never found '$1' on screen"
  adb shell input tap $xy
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
install() { # apk
  adb uninstall $pkg >/dev/null 2>&1 || true
  adb install "$1"
  adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS
}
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

echo "=== v0.1.2, this build ==="
install "$new_apk"
adb shell dumpsys package $pkg | grep -m1 versionName
adb logcat -c

c prox 0
start_detection
shake_case "v0.1.2 proximity 0 (the green)" 3.2; expect "v0.1.2 proximity 0, torch on" 1 0; cooldown
shake_case "v0.1.2 proximity 0 (the green)" 3.2; expect "v0.1.2 proximity 0, torch off" 0 1; cooldown
shake_case "v0.1.2 below threshold" 2.2; expect "v0.1.2 a 2.2 g shake toggles nothing" 0 0; cooldown
stop_detection

c prox 5
start_detection
c prox 0; sleep 1
shake_case "v0.1.2 trusted sensor, covered" 3.2; expect "v0.1.2 pocket guard blocks a covered shake" 0 0; cooldown
c prox 5; sleep 1
shake_case "v0.1.2 trusted sensor, uncovered" 3.2; expect "v0.1.2 uncovered again, torch on" 1 0; cooldown
shake_case "v0.1.2 trusted sensor, uncovered" 3.2; expect "v0.1.2 uncovered again, torch off" 0 1; cooldown

adb shell input keyevent KEYCODE_SLEEP; sleep 3
echo "screen: $(adb shell dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*')"
shake_case "v0.1.2 screen off" 3.2; expect "v0.1.2 screen off, torch on" 1 0; cooldown
shake_case "v0.1.2 screen off" 3.2; expect "v0.1.2 screen off, torch off" 0 1; cooldown
stop_detection
c rest

adb logcat -d -s Handlight:I > "$out/handlight-log.txt"
echo "=== v0.1.2's tagged lines ==="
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
strokes = [float(x) for x in re.findall(r"stroke \d: ([\d.]+) g", log)]
peaks = [float(x) for x in re.findall(r"peak of the last second: ([\d.]+) g", log)]
print(f"stroke magnitudes read by the app: {sorted(set(strokes))}")
print(f"peak magnitudes read by the app: {sorted(set(peaks))}")
if not strokes or not all(3.0 <= g <= 3.4 for g in strokes):
    sys.exit("FAIL: the injected 3.2 g did not arrive as 3.0 to 3.4 g")
if not any(2.0 <= g < 2.6 for g in peaks):
    sys.exit("FAIL: no peak of 2.0 to 2.6 g: the 2.2 g injection did not arrive, so its nothing proves nothing")
print("ok   the injected magnitudes arrived as injected")
EOF
echo "shake scenario passed"
