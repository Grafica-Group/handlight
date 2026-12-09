#!/usr/bin/env bash
# Reads an APK with aapt2 and checks its package, target SDK, min SDK, that it is debug-signed
# and debuggable, and, when LABEL is given, its application label (the launcher name).
# Usage: ci/assert-apk.sh APK PACKAGE TARGET_SDK MIN_SDK [LABEL]
# Exit 0 when every field matches, 1 when one does not, 2 on usage or a missing tool.
set -u
apk=${1:?apk}; pkg=${2:?package}; target=${3:?target}; min=${4:?min}; label=${5:-}
[ -f "$apk" ] || { echo "no such APK: $apk"; exit 2; }
bt=$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1)
aapt2="$bt/aapt2"; apksigner="$bt/apksigner"
[ -x "$aapt2" ] || { echo "aapt2 not found under $ANDROID_HOME/build-tools"; exit 2; }
badging=$("$aapt2" dump badging "$apk") || { echo "aapt2 could not read $apk"; exit 2; }
fail=0
check() { # name expected actual
  if [ "$2" = "$3" ]; then echo "ok   $1 = $3"; else echo "FAIL $1: expected $2, read $3"; fail=1; fi
}
printf '%s\n' "$badging" | grep -E "^(package|application-label|application):" | sed 's/^/     aapt2: /'
check package "$pkg" "$(printf '%s\n' "$badging" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")"
check targetSdkVersion "$target" "$(printf '%s\n' "$badging" | sed -n "s/^targetSdkVersion:'\([^']*\)'.*/\1/p")"
check minSdkVersion "$min" "$(printf '%s\n' "$badging" | sed -n "s/^minSdkVersion:'\([^']*\)'.*/\1/p")"
[ -n "$label" ] && check application-label "$label" "$(printf '%s\n' "$badging" | sed -n "s/^application-label:'\([^']*\)'.*/\1/p")"
check debuggable yes "$(printf '%s\n' "$badging" | grep -q "^application-debuggable" && echo yes || echo no)"
cert=$("$apksigner" verify --verbose --print-certs "$apk" 2>&1); signer_rc=$?
# v1-only APKs print «Signer #1 certificate DN:», v2+ «V2 Signer: certificate DN:» (CI run 48307443584).
dn=$(printf '%s\n' "$cert" | sed -n 's/^.*[Ss]igner.*certificate DN: //p' | head -1)
check "apksigner verify" 0 "$signer_rc"
check "debug signer (CN=Android Debug in the DN)" yes "$(case "$dn" in *"CN=Android Debug"*) echo yes;; *) echo no;; esac)"
[ -n "$dn" ] && echo "     DN: $dn" || { echo "     apksigner said:"; printf '%s\n' "$cert" | head -15 | sed 's/^/       /'; }
exit $fail
