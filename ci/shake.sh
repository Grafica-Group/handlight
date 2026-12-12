#!/usr/bin/env bash
# The double strike on the emulator, with injected strikes (Commissions 2379, 2383, 2403). Runs inside the emulator.
# Usage: ci/shake.sh OLD_APK NEW_APK NOPERSIST_APK STOPWITHTASK_APK NOTSTICKY_APK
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
#
# Commission 2440: first start is one button, «Start Handlight», which asks for the battery exemption through the
# system's dialog and starts detection; calibration moved to the main screen. NOPERSIST_APK also loses the
# onboarding's write, so after a restart it must show the button again (the red for «a second launch shows the
# switch»). The shake log on the phone records each fire with toggled true, the notification's «Not a shake» marks
# it and puts the torch back. With the exemption, a killed process comes back by itself (START_STICKY);
# NOTSTICKY_APK, this build patched to START_NOT_STICKY, must not (the red). Doze, forced, is measured.
set -eu
old_apk=${1:?old apk}; new_apk=${2:?new apk}; nopersist_apk=${3:?nopersist apk}; stopwithtask_apk=${4:?stopWithTask apk}
notsticky_apk=${5:?notSticky apk}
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
has_text() { python3 ci/tap.py "$out/ui.xml" "$1" >/dev/null 2>&1; }
detecting() { # true|false: the «Shake detection» switch's checked state, after up to 8 dumps (C2440)
  local v
  for i in 1 2 3 4 5 6 7 8; do
    dump
    v=$(python3 ci/checked.py "$out/ui.xml" "Shake detection" 2>/dev/null || true)
    [ "$v" = "$1" ] && return 0
    sleep 1
  done
  return 1
}
# v0.1.1 has «Start/Stop shake detection» buttons; from v0.2.0 it is one switch, tapped only when in the other state.
start_detection() {
  launch; dump
  if has_text "Start shake detection"; then tap "Start shake detection"
  elif ! detecting true; then tap "Shake detection"; detecting true || fail "the switch did not turn on"
  fi
  sleep 3
}
stop_detection() {
  launch; dump
  if has_text "Stop shake detection"; then tap "Stop shake detection"
  elif ! detecting false; then tap "Shake detection"; detecting false || fail "the switch did not turn off"
  fi
  sleep 2
}
allow_battery() { # the system's «Let … always run in background?» dialog: Allow
  local xy=""
  for i in 1 2 3 4 5 6 7 8; do
    dump
    xy=$(python3 ci/tap.py "$out/ui.xml" "Allow" 2>/dev/null) && break
    xy=$(python3 ci/tap.py "$out/ui.xml" "ALLOW" 2>/dev/null) && break
    xy=""; sleep 2
  done
  [ -n "$xy" ] || { echo "texts on screen:"; texts || true; fail "the battery-optimisation dialog never showed Allow"; }
  echo "dialog: $(texts | tr '\n' '|')"
  adb exec-out screencap -p > "$out/battery-dialog.png" || true
  adb shell input tap $xy
}
exempt() { adb shell dumpsys deviceidle whitelist | grep -q "$pkg"; }
onboard() { # the first launch: one button, the battery dialog, detection on
  launch
  expect_screen "Start Handlight"
  mark "onboarding, the one button"
  tap "Start Handlight"
  exempt || allow_battery
  detecting true || { echo "texts on screen:"; texts || true; fail "detection is not on after the one button"; }
  exempt || fail "the app is not in the battery-optimisation whitelist after Allow"
  echo "ok   one button: battery exemption granted, detection on"
}
log_csv() { adb shell run-as $pkg cat files/shake-log.csv 2>/dev/null || true; }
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

echo "=== the no-persistence build (the red for the restart checks) ==="
install "$nopersist_apk"
c prox 5
onboard
stop_detection
tap "Calibrate the shake"
expect_screen "Waiting for two strikes…"
c strikes 3.5 2
expect_screen "Done. Your strikes reached 3.5 and 3.5 g, so Handlight now reacts at 2.1 g."
tap "Done"
expect_screen "Tuned to your strikes: reacts at 2.1 g"
echo "no-persistence build, before the restart; preferences: $(prefs)"
kill_app
launch
expect_screen "Start Handlight"
echo "ok   the second-launch check caught the build without the onboarding's write: the one button is back"
tap "Start Handlight"
detecting true || fail "the no-persistence build did not start from its second one-button tap"
if on_screen "Tuned to your strikes: reacts at 2.1 g"; then
  fail "the restart check passed on a build that never writes the calibration, so it cannot catch a loss"
fi
expect_screen "Standard setting: reacts at 2.0 g"
echo "ok   the restart check caught the build without persistence: the calibration is gone"
stop_detection

echo "=== this build ==="
install "$new_apk"
version=$(adb shell dumpsys package $pkg | grep -m1 -o 'versionName=[^ ]*' | tr -d '\r')
echo "$version"
[ "$version" = "versionName=0.2.0" ] || fail "this build is not 0.2.0"
adb logcat -c

echo "--- first start: one button (C2440) ---"
c prox 0
exempt && fail "the app is in the battery whitelist before its first launch, so the dialog would test nothing"
onboard
kill_app
launch
dump
has_text "Start Handlight" && fail "the one button showed again on the second launch"
detecting false || fail "the second launch shows no «Shake detection» switch (or it reads on after a force-stop)"
echo "ok   the second launch shows the switch, not the button"

echo "--- calibration, from the main screen ---"
tap "Calibrate the shake"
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
log0=$(log_csv | grep -c ',fire,' || true)
shake_case "two strikes of 3.0 g, on" strikes 3.0 2; expect "two strikes turn the torch on" 1 0; cooldown
shake_case "two strikes of 3.0 g, off" strikes 3.0 2; expect "two strikes turn it off" 0 1; cooldown
log_csv > "$out/shake-log-after-two.csv"
python3 - "$out/shake-log-after-two.csv" "$log0" <<'EOF2'
import sys
rows = [l.strip().split(',') for l in open(sys.argv[1]) if ',fire,' in l]
new = rows[int(sys.argv[2]):]
print('shake log, the two new fire rows:', new)
if len(new) != 2:
    sys.exit(f'FAIL: the shake log gained {len(new)} fire rows, not 2')
if [r[5] for r in new] != ['true', 'true'] or [r[6] for r in new] != ['on', 'off']:
    sys.exit('FAIL: the two fires are not logged as toggled, on then off')
if not all(2.9 <= float(r[3]) < 3.2 for r in new):
    sys.exit('FAIL: the logged peaks are not the injected 3.0 g')
print('ok   the shake log holds both fires: toggled true, torch on then off, peaks about 3.0 g')
EOF2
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

echo "--- «Not a shake» from the notification (C2440) ---"
c prox 5
start_detection
shake_case "not a shake, the fire to mark" strikes 3.0 2; expect "the fire to mark turns the torch on" 1 0
mark "not a shake, the notification action"
adb shell cmd statusbar expand-notifications; sleep 3
dump
if ! has_text "Not a shake"; then
  # The notification is collapsed: drag its title down to show its actions.
  xy=$(python3 ci/tap.py "$out/ui.xml" "Shake detection is on") || fail "Handlight's notification is not in the shade"
  set -- $xy; adb shell input swipe "$1" "$2" "$1" $(($2 + 400)) 300; sleep 2
fi
adb exec-out screencap -p > "$out/notification-not-a-shake.png" || true
torch_counts; on0=$on; off0=$off
tap "Not a shake"
sleep 3
adb shell cmd statusbar collapse
torch_counts
echo "case not a shake: torch on events +$((on - on0)), off events +$((off - off0))"
[ $((off - off0)) = 1 ] && [ $((on - on0)) = 0 ] || fail "«Not a shake» did not put the torch back off"
last=$(log_csv | grep ',fire,' | tail -1)
echo "last fire row: $last"
case "$last" in *,true,on,,true) echo "ok   «Not a shake» marked the fire and put the torch back";; *) fail "the last fire row is not marked not a shake";; esac
cooldown

echo "--- a killed process comes back with the exemption (START_STICKY, C2440) ---"
exempt || fail "the app lost its battery exemption before the restart case"
kill9() { # kills the app's process as its own uid, from the background, so Android's restart is a background start
  adb shell input keyevent KEYCODE_HOME; sleep 2
  pid=$(adb shell pidof $pkg | tr -d '\r')
  [ -n "$pid" ] || fail "no process to kill"
  adb shell run-as $pkg kill -9 "$pid" || adb shell su 0 kill -9 "$pid"
  echo "killed pid $pid"
}
came_back() { # seconds: true when a new process runs the service within that time
  local p2
  for i in $(seq 1 $(($1 / 2))); do
    sleep 2
    p2=$(adb shell pidof $pkg 2>/dev/null | tr -d '\r' || true)
    if [ -n "$p2" ] && [ "$p2" != "$pid" ] && service_running; then echo "back as pid $p2 after about $((i * 2)) s"; return 0; fi
  done
  return 1
}
service_running || fail "the service is not running before the kill"
mark "sticky, exempt, kill -9"
kill9
came_back 60 || fail "with the exemption, the killed service did not come back within 60 s"
shake_case "after Android's restart, on" strikes 3.0 2; expect "after Android's restart, torch on" 1 0; cooldown
shake_case "after Android's restart, off" strikes 3.0 2; expect "after Android's restart, torch off" 0 1; cooldown

echo "--- measured, not asserted: the same kill without the exemption ---"
adb shell dumpsys deviceidle whitelist -$pkg
stop_detection
start_detection
mark "sticky, not exempt, kill -9"
kill9
if came_back 40; then unexempt_restart="came back"; else unexempt_restart="did not come back in 40 s"; fi
echo "measured: without the battery exemption the killed service $unexempt_restart"
adb shell dumpsys deviceidle whitelist +$pkg
stop_detection

echo "--- measured: Doze forced, with the exemption ---"
start_detection
adb shell input keyevent KEYCODE_HOME
adb shell input keyevent KEYCODE_SLEEP; sleep 2
adb shell dumpsys battery unplug
adb shell dumpsys deviceidle force-idle
echo "deviceidle: deep $(adb shell dumpsys deviceidle get deep | tr -d '\r'), light $(adb shell dumpsys deviceidle get light | tr -d '\r')"
mark "doze forced, exempt"
shake_case "Doze forced, on" strikes 3.0 2; expect "in forced Doze, torch on" 1 0; cooldown
shake_case "Doze forced, off" strikes 3.0 2; expect "in forced Doze, torch off" 0 1; cooldown
adb shell dumpsys deviceidle unforce
adb shell dumpsys battery reset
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
need(r"fit: threshold between 2\.00 and 3\.50 g on this accelerometer", "the range fit, unchanged on the emulator's ±4 g")
need(r"rate: delivered \d+\.\d\d Hz, asked 20000 us", "the delivered rate measured")
need(r"onboarding: .* -> START", "the one-button walk reaching START")
need(r"log: fire, peak [23]\.\d\d g, toggled true", "a fire logged as toggled")
need(r"not a shake: the fire of \d+ marked; torch put back true", "«Not a shake» putting the torch back")
need(r"start: foreground service on, restarted by the system; battery optimisation exempt true", "Android's restart, exempt")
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
c prox 5
onboard
expect_screen "Standard setting: reacts at 2.0 g"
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

echo "=== the notSticky build (the red for the restart) ==="
install "$notsticky_apk"
c prox 5
onboard
service_running || fail "the notSticky build's service is not running"
kill9
if came_back 60; then fail "the restart check passed on a build that never asks Android for a restart"; fi
echo "ok   the restart check caught the build patched to START_NOT_STICKY: no service after the kill"
c rest
echo "shake scenario passed"
