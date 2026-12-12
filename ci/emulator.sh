#!/usr/bin/env bash
# Runs inside the emulator: instrumented tests, then screenshots of the real app for the README.
# The CI emulator has no flashlight, so the torch button shows disabled with its explanation.
set -eux
pkg=group.grafica.shakelight
adb shell getprop ro.build.fingerprint

# System apps on the loaded CI emulator go unresponsive, and their «isn't responding» dialog then covers
# the screen (run 48325668908, attempts 1 and 2: Messages, then Pixel Launcher). Global setting
# hide_error_dialogs=1 makes ActivityTaskManagerService stop showing error dialogs (it is read again by a
# content observer when it changes), and AppErrors then kills the unresponsive app instead of asking.
# Source: AOSP android15-release, ActivityTaskManagerService.java and AppErrors.java (Commission 2297).
# The control at the end of this script provokes the dialog with the setting off, and fails if it is hidden.
adb shell settings put global hide_error_dialogs 1

mkdir -p screenshots
shot() { # name
  sleep 3
  adb exec-out screencap -p > "screenshots/$1.png"
}
launch() {
  adb shell am force-stop $pkg
  adb shell am start -W -n $pkg/.ui.MainActivity
}
texts() { # the texts of the nodes in ui.xml
  python3 -c "import sys,xml.etree.ElementTree as E;print([n.get('text') for n in E.parse('ui.xml').iter('node') if n.get('text')])"
}
tap() { # text: retries the dump until the node is on screen, and fails loudly when it never is
  local xy=""
  for i in 1 2 3 4 5 6 7 8 9 10; do
    adb shell uiautomator dump /sdcard/ui.xml || true
    adb pull /sdcard/ui.xml ui.xml || true
    if xy=$(python3 ci/tap.py ui.xml "$1"); then break; fi
    xy=""; sleep 2
  done
  if [ -z "$xy" ]; then
    echo "never found '$1' on screen; texts in the last dump:"
    texts || true
    adb exec-out screencap -p > screenshots/failure.png
    exit 1
  fi
  adb shell input tap $xy
}
# The setting stops new dialogs only. The runner hands over after boot completes, so an app that went
# unresponsive during boot can already have one on screen (run 48334665771: the setting was applied first
# and «Pixel Launcher isn't responding» still sat over the README screenshots). Sweep: log, dismiss, verify.
sweep() { # label
  echo "sweep $1: hide_error_dialogs=$(adb shell settings get global hide_error_dialogs | tr -d '\r'); ANR windows and am_anr events"
  adb shell dumpsys window windows | grep "Application Not Responding" || echo "sweep $1: no ANR window"
  adb logcat -d -b events | grep am_anr || echo "sweep $1: no am_anr event"
  for i in 1 2 3; do
    adb shell dumpsys window windows | grep -q "Application Not Responding" || return 0
    echo "sweep $1: a dialog is on screen, closing it"
    tap "Close app"
    sleep 3
  done
  if adb shell dumpsys window windows | grep -q "Application Not Responding"; then
    echo "sweep $1: an ANR dialog is still on screen after three closes"
    adb exec-out screencap -p > screenshots/failure.png
    exit 1
  fi
}
sweep start

./gradlew --no-daemon connectedDebugAndroidTest
./gradlew --no-daemon installDebug
adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS
# After the test run the screen may have slept or locked (CI run 48311311904): wake it and keep it on.
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell settings put system font_scale 1.0
sweep screenshots

# First start is one button (C2440): it asks for the battery exemption through the system's dialog, then starts.
adb shell cmd uimode night yes
launch; shot start
tap "Start Handlight"
for i in 1 2 3 4 5 6; do
  adb shell uiautomator dump /sdcard/ui.xml || true
  adb pull /sdcard/ui.xml ui.xml || true
  if python3 ci/tap.py ui.xml "Allow" >/dev/null; then break; fi
  sleep 2
done
shot battery-dialog
tap "Allow"
sleep 3
shot dark-detecting
adb shell cmd statusbar expand-notifications
shot notification
adb shell cmd statusbar collapse
tap "Shake detection"
sleep 2
launch; shot dark
adb shell cmd uimode night no
launch; shot light

adb shell cmd uimode night yes
launch
adb shell input swipe 540 1800 540 700 300; sleep 1
tap "Shake log"
shot log
launch
adb shell input swipe 540 1800 540 700 300; sleep 1
tap "About Handlight"
shot about

# The checklist's "content does not break" item, at Android's largest font scale.
adb shell settings put system font_scale 2.0
launch; shot dark-font-200
adb shell settings put system font_scale 1.0
ls -l screenshots

# What the setting did in the screenshot phase: any ANR the system logged, which no dialog showed.
adb shell settings get global hide_error_dialogs
adb logcat -d -b events | grep am_anr || echo "no am_anr in the events log before the control"

# Control, after the screenshots so the phase above runs as shipped. Freeze Handlight in the foreground
# and touch it: the input dispatcher declares it not responding. With the setting off the dialog must
# appear (the red: what broke attempts 1 and 2); with it on the app must be killed with no dialog.
anr_window() { adb shell dumpsys window windows | grep -q "Application Not Responding: $pkg"; }
freeze() { # pid: SIGSTOP as the app's own uid (debug build), root as the fallback
  adb shell run-as $pkg kill -STOP "$1" || adb shell su 0 kill -STOP "$1"
}
provoke() { # freezes a fresh launch and touches it once; prints the pid
  launch >&2
  sleep 2
  local pid; pid=$(adb shell pidof $pkg | tr -d '\r')
  freeze "$pid" >&2
  # One tap, on the title, above where the dialog draws: the injection blocks until the ANR is declared
  # (30 s in run 48336084979), and a second tap at the centre landed on «Close app» and killed the app.
  date +%T >&2
  adb shell input tap 540 300 >&2
  date +%T >&2
  echo "$pid"
}

adb shell settings put global hide_error_dialogs 0
pid=$(provoke)
seen=""
for i in $(seq 1 60); do
  if anr_window; then seen=yes; break; fi
  sleep 3
done
if [ -z "$seen" ]; then
  echo "control failed: with hide_error_dialogs=0 a frozen $pkg (pid $pid) raised no ANR dialog in 180 s"
  adb logcat -d -b events | grep am_anr || true
  adb exec-out screencap -p > screenshots/control-red-missing.png
  exit 1
fi
sleep 3
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml ui.xml
texts
if ! texts | grep -q "isn't responding"; then
  echo "control failed: the ANR window exists but the dump that failed attempts 1 and 2 shows no «isn't responding»"
  adb exec-out screencap -p > screenshots/control-red-missing.png
  exit 1
fi
adb exec-out screencap -p > screenshots/control-red.png
tap "Close app"
sleep 3
if anr_window; then echo "control failed: the provoked dialog did not close"; exit 1; fi
echo "control red ok: with the setting off the dialog appeared, was read by the dump, and was closed"

adb shell settings put global hide_error_dialogs 1
pid=$(provoke)
killed=""
for i in $(seq 1 60); do
  if anr_window; then
    echo "control failed: with hide_error_dialogs=1 the ANR dialog still appeared"
    adb exec-out screencap -p > screenshots/control-green-dialog.png
    exit 1
  fi
  if ! adb shell pidof $pkg >/dev/null; then killed=yes; break; fi
  sleep 3
done
if [ -z "$killed" ]; then
  echo "control failed: with hide_error_dialogs=1 the frozen $pkg (pid $pid) was never declared not responding"
  adb logcat -d -b events | grep am_anr || true
  exit 1
fi
sleep 3
adb shell uiautomator dump /sdcard/ui.xml
adb pull /sdcard/ui.xml ui.xml
texts
if texts | grep -q "isn't responding"; then
  echo "control failed: an «isn't responding» text is on screen with the setting on"; exit 1
fi
adb logcat -d -b events | grep "am_anr.*$pid,$pkg"   # this pid's ANR, not the red half's
echo "control green ok: the system logged the ANR, killed pid $pid and showed no dialog"
