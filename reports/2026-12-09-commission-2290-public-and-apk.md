# Commission 2290 · Shake Light public on GitHub, an installable APK release, and test steps for a phone and a Mac

| | |
|---|---|
| **Plan row** | 15.4, `plans/10-growth.md` · sent by PM 12.09.04 · Luis, 09/12 08:18 to 08:22 local, by the question tool: «Public on GitHub, no Play yet. How can I test it on my phone? How can I test it on my Mac?» |
| **Session** | 09/12/2026 08:24 to 08:35 CST · Claude Code headless, `~/proyectos/shake-light`, Opus 5.5, the Mac's plan login · Browser: none |
| **Repository** | `Grafica-Group/shake-light`, now PUBLIC · release `v0.1.0` on `be15d06` · README commit `e2af69c` |
| **Sent, paid, signed** | Nothing installed on the Mac, no Play account, no fee, no release key. The visibility flip and the release are the publication Luis asked for. |

## 1. Premise, read at 08:24 CST

1. C2278 had exited: `bin/lanes` in gestion showed ENDED, exit=0 at 08:22:51.
2. main = origin/main = `be15d06`, and the tree was clean after a fetch.
3. The repository was PRIVATE, and `gh release list` printed nothing (exit 0).

## 2. Hygiene before going public (the method of C2272 and C2273)

| Check | Result | Red, same run |
|---|---|---|
| gitleaks, all refs | 9 commits, ~126 KB, no leaks, exit 0 | A throwaway clone with a planted AWS key, committed then removed: exit 1, 1 leak, RuleID `aws-access-token`. The clone was removed. |
| Every blob in history (150 objects) for `/Users/` or `/home/`, the real name, an address, e-mails | No home path, no name, no address. One e-mail-shaped byte run is inside `docs/screenshots/notification.png`: noise. | The same scanner on a clone with a planted `/Users/someone` line: 1 hit. |
| Commit metadata | All 9 commits carry the owner's name as author and `luis [at] grafica.group`. Kept: `headless-wp` and `vip-blocks` went public with the same author line (C2271 left it to Luis), and a rewrite would need a force-push. | none |
| The APK, now a public file | No `/Users/` and no owner surname in its bytes | none |
| CLAUDE.md, true when public | AGP 9.5.3, Kotlin 2.2.10, Gradle 9.6.1, JDK 17, targetSdk 37, minSdk 26, no `kotlin-android`: all match the build files. Reserved to Luis: Play, the key and any publication; still true. | none |
| CI exposure | The workflow uses no `secrets.`. Its artefacts are test reports, the APK and emulator screenshots. | none |
| README | «The source is private ... shown on request» would be false once public. Changed to «public to read; all rights reserved. No open-source licence is granted.» Choosing an open licence is left to Luis. | none |

## 3. Public

- `gh repo edit --visibility public --accept-visibility-change-consequences`: exit 0, and `gh` then read PUBLIC.
- Signed out, `https://github.com/Grafica-Group/shake-light` returned 404 before the flip, which is the red. It still returned 404 at 08:26:05 and 08:26:16, then 200 at 08:26:27. The API URL also returned 200. The flip's own time was not read, so the delay is not measured.

## 4. Release v0.1.0

- **Asset:** CI run 48317674795 on `be15d06` (success), artefact `shake-light-debug-apk`, renamed `shake-light-v0.1.0-debug.apk`. 13,014,888 B, the same size C2278 reported.
- **sha256:** `701d2ab8446795a831a2b3727e66f7910eb334f9a75463ac6c6bc183c61ab246`, written in the notes.
- **Decisions:**
  - Tagged on `be15d06`, the commit whose run built the file. Ruled out: a new build from the README commit, which only adds a second debug signature.
  - Marked pre-release, because it is debug-signed and untried on a phone. Ruled out: «Latest», which would overstate it.
  - The app's own `versionName` is 1.0.0 (code 1) while the release is v0.1.0, as the commission names it. No app change was allowed, so the notes and the README both say so.
- **Signed out:**
  - The asset URL returned 200 with 13,014,888 B. Its sha256 equals the hash in the notes (compared by a shell test, exit 0).
  - A made-up asset, `shake-light-v9.9.9-nonexistent.apk`, returned 404. The release page returned 200.
- **Notes** also say: the file is debug-signed, a later build may need an uninstall first, and the flashlight itself is unverified.

## 5. README «Try it»

- **Placed** after the screenshots, before «What it does». It has two paths:
  - **Phone:** open the release on the phone, download, allow the browser to install unknown apps, get past Play Protect, install. Then the flashlight button, starting detection and the notification, two shakes with the screen on and off, and High if nothing happens. Then stopping, uninstalling, and switching the browser permission back off. Results go to a GitHub issue; issues are on.
  - **Mac:** Android Studio, the Apple-silicon `.dmg`, an arm64 system image, drag the APK onto the emulator. It says the emulator has no flash, so the button is greyed out with «This phone has no flashlight».
- **Google's figures,** read 09/12 and checked by me against the page text, because the fetch agent's requirements came from a model summary:
  - 1.5 GB for each Mac `.dmg`. Studio with the emulator needs macOS 12, Apple M1 or newer, 16 GB RAM and 16 GB free disk.
  - «You might need up to 6GB of additional storage for each additional AVD created».
  - «might take a minute or so to launch for the first time». Google gives no download or setup time, and the README says so.
- **This Mac:** its figures are in the gestion pointer, not in this public file. It clears every minimum.
- **A finding that shaped the Mac path:** on a device with no flash, `TorchController.set` returns false and the app shows nothing else. So a shake detected on the emulator has no visible effect. The README says the shake can only be checked on a real phone. It names the virtual sensors (Move sliders, Proximity) without promising a test.
- **Sonnet critic:** one P1. The `.dmg` comes in Intel and ARM files of the same size, and x86 images do not run on Apple silicon. Fixed, after checking both on Google's page.
  - Applied: P2 2 (the image download, the 6 GB per AVD), P2 3 and 4 (the emulator cannot imitate a shake; the pocket guard can only be switched), P2 5 (where to report: an issue), P2 6 (only Android 13+ asks for notifications). Also P3 7, 8, 9, 10 and 12.
  - Skipped: P3 11, because the setup-time line already says Google gives none, and P3 13, because Low adds nothing to a test.
- **Checks:**
  - All 7 links in the section returned 200 signed out. A made-up tag, v9.9.9, returned 404.
  - The section has 0 em and 0 en dashes. Appending one gave 1, which is the red.
- **DS29 and DS30** (a sticky call to action, a full-height phone menu) are web-page rules. A README is rendered by GitHub with its own CSS and has no menu, so neither can apply. DS35's no-dash rule was kept in the new text.
- **CI on `e2af69c`:** run 48324660153, success, read with `gh run watch --exit-status` (exit 0, read directly): Debug APK, Unit tests and lint, and Instrumented tests (emulator) all green. The run carries its own reds: the wrong-SDK APK check and the 30 dp control.

## 6. For Luis

1. Try the phone path; it is the first test on real hardware. Report the model, the sensitivity, and the shake with the screen on and off, in an issue.
2. Licence: the source is public but «all rights reserved». An open licence is his call.
3. The Mac path costs about 1.5 GB to download plus the SDK and an emulator image (up to 6 GB). Nothing was installed by this session.

Method failure: I read the signed-out 404 straight after the flip as a possible failure before allowing for propagation; a single read would have reported a public repository as unreachable. My first «Try it» missed the Intel and ARM split in Google's own download table, which I had in the fetch agent's report and did not use; the critic caught it. The Mac requirements reached me as a model summary and needed a second, verbatim read. I wrote the emulator shake steps before reading `TorchController`, and only that read showed a detected shake is invisible there.
PARA: none — the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer

Deposit bytes above this line: 8081 · sha256 above this line: bdf2524590a379cb05d4c01aebd4a4c5b03c5a634cd6daef5938fc85a47da817
