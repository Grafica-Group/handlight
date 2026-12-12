#!/usr/bin/env bash
# Runs inside each emulator of the API matrix (26, 30, 34; 35 runs emulator.sh and shake.sh): the instrumented
# tests, then the installed app's facts read from the system. Commission 2440.
set -eux
pkg=group.grafica.shakelight
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
echo "API level $api, $(adb shell getprop ro.build.fingerprint | tr -d '\r')"
adb shell settings put global hide_error_dialogs 1 || true
./gradlew --no-daemon connectedDebugAndroidTest
./gradlew --no-daemon installDebug
adb shell dumpsys package $pkg | grep -m1 -o 'versionName=[^ ]*'
echo "matrix API $api passed"
