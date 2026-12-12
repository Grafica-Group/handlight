#!/usr/bin/env python3
"""ci/permissions.py BADGING_TXT: reads `aapt2 dump badging` output and checks the APK's permissions (Commission 2440).

- No android.permission.INTERNET: the shake log stays on the phone because the app cannot send it anywhere.
- android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS present: the first launch asks for the exemption.

Exit 0 when both hold, 1 when one does not, 2 on usage. CI runs it first on a copy with an INTERNET line added,
which must exit 1, so a green here is not a parser that reads nothing.
"""
import re
import sys

if len(sys.argv) != 2:
    print(__doc__)
    sys.exit(2)
text = open(sys.argv[1]).read()
perms = re.findall(r"^uses-permission: name='([^']+)'", text, re.M)
print(f"permissions read: {len(perms)}")
for p in perms:
    print(f"  {p}")
if not perms:
    print("FAIL: no uses-permission line read; the badging is not what this script expects")
    sys.exit(1)
bad = 0
if 'android.permission.INTERNET' in perms:
    print("FAIL: the APK asks for android.permission.INTERNET")
    bad = 1
if 'android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS' not in perms:
    print("FAIL: the APK does not ask for REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")
    bad = 1
if not bad:
    print("ok   no INTERNET; REQUEST_IGNORE_BATTERY_OPTIMIZATIONS present")
sys.exit(bad)
