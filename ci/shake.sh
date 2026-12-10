#!/usr/bin/env bash
# The double strike on the emulator, with injected strikes (Commissions 2379, 2383, 2403). Runs inside the emulator.
# Usage: ci/shake.sh OLD_APK NEW_APK NOPERSIST_APK STOPWITHTASK_APK
#
# The verdict of every case is the torch's on and off events counted in `dumpsys media.camera`, the camera
# service's own record, which does not depend on the app logging anything (v0.1.1 has no Log call). For the
# cases that must do nothing, the app's own log (tag Handlight) is read in that case's window, between
# HandlightCI markers, so «nothing» is told apart from «the injection never arrived».
#
# v0.1.1 (C2379): proximity far (control: the injection and the emulated flash work); proximity 0, what the
# Honor VNE-LX3 reported in every event (the red: no torch).
# NOPERSIST_APK, this build with the calibration's write removed: after a restart it must ask to calibrate
# again (the red that proves the restart check can fail).
# This build: first start opens calibration; a 1.8 g strike asks for harder ones; two 3.5 g strikes
# calibrate to 2.1 g; then with proximity 0 (C2379's green) two 3.0 g strikes turn the torch on and off;
# one strike (red), two 1.9 g strikes under 2.1 g, and v0.1.3's four-stroke shake do nothing; the
# calibration survives a killed process; detection survives the app being swiped away from the recent
# apps; STOPWITHTASK_APK, this build patched to stopWithTask="true", must lose detection on the same swipe
# (the red that proves the swipe happened); the pocket guard still blocks a covered strike; the screen off
# still works; the test-trace recorder writes a file that the Python mirror replays as one fire.
set -eu
old_apk=${1:?old apk}; new_apk=${2:?new apk}; nopersist_apk=${3:?nopersist apk}; stopwithtask_apk=${4:?stopWithTask apk}
pkg=group.grafica.shakelight
out=shake-evidence
mkdir -p "$out"
c() { python3 ci/console.py "$@"; }
fail() { echo "FAIL: $*"; adb exec-out screencap -p > "$out/failure.png" || true; exit 1; }
mark() { # a marker in logcat; the remote shell gets the name stripped of quotes and brackets, single-quoted
  local m
  m=$(printf '%s' "$1" | tr -c 'A-Za-z0-9 .,-' '_')
  adb shell "log -t HandlightCI 'case: $m'"
}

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
texts() { python3 -c "import sys,xml.etree.ElementTree as E;print('\n'.join(n.get('text') for n in E.parse(sys.argv[1]).iter('node') if n.get('text')))" "$out/ui.xml"; }
on_screen() { # text: true when a node carries exactly this text, after up to 5 dumps and one scroll
  for i in 1 2 3 4 5; do
    dump
    if texts | grep -F -x -q -- "$1"; then return 0; fi
    [ "$i" = 3 ] && adb shell input swipe 540 1800 540 700 300
    sleep 1
  done
  return 1
}
expect_screen() { on_screen "$1" || { echo "texts on screen:"; texts || true; fail "never saw «$1»"; }; echo "ok   on screen: «$1»"; }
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
  [ -n "$xy" ] || { echo "texts on screen:"; texts || true; fail "never found '$1' on screen"; }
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
kill_app() { # force-stop, and prove the process is gone, so the restart reads storage and not memory
  adb shell am force-stop $pkg
  sleep 1
  if adb shell pidof $pkg >/dev/null 2>&1; then fail "the process survived force-stop"; fi
  echo "process: gone after force-stop"
}
prefs() { adb shell run-as $pkg cat shared_prefs/settings.xml 2>/dev/null || echo "(no settings.xml)"; }
service_running() { adb shell dumpsys activity services $pkg | grep -q "ServiceRecord.*ShakeService"; }
in_recents() { adb shell dumpsys activity recents | grep -q "$pkg"; }
remove_task() { # closes the app as a user does: Home, the recent apps, swipe the card away; proves it is gone
  # Run 48624490854: the same swipe cleared the task at once for this build and failed three times for the
  # red one, so the gesture varies, then the launcher's delete key on the focused card, then `am stack remove`.
  # The method is printed; the red's own log must show the service stopped by the system, not a killed process.
  adb shell input keyevent KEYCODE_HOME; sleep 2
  in_recents || fail "the app's task is not in the recent apps before the swipe, so the swipe would test nothing"
  local tid method
  tid=$(adb shell dumpsys activity recents | grep -o "Task{[0-9a-f]* #[0-9]* type=standard A=[0-9]*:$pkg" | head -1 | sed 's/.* #\([0-9]*\) .*/\1/')
  echo "recents: the task id is $tid"
  for method in swipe-250 swipe-120 swipe-600 delete-key stack-remove; do
    case $method in
      swipe-*)
        adb shell input keyevent KEYCODE_APP_SWITCH; sleep 4
        adb exec-out screencap -p > "$out/recents-$method.png" || true
        adb shell input swipe 540 1200 540 60 "${method#swipe-}" ;;
      delete-key)
        adb shell input keyevent KEYCODE_APP_SWITCH; sleep 4
        adb shell input keyevent KEYCODE_DEL ;;
      stack-remove)
        echo "am stack remove $tid: $(adb shell am stack remove "$tid" 2>&1 | tr -d '\r')" ;;
    esac
    sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 2
    if ! in_recents; then echo "recents: the task is gone after $method"; removed_by=$method; return 0; fi
    echo "recents: the task is still listed after $method"
  done
  adb shell dumpsys activity recents > "$out/recents.txt"
  fail "the app's task stayed in the recent apps after every method"
}
# shake_case NAME CMD...: runs one injection, then reads how many torch on and off events it caused
shake_case() {
  local name=$1; shift
  mark "$name"
  torch_counts; local on0=$on off0=$off
  c "$@"
  sleep 2
  torch_counts
  d_on=$((on - on0)); d_off=$((off - off0))
  echo "case $name: $* -> torch on events +$d_on, off events +$d_off"
}
expect() { # name want_on want_off
  [ "$d_on" = "$2" ] && [ "$d_off" = "$3" ] || fail "$1: expected on +$2 off +$3, read on +$d_on off +$d_off"
  echo "ok   $1: on +$d_on, off +$d_off as expected"
}
cooldown() { c rest; sleep 2; }

c rest
echo "proximity at the emulator's default: $(c get proximity)"

echo "=== v0.1.1, the released APK (C2379's control and red) ==="
install "$old_apk"
adb shell dumpsys package $pkg | grep -m1 versionName
c prox 5
start_detection
shake_case "v0.1.1 proximity far, the control, on" shake 3.2; expect "v0.1.1 far, first shake turns the torch on" 1 0; cooldown
shake_case "v0.1.1 proximity far, the control, off" shake 3.2; expect "v0.1.1 far, second shake turns it off" 0 1; cooldown
stop_detection
c prox 0
start_detection
shake_case "v0.1.1 proximity 0, the red" shake 3.2; expect "v0.1.1 proximity 0, no torch" 0 0; cooldown
stop_detection

echo "=== the no-persistence build (the red for the restart check) ==="
install "$nopersist_apk"
launch
expect_screen "Waiting for two strikes…"
c strikes 3.5 2
expect_screen "Done. Your strikes reached 3.5 and 3.5 g, so Handlight now reacts at 2.1 g."
tap "Done"
expect_screen "Tuned to your strikes: reacts at 2.1 g"
echo "no-persistence build, before the restart; preferences: $(prefs)"
kill_app
launch
if on_screen "Tuned to your strikes: reacts at 2.1 g"; then
  fail "the restart check passed on a build that never writes the calibration, so it cannot catch a loss"
fi
expect_screen "Waiting for two strikes…"
echo "ok   the restart check caught the build without persistence: it asks to calibrate again"

echo "=== this build ==="
install "$new_apk"
version=$(adb shell dumpsys package $pkg | grep -m1 -o 'versionName=[^ ]*' | tr -d '\r')
echo "$version"
[ "$version" = "versionName=0.1.4" ] || fail "this build is not 0.1.4"
adb logcat -c

echo "--- first start: calibration ---"
c prox 0
launch
expect_screen "Calibrate the shake"
expect_screen "Waiting for two strikes…"
mark "calibration, one 1.8 g strike"
c strikes 1.8 1
expect_screen "Strike a little harder: the strongest so far reached 1.8 g, and a strike needs 2.0 g."
mark "calibration, two 3.5 g strikes"
c strikes 3.5 2
expect_screen "Done. Your strikes reached 3.5 and 3.5 g, so Handlight now reacts at 2.1 g."
stored=$(prefs | grep -o 'name="threshold_g" value="[0-9.]*"' | grep -o '[0-9.]*"$' | tr -d '"' || true)
python3 -c "import sys; sys.exit(0 if abs(float(sys.argv[1] or 0) - 2.1) < 0.005 else 1)" "$stored" || { prefs; fail "settings.xml holds threshold_g '$stored', not 2.1"; }
echo "ok   settings.xml holds the calibrated threshold: $(prefs | grep threshold_g | tr -s ' ')"
tap "Done"
expect_screen "Tuned to your strikes: reacts at 2.1 g"

echo "--- detection at the calibrated 2.1 g, proximity 0 (C2379's green) ---"
start_detection
shake_case "two strikes of 3.0 g, on" strikes 3.0 2; expect "two strikes turn the torch on" 1 0; cooldown
shake_case "two strikes of 3.0 g, off" strikes 3.0 2; expect "two strikes turn it off" 0 1; cooldown
shake_case "one strike of 3.0 g" strikes 3.0 1; expect "one strike does nothing (the red)" 0 0; cooldown
shake_case "two strikes of 1.9 g" strikes 1.9 2; expect "two strikes under the 2.1 g threshold do nothing" 0 0; cooldown
shake_case "the v0.1.3 shake, four strokes of 3.2 g" shake 3.2; expect "four strokes are a rhythm, not a double strike" 0 0; cooldown
stop_detection

echo "--- the calibration across a restart ---"
kill_app
launch
expect_screen "Tuned to your strikes: reacts at 2.1 g"
start_detection
shake_case "after the restart, on" strikes 3.0 2; expect "after the restart, torch on" 1 0; cooldown
shake_case "after the restart, off" strikes 3.0 2; expect "after the restart, torch off" 0 1; cooldown

echo "--- detection after the app is swiped away ---"
service_running || fail "the service is not running before the swipe"
remove_task
service_running || fail "the service stopped when the app was swiped away"
echo "ok   the service still runs after the swipe"
shake_case "app swiped away, on" strikes 3.0 2; expect "with the app swiped away, torch on" 1 0; cooldown
shake_case "app swiped away, off" strikes 3.0 2; expect "with the app swiped away, torch off" 0 1; cooldown
stop_detection

c prox 5
start_detection
c prox 0; sleep 1
shake_case "trusted sensor, covered" strikes 3.0 2; expect "pocket guard blocks covered strikes" 0 0; cooldown
c prox 5; sleep 1
shake_case "trusted sensor, uncovered, on" strikes 3.0 2; expect "uncovered again, torch on" 1 0; cooldown
shake_case "trusted sensor, uncovered, off" strikes 3.0 2; expect "uncovered again, torch off" 0 1; cooldown
adb shell input keyevent KEYCODE_SLEEP; sleep 3
echo "screen: $(adb shell dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*')"
shake_case "screen off, on" strikes 3.0 2; expect "screen off, torch on" 1 0; cooldown
shake_case "screen off, off" strikes 3.0 2; expect "screen off, torch off" 0 1; cooldown
stop_detection

echo "--- the test-trace recorder ---"
launch
tap "About Handlight"
expect_screen "About Handlight"
expect_screen "Made by Grafica Group."
tap "Record a test trace"
mark "recorder, two strikes of 3.0 g"
sleep 2
c strikes 3.0 2
sleep 9
expect_screen "Save the trace"
adb shell run-as $pkg cat files/traces/last.csv > "$out/recorded-trace.csv"
head -5 "$out/recorded-trace.csv"
echo "recorded trace: $(grep -c '^[0-9]' "$out/recorded-trace.csv") samples"
python3 - "$out/recorded-trace.csv" <<'EOF'
import sys
sys.path.insert(0, 'tools')
from strike_detector import read_csv, count
s = read_csv(sys.argv[1])
n = count(s)
print(f"the Python mirror replays the app's recorded trace: {len(s)} samples, {n} fire(s) at 2.0 g")
if n != 1:
    sys.exit("FAIL: the recorder's file does not replay as one double strike")
EOF
echo "ok   the recorder's file replays as one double strike"

adb logcat -d -s Handlight:I HandlightCI:I > "$out/handlight-log.txt"
echo "=== this build's tagged lines ==="
cat "$out/handlight-log.txt"
python3 - "$out/handlight-log.txt" <<'EOF'
import re, sys
log = open(sys.argv[1]).read()
def need(pattern, what, text=log):
    if not re.search(pattern, text):
        sys.exit(f"FAIL: the log lacks {what} ({pattern})")
    print(f"ok   the log has {what}")
def lack(pattern, what, text):
    if re.search(pattern, text):
        sys.exit(f"FAIL: the log has {what} ({pattern})")
    print(f"ok   the log lacks {what}")
def window(name):
    i = log.find(f"case: {name}")
    if i < 0:
        sys.exit(f"FAIL: no marker for {name}")
    j = log.find("case: ", i + 1)
    return log[i:j if j > 0 else len(log)]
need(r"calibration: peaks 3\.50 and 3\.50 g, threshold 2\.10 g", "the calibration's peaks and threshold")
need(r"settings: threshold 2\.10 g \(calibrated\)", "the calibrated threshold applied to the service")
need(r"trust DISTRUSTED \(decided by this first reading\)", "proximity 0 distrusted at the first reading")
need(r"trust TRUSTED \(decided by this first reading\)", "a far first reading trusted")
need(r"accelerometer: discarded, the pocket guard reads near", "a covered strike discarded")
need(r"shake: two strikes; torch on requested, accepted true", "two strikes asking for the torch on")
need(r"shake: two strikes; torch off requested, accepted true", "two strikes asking for the torch off")
need(r"screen: android.intent.action.SCREEN_OFF", "the screen going off while detecting")
need(r"task removed: the app was swiped away; detection continues", "the service told of the swipe")
w = window("two strikes of 3.0 g, on")
need(r"strike: 3\.\d\d g", "a 3.0 g strike in the first case", w)
w = window("one strike of 3.0 g")
need(r"strike: 3\.\d\d g", "the lone strike arriving", w)
lack(r"shake: two strikes", "a fire on one strike", w)
w = window("two strikes of 1.9 g")
need(r"peak of the last second: 1\.9\d g|peak of the last second: 1\.8\d g", "the 1.9 g strikes arriving", w)
lack(r"strike: ", "a strike counted under the threshold", w)
w = window("the v0.1.3 shake, four strokes of 3.2 g")
need(r"strike: 3\.\d\d g", "the four strokes arriving as strikes", w)
need(r"pair refused: ", "the rhythm refused, with its reason", w)
lack(r"shake: two strikes", "a fire on four strokes", w)
w = window("trusted sensor, covered")
lack(r"shake: two strikes", "a fire while covered", w)
EOF
green_removed_by=$removed_by
echo "=== the stopWithTask build (the red for the swipe) ==="
install "$stopwithtask_apk"
adb logcat -c
launch
tap "Skip and use the standard setting"
expect_screen "Standard setting: reacts at 2.0 g"
c prox 5
start_detection
shake_case "stopWithTask build, before the swipe, on" strikes 3.0 2; expect "the red build works before the swipe" 1 0; cooldown
shake_case "stopWithTask build, before the swipe, off" strikes 3.0 2; expect "the red build works before the swipe, off" 0 1; cooldown
mark "stopWithTask build, the swipe"
remove_task
sleep 2
adb logcat -d -s Handlight:I HandlightCI:I > "$out/stopwithtask-log.txt"
sed -n '/case: stopWithTask build, the swipe/,$p' "$out/stopwithtask-log.txt" | grep -q "destroy: detection stops" ||
  fail "after the swipe the red build's log has no «destroy: detection stops»: the service was not stopped with its task"
pid=$(adb shell pidof $pkg | tr -d '\r' || true)
echo "red build after the swipe: the service logged its destroy; the app's process is ${pid:-gone}"
echo "removal: this build by $green_removed_by, the red build by $removed_by"
if service_running; then fail "the stopWithTask build's service survived the swipe: the swipe did not remove the task"; fi
shake_case "stopWithTask build, after the swipe" strikes 3.0 2
if [ "$d_on" != 0 ]; then fail "the stopWithTask build still toggled after the swipe, so the swipe check cannot fail"; fi
echo "ok   the swipe check caught the build that stops with its task: no torch, no service"
c rest
echo "shake scenario passed"
