# Commission 2278 · Portfolio: Shake Light, an Android app that toggles the flashlight with a shake

| | |
|---|---|
| **Plan row** | 15.4, `plans/10-growth.md` (Shake Light, portfolio piece) · re-issue of C2255, never launched · sent by PM 12.09.03 |
| **Session** | 09/12/2026 06:34 to 07:46 CST · Claude Code headless, `~/proyectos/shake-light`, Opus 5.5, the Mac's plan login · Browser: none |
| **Repository** | `Grafica-Group/shake-light`, private, created by this session (delegated) · branch `main` |
| **HEAD** | Code at `a01392f05cad36b1d4555c05cf75f09bf10e4837` · CI run 48312875038 green on that SHA, three jobs, read by `gh`, attempt 1 and its emulator rerun (attempt 2). This report is committed on top of it, and that commit's own run is read in the gestion pointer. |
| **Build** | GitHub Actions only. The Mac has no Java and no Android SDK; nothing was installed system-wide. |
| **Sent, paid, signed** | Nothing. No Play Console account, no payment, no release key, no publication. |

## 1. Premise, read at 06:34 CST

1. `~/proyectos/shake-light`: empty.
2. `Grafica-Group/shake-light`: did not exist (`gh repo view`, GraphQL «Could not resolve», exit 1).
3. Java: none. `/usr/bin/java` is the macOS stub, «Unable to locate a Java Runtime».
4. Android SDK: none. No `ANDROID_HOME` or `ANDROID_SDK_ROOT`, no `~/Library/Android/sdk`, and no adb, sdkmanager, gradle or emulator on the PATH.
5. So the build ran in CI only, and the unit tests too. gitleaks 8 and gh are on the Mac.

## 2. The PM's read, verified on primary pages

A web-fetch agent read each page on 09/12; quotes are verbatim.

| Claim | Verdict | Source and words |
|---|---|---|
| iOS has no background accelerometer | **Holds, from forum posts, not Apple documentation.** No background mode gives continuous accelerometer access; developers report Apple support engineers saying so. | developer.apple.com/forums threads 12923 and 841616 |
| Guideline 4.3 names flashlight apps as saturated | **Holds.** | 4.3(b): «Certain kinds of apps, such as dating, flashlight, sound effects, wallpaper, simple timers, and fortune telling, are well established on the App Store and we will not accept new submissions unless they offer a meaningfully different or improved experience.» |
| Play needs US$25 | **Holds.** | «There is a US$25 one-time registration fee.» (answer 6112435) |
| 12 testers for 14 days on a new personal account | **Holds, with the date.** | «Developers with personal accounts created after November 13, 2023, must run a closed test» «with a minimum of 12 testers who have been opted in continuously for at least 14 days» (answer 14151465) |

Also read on 09/12:

- **Foreground service types page:** `specialUse` needs `FOREGROUND_SERVICE_SPECIAL_USE` and the `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` property, with a Play Console declaration. The `camera` type needs «the CAMERA runtime permission», which `setTorchMode` does not use.
- **Android 17 behaviour changes:** nothing on foreground services, notifications, sensors, wake locks or the torch.
- **Play target API:** API 36 has been required since 31/08/2026.
- **Android 17 (API 37):** stable since 16/06/2026.

## 3. What was built

| Piece | Where | Note |
|---|---|---|
| Shake detector | `detect/ShakeDetector.kt` | Pure Kotlin. A stroke is the magnitude rising through 2.0, 2.6 or 3.2 g; 3 strokes in 800 ms make a shake. Rearm below 70 % of the threshold, at least 70 ms between strokes, 1 s cooldown. |
| Pocket guard | `detect/PocketGuard.kt` | Near under min(5 cm, max range); while near, strokes are discarded. |
| Battery-aware sampling | `detect/SamplingPolicy.kt` | 50 Hz; 25 Hz on Battery Saver or at 15 % and below unplugged; stops at 5 % and below unplugged. |
| Foreground service | `service/ShakeService.kt` | Type `specialUse`, notification with a Stop action, partial wake lock, `START_NOT_STICKY`, started only from the screen. |
| Torch | `torch/TorchController.kt` | `CameraManager.setTorchMode`, state from `TorchCallback`. |
| Screen | `ui/ShakeLightScreen.kt` | Compose, two CTAs, radio group, switch row, headings, live region, 56 dp targets. |
| Palette | `ui/theme/Palette.kt` | Fixed colours; `PaletteContrastTest` checks them. |
| Tests | `app/src/test` (29), `app/src/androidTest` (10) | JVM: detector, pocket guard, policy, contrast. Emulator: semantics, 48 dp, the real service. |
| Simulation | `tools/simulate_detector.py` | Python mirror of the detector; derives every expected count in the detector tests. |
| CI | `.github/workflows/ci.yml`, `ci/` | Unit and lint; debug APK read by `aapt2` and `apksigner`; Android 15 emulator tests and screenshots. |
| Docs | `README.md`, `CLAUDE.md` | README: how it works, the iOS limits, what Play needs, a verified and not-verified table. |

## 4. Decisions taken, with the options ruled out

1. **Versions pinned to what AGP declares, not to the newest.** Read from Maven and the release notes:
   - AGP 9.5.3, the latest stable. AGP 9.6 is a preview.
   - Kotlin and the Compose compiler plugin at 2.2.10, the KGP version AGP 9.5.3's POM depends on. Kotlin 2.5.0 was ruled out because it does not match AGP's own.
   - Gradle 9.6.1, AGP 9.5's default line. 9.9.3 was ruled out as unverified with AGP 9.5.
   - JDK 17 and the Compose BOM 2026.12.00. The libraries' stdlib is at most 2.2.20, which a 2.2.10 compiler reads.
2. **compileSdk 37.2.** Compose 1.13.1 requires 37.1 or later (CI run 1). 37.2 is the newest stable minor in Google's SDK repository, and the error recommended it.
3. **targetSdk 37**, the current API (Android 17). **minSdk 26** per the commission.
4. **Foreground service `specialUse`.**
   - `camera` was ruled out: it needs the CAMERA runtime permission, which the torch does not use.
   - No other fixed type fits.
   - Risk: Google can reject the `specialUse` reason at review.
5. **A partial wake lock while detection is on.**
   - A wake-up accelerometer was ruled out: most phones lack one, and at 50 Hz it wakes the CPU just as often.
   - A wake lock with a timeout was ruled out: detection would end silently while the notification still said it was on.
   - The cost is named in the README, as is the Android vitals risk.
6. **Saver rate 25 Hz, not 15.** The simulation catches only 46 to 75 % of shakes at 15 Hz, against 92 to 100 % at 25 Hz.
7. **Notification permission refused: detection still starts.** Android allows it, and the screen explains where the Stop control went. Blocking detection was ruled out because it would punish a valid choice.
8. **`START_NOT_STICKY`.** A system restart would be a background start of a `specialUse` service, which Android refuses.
9. **Flash `required="false"`,** so the app installs on the emulator and the CI can test it. The README tells the owner to reconsider before release.
10. **Fixed palette, not dynamic colour,** so the colours shipped are the ones the contrast test checked.
11. **Emulator API 35 (`google_apis`, x86_64),** the most established image for the runner action. Target 37 still applies to the APK, which the APK step reads.
12. **The app's copy «Shake … twice» was kept.** The critic flagged it against «3 strokes». Two back-and-forths give 3 or 4 strokes, so the copy is true; the README now explains it. Changing the copy would have made the committed screenshots stale.
13. **Package `group.grafica.shakelight`,** after the grafica.group domain.

## 5. Checks: a red per check, then the green

| Check | Red, provoked on purpose | Green |
|---|---|---|
| Detector tests in CI | `dd2c9b8` planted `plantedRedASingleJoltTriggers`. Run 48310411660: the unit job failed with «30 tests 1 failures» and «expected:<1> but was:<0>», on that test alone. The run shows «cancelled» overall because the revert's push cancelled its two later jobs, after the unit job had failed. | Run 48312875038 on `a01392f`: 29 tests, 0 failures (report downloaded and read) |
| APK read | In every run, the same step first runs `ci/assert-apk.sh` with target SDK 99: «FAIL targetSdkVersion: expected 99, read 37», «control ok … (exit 1)» | Same step, run 48312875038: package, target 37, min 26, debuggable, `apksigner verify` 0, DN «C=US, O=Android, CN=Android Debug» |
| APK artefact | Not applicable | Downloaded with `gh run download`: 13,014,888 B, sha256 `9a76ab9019f22755f0e2a1ca35fa08d1e570208a6363610e2850f3410219a909`, equal to the sha256 CI printed; `unzip -l` 133 entries, `classes*.dex` present |
| Signer DN match | Locally, a «CN=Grafica Release» DN reads «no» | Both apksigner formats read «yes» |
| 48 dp targets | `theSizeCheckCatchesASmallTarget`: a 30 dp box must be reported | `everyTargetIsAtLeast48dp`, 6 or more targets, on the emulator |
| Contrast | `aKnownFailingPairIsRejected` (#777 on #888 under 4.5), plus known values (21, 1, 4.54) | Dark and light pairs pass; computed first in Python: lowest text 6.62:1, lowest outline 4.53:1 |
| Gradle wrapper | Not applicable | Jar sha256 `497c8c2a…a9c7` equal to services.gradle.org's published 9.6.1 checksum; `wrapper-validation` in CI; distribution sha256 pinned |
| gitleaks before the first push | A scratch repository with planted AWS-style keys: exit 1, «leaks found: 2» | This repository: `gitleaks dir` exit 0 «no leaks found»; `--staged` exit 0 before every commit |
| Emulator screenshots | Runs 3 and 6 failed at the tap. Run 6: «never found 'Start shake detection' on screen» after 10 dumps. | After the wake fix: run 48312875038 attempt 1 and attempt 2 both green (2 of 2) |

## 6. CI history, read by `gh`

| Run | SHA | Result | Cause and fix |
|---|---|---|---|
| 48304968431 | `8f729f9` | Unit and APK failed; I cancelled the emulator job | `checkDebugAarMetadata`: Compose 1.13.1 needs compileSdk 37.1+. Set 37.2. |
| 48305921732 | `f6a1d2d` | APK failed; unit and emulator green | The signer line read empty. Made it diagnostic. |
| 48307443584 | `6e10e16` | APK and emulator failed | apksigner prints «V2 Signer: certificate DN:» for a v2-only APK; the tap ran before the button rendered. Fixed both. |
| 48308934554 | `7bd2fc4` | **Green**, 3 of 3 | Screenshots in `docs/` come from this run |
| 48310411660 | `dd2c9b8` | **Planted red**, unit failed as intended | Reverted |
| 48311311904 | `818283c` | Emulator failed at the tap; tests passed | Screen asleep or locked after the tests (assumed: the failing screen was never seen). Wake and keyguard dismiss added, plus diagnostics. |
| 48312875038 | `a01392f` (HEAD) | **Green**, 3 of 3, and the emulator rerun green | Final |

## 7. Design Reviewer Checklist and DS29/DS30, on the app's screens

The checklist (Google Doc 158wVxkr…) was read through the Drive connector. Its items are for websites; these were read against the five CI screenshots:

| Item | Reading |
|---|---|
| Colours are ADA compliant | **Passes for enabled elements**, by `PaletteContrastTest`. The disabled torch button (emulator, no flash) is faint; WCAG exempts it, and the line above it says why. Left as is. |
| Focus state passes contrast | Material 3 defaults. **Not measured.** |
| Text within buttons sits vertically centred | Passes, by eye on every screenshot |
| CTA font is very legible | Passes: titleMedium, 12.06:1 dark and 6.92:1 light |
| Max of two mobile CTAs | Passes: exactly two (detection, flashlight) |
| All pages have a title (h1) | Passes: «Shake Light» is a semantic heading, tested |
| Font hierarchy H1 > H2 > p | Passes: headlineMedium, then titleLarge, then body |
| Spacing consistent; no large gaps | Passes: 16 dp rhythm. The bottom of the screen is empty at 100 % because the content is short. |
| Content does not break at any size | Passes at 200 % font scale (screenshot, not an assertion) |
| Form fields and field text do not use red | Passes: no red anywhere |
| Hamburger, nav, heroes, menus, cards, popups | Not applicable: one screen, no navigation |

**DS29 (sticky CTA on phones) and DS30 (full-height hamburger menu):** both are website navigation rules and do not apply to a one-screen app. The checklist's own «max of two mobile CTAs», which DS29 absorbed, is met. Recorded as not applicable, not stretched to fit.

## 8. The Sonnet critic on the README

One fresh Sonnet agent read the README against the code and the screenshots, read-only. Its verdict was «publish after fixes».

**Applied:**

- A status line under the title and a verified/not-verified table.
- «Asks once» corrected.
- Both contrast minima (text 6.62, outline 4.53), «every enabled pair», and the disabled exemption.
- The back camera «or any».
- 200 % «a screenshot, not an assertion».
- Platform 37.2 named; the build comment fixed.
- «Designed to» for screen-off.
- The simulation committed as `tools/simulate_detector.py`, with the README's table taken from it.
- Estimates marked as estimates.
- The iOS wording narrowed; the iPhone Back Tap alternative added.
- Sources dated.
- Play: the trader, Advertising ID, audience, access, support email and category declarations; the release build not yet exercised; the `specialUse` rejection risk; the wake-lock vitals risk moved up; flash `required=false`.
- «Luis» replaced by «the owner»; the stroke, wake lock, D-U-N-S and Data safety glossed; versions in a table.
- Outline on surface added to the contrast test.

**Declined:** rewording the app's copy «twice» (decision 12 in §4).

## 9. Not verified, and open

1. **No physical phone.** The torch call, the detector's feel, screen-off detection and battery use rest on design and simulation. This is the next real check, and it needs a phone in hand.
2. **The release build** (R8 on) has never run. CI builds debug only, as commissioned.
3. **The screenshot failure's cause** was assumed (sleep or lock), not seen. The wake fix gave 2 green of 2; the diagnostics will show the screen if it recurs.
4. **Focus-state contrast** was not measured.

## 10. For Luis (reserved)

1. Whether to publish at all, and then the Play Console account and its US$25.
2. The release (upload) key.
3. The 12 testers for 14 days, if he uses a personal account.

The README's «Publishing on Google Play» section is the list. A test on his own Android phone (install the `shake-light-debug-apk` artefact) would settle §9.1.

Commits carry the co-author line «Claude Opus 5.5 <noreply [at] anthropic.com>».

Method failure: I wrote the CI's signer check to an apksigner output format I assumed («Signer #1») without reading the tool's output first, which cost two CI rounds. I fixed the emulator screenshot failure on a guessed cause (screen asleep) before seeing the failing screen, and its 2-of-2 green does not prove that cause. My first simulation ran unseeded, and its figures differed from the committed script's by up to 10 points, so the KDoc quoted numbers nobody could reproduce until the critic forced the script into the repository. One `rm -rf ./*` in a scratch folder was refused by the safety check: an unneeded removal that a fresh temp folder replaced.
PARA: none — the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer

Deposit bytes above this line: 15113 · sha256 above this line: 0dc8973c69a9d903a35af5a21053691497691a1a338e85ce73d87afd8cbe0f1d
