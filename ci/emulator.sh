#!/usr/bin/env bash
# Runs inside the emulator: instrumented tests, then screenshots of the real app for the README.
# The CI emulator has no flashlight, so the torch button shows disabled with its explanation.
set -eux
./gradlew --no-daemon connectedDebugAndroidTest
./gradlew --no-daemon installDebug
mkdir -p screenshots
pkg=group.grafica.shakelight
adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS
shot() { # name
  sleep 3
  adb exec-out screencap -p > "screenshots/$1.png"
}
launch() {
  adb shell am force-stop $pkg
  adb shell am start -W -n $pkg/.ui.MainActivity
}
tap() { # text: retries the dump until the node is on screen, and fails loudly when it never is
  local xy=""
  for i in 1 2 3 4 5 6 7 8 9 10; do
    adb shell uiautomator dump /sdcard/ui.xml
    adb pull /sdcard/ui.xml ui.xml
    if xy=$(python3 ci/tap.py ui.xml "$1"); then break; fi
    xy=""; sleep 2
  done
  if [ -z "$xy" ]; then
    echo "never found '$1' on screen; texts in the last dump:"
    python3 -c "import sys,xml.etree.ElementTree as E;print([n.get('text') for n in E.parse('ui.xml').iter('node') if n.get('text')])"
    adb exec-out screencap -p > screenshots/failure.png
    exit 1
  fi
  adb shell input tap $xy
}
# After the test run the screen may have slept or locked (CI run 48311311904): wake it and keep it on.
adb shell settings put system screen_off_timeout 1800000
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell settings put system font_scale 1.0

adb shell cmd uimode night yes
launch; shot dark
adb shell cmd uimode night no
launch; shot light

adb shell cmd uimode night yes
launch
tap "Start shake detection"
shot dark-detecting
adb shell cmd statusbar expand-notifications
shot notification
adb shell cmd statusbar collapse
tap "Stop shake detection"

# The checklist's "content does not break" item, at Android's largest font scale.
adb shell settings put system font_scale 2.0
launch; shot dark-font-200
adb shell settings put system font_scale 1.0
ls -l screenshots
