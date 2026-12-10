# Commission 2403 · Handlight: the double strike, detection with the app closed, no sensitivity choice, About and credits, a replayable test bench, v0.1.4 released

From 10/12/2026 12:44 to 14:10 CST. Claude Code headless in `~/proyectos/shake-light`, Opus 5.5, on PM 12.10.01's commission. Plan row 15.4.

| | |
|---|---|
| **Outcome** | **DONE AND PROVED ON THE EMULATOR AND THE JVM, RELEASED AS v0.1.4, NOT v0.1.3: the v0.1.3 tag already exists. TWO CRITERIA SHORT: «the same signing key» cannot be met (v0.1.3's debug key died with its CI runner), and no real hand's strike has met the detector (no phone attached).** |
| **Luis's acts** | 1. On his Honor, **uninstall Handlight, then install v0.1.4** (different debug signer). 2. Decide whether a persistent signing key is created and kept as a repository secret (a credential, so his). 3. Decide whether the UCI HAPT data may ever be committed (its licence forbids commercial use; it is not in the repository). |
| **Gesture** | Two sharp wrist strikes, 0.1 to 0.5 s apart, each at or above the threshold for at least 30 ms, with the hand quiet 0.5 s before and 0.6 s after. Default threshold 2.0 g; a one-time «strike twice» calibration sets it between 2.0 and 3.5 g. |
| **Commits, CI** | `6411460`, `80f3025`, `ede0e8c`, `3691473`, `9b9103e`, `6e9a298` on branch `c2403-double-strike`, then `dd74ef5` (screenshots), fast-forwarded to `main`. **Main run [48630510783](https://github.com/Grafica-Group/handlight/actions/runs/48630510783) on `dd74ef5`, all four jobs success.** |
| **Release** | [v0.1.4](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.4), pre-release, target `dd74ef5`, `handlight-v0.1.4-debug.apk`, 13,084,954 bytes, sha256 `8465078edd2d13aeb81670ae994e6d4537b8feab10838c60cc0dfe1654da3f7c`, equal to the APK job's line in run 48630510783; v2 signer `178b27a03bf88dccc56caffcec21853e050939c913727e2cc31bc723305e6562` |

## Premise, quoted first (12:44)

1. **«v0.1.2 is the latest release»: false.** `gh release list` showed v0.1.3 (C2383, 2026-12-09 22:37Z) as the latest. Its detector: a «shake» was 3 strokes above the threshold within 800 ms, with a 4-step sensitivity choice (Low 3.2, Medium 2.6, High 2.0 default, Very high 1.6 g).
2. **So «release v0.1.3» became v0.1.4, versionCode 5.** Replacing the existing v0.1.3 release would be an irreversible act on a published file, so it is Luis's. The pointer keeps the commissioned name `…-shake-light-v013.md` and says so.
3. **«The same signing key»: cannot be met.** Every release so far is a CI debug build; the debug keystore lives on a throwaway runner and is gone. Keeping one key across builds needs a keystore stored as a secret, which is a credential, so it is Luis's. No key was generated.
4. **Phone:** `adb devices` listed nothing. Nothing was installed on a real device.

## What was built

1. **Detector (`detect/StrikeFinder.kt`, `detect/ShakeDetector.kt`, pure Kotlin).**
   - A strike: the total acceleration rises to the threshold T, stays at or above 0.7 T for at least 30 ms (a table tap is shorter), and falls back under 0.7 T. Strikes closer than 100 ms merge (ringing).
   - A pair fires when two strikes are 100 to 500 ms apart, no strike came in the 500 ms before the first, nothing reached max(1.5 g, 0.75 T) in [first − 500, first − 150] ms or in [second + 150, second + 600] ms, and no third strike came. The decision is taken 600 ms after the second strike.
   - Free fall (under 0.4 g for 100 ms) blocks strikes for 1.5 s, so a dropped phone's landing is not a strike. Cooldown after a toggle: 1 s.
   - Ruled out: **keeping v0.1.3's 3-stroke rule with a lower threshold** (a snare double hit is two strokes, and a lower threshold walks into walking); **a fourth sensitivity step** (Luis ruled it out); **counting zero crossings** (a strike is one-sided).
2. **Calibration (`detect/Calibrator.kt`, `ui/CalibrationScreen.kt`).** Shown once on first start, again from the main screen. The user strikes twice; the threshold is the first of 0.6, 0.7, 0.8, 0.5, 0.9 × the weaker strike, clamped to [2.0, 3.5] g, that sits above any third peak, keeps the quiet windows quiet, and replays the recorded group to exactly one fire. One strike, or no candidate, is refused with its own message. Skipping keeps 2.0 g.
3. **The sensitivity choice is gone.** The old `sensitivity` key is removed on start.
4. **Detection with the app closed.** The foreground service already had `stopWithTask` false; it now logs `task removed` and keeps going. The toggle and the notification still stop it. `START_NOT_STICKY` is kept: after a process kill the service is not restarted unseen.
5. **About screen:** version name and code from the package, how it works, a battery settings button, privacy (no data collected, no internet permission), credits «Made by Grafica Group.», the licence list (checked in CI against the real runtime classpath by `ci/licences.py`), the Apache 2.0 text, and, in debuggable builds only, a 10 s accelerometer recorder that saves a CSV.
6. **Test bench.** `tools/make_traces.py` writes 10 synthetic traces; `emulator-recorder.csv` is the app's own recorder file pulled from the emulator in run 48624490854, byte-identical. `ShakeDetectorTest`, `CalibratorTest` and `TraceCsvTest` replay them on the JVM; `tools/simulate_detector.py` replays them through a Python mirror and exits 1 on any mismatch.

## Numbers: which are measured and which are assumed

| Number | Source |
|---|---|
| 2.0 g floor and default | **Measured on real data**, see below: at 1.6 g real walking fired 136 times in 40.7 min, at 2.0 g once. |
| 30 ms width, 100 to 500 ms gap, 500/600 ms quiet windows | **Assumed** from the gesture as described («a snare twice»), then checked on synthetic traces only. No real strike has been recorded. |
| 0.6 s latency after the second strike | A consequence of the quiet-after check; it is the price of rejecting walking. |
| 99 % / 89 % of modelled strikes caught at 50 / 25 Hz | The Python model, not a phone. A phone that delivers 25 Hz loses about 1 in 9 strikes. |

**Real data (UCI HAPT, waist-worn phone, 50 Hz), false fires, run on the Mac with `simulate_detector.py --hapt`:**

| Threshold | Walking 40.7 min | Upstairs 38.9 min | Downstairs 36.0 min |
|---|---|---|---|
| 1.6 g | 136 | 6 | 33 |
| 1.8 g | 8 | 0 | 16 |
| **2.0 g** | **1** | **0** | **1** |
| 2.5 g | 0 | 0 | 0 |
| 2.0 g, rhythm guard off (the red) | 2 | 0 | 98 |

The data's licence says «Any commercial use is prohibited». Handlight is a portfolio piece of a company, so the data was used for this measurement only and is not committed. Whether it may be is Luis's call.

## Reds and greens

**JVM, 40 tests, 0 failures in run 48630510783.** Each guard was planted red first by a flag:

| Case | Green | Red, same trace, guard off |
|---|---|---|
| Two strikes fire | 1 fire | v0.1.3's rule (3 strokes in 800 ms): 0 |
| One strike does not | 0 | `strikesRequired = 1`: 1 |
| Walking does not | 0 | rhythm guard off: 6 |
| Running does not | 0 | rhythm guard off: 3 |
| Dropped phone does not | 0 | free-fall guard off: 1 |
| Table taps do not | 0 | width guard off: 1 |
| Calibration | two strikes → 2.0 g; wind-up → 2.5917 g, which fires once | one strike refused, `ONE_STRIKE`; gentle strikes refused |
| Recorder file from the emulator | parses 498 samples, fires 1 | a malformed line is refused |

**Python mirror:** 29 cases ok, exit 0; with an expectation planted wrong it exits 1.

**Emulator, injected strikes through the console (`ci/shake.sh`), 56 «ok» lines in run 48630510783:**

1. Calibration with `strikes 3.5 2`: «reacts at 2.1 g», read on screen and in `shared_prefs` (2.1000361, within 0.005).
2. Two strikes at 3.0 g: torch on, then off. One strike, strikes at 1.9 g, and v0.1.3's 4-stroke shake: +0 / +0 each, each with its own logcat window showing the strike arrived and was refused.
3. Restart: the calibrated threshold persists. **Red:** a build whose `saveCalibration` is patched to memory only loses it.
4. App swiped away: the service survives, the torch toggles on and off. **Red:** a build patched to `stopWithTask="true"` logs «destroy: detection stops» while its process is alive, and +0.
5. Pocket guard and screen off: as before.

**APK job:** wrong targetSdk refused (exit 1), old label refused; aapt2 reads `versionCode='5' versionName='0.1.4'`, label Handlight. **Licence job:** the list without `androidx.` exits 1 (26 groups uncovered); the real list covers all 31.

**Instrumented, 17 tests, 0 failures:** calibration and About screens, 48 dp targets on every screen, with the 30 dp negative control.

**Release read-back:** downloaded with `curl` and no token into a fresh directory: 13,084,954 bytes, `shasum -c` OK, exit 0. **Red:** v0.1.3's sha256 against the same file: FAILED, exit 1. Its strings checked against v0.1.3's APK: «Calibrate the shake» and «Made by Grafica Group.» present, «Very high» gone.

## Not done, and why

- **No real strike measured:** no phone attached. The first hand that meets the detector is Luis's. If it misses, About › For testers is only in debug builds, which v0.1.4 is: «Record 10 s» and «Save trace» give the file a test can replay.
- **Same signing key:** see the premise. Measured, not assumed: a pure-Python reader of the APK v2 signing block (C2383's method) reproduced v0.1.3's recorded signer `9aeae40b…013a3` from its published APK (the control), then read v0.1.4's as `178b27a0…6562`. They differ, so v0.1.4 does not install over v0.1.3.
- **Makers' battery managers** (Honor's App launch, and others) may still kill the service when the app is closed; the emulator cannot reproduce that. About offers the battery settings, and the README names Honor's setting.
- No Play Console, account, key or payment touched.

## Method failure

1. **A compile error went to CI** (`detector.reset()` removed but still called): the Mac cannot build, and I did not search for callers before deleting it.
2. **I committed `__pycache__/*.pyc`**; removed and ignored.
3. **The first walking trace was not a control:** with the rhythm guard off it still read 0. Found only because the red was planted first.
4. **The quiet-before check first did nothing:** a 1 s history had already dropped the samples it reads. Same cause of discovery.
5. **I first set the floor at 1.6 g,** following C2383; real walking data refuted it (136 fires).
6. **`emulator.sh` lost the calibration skip** to an immediate force-stop (`apply()` is asynchronous), so run 2's screenshots stayed on calibration.
7. **The swipe gesture is flaky on the emulator:** run 2's red build kept its task three times. Removal now falls back by method. In the main run this build was removed by `stack-remove`, not by a swipe; the swipe green stands in run 48626529040.
8. **A stray chevron on About's Back row** went into a screenshot before I saw it.
9. **My first gestion commit was a bare `git commit` while the shared index held 1,546 files staged by other sessions.** It would have swept them all into my pointer's commit; only an unrelated commitments-gate red on another session's file (C2326) stopped it. The pointer went in with `git commit --only -- <path>`, as `7669aaf6`, one file.
10. **This report was first sealed with an end time ahead of the clock** (a guess at 14:00 written at 13:52) and with the seal leaving out its blank line; `bin/pointer-check` refused both.
11. **The signer difference was first asserted, not measured;** a review caught it and the reading above replaced it.

Filed: PARA none · Drive none · Asana none · claude.ai none · gestion: a pointer in `gestion/inbox/`

PARA: none - the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer


Deposit bytes above this line: 11773 · sha256 above this line: 8ef9d935cc33561f383999bb9486d6ca16a0ed531b38bd40586b53d456dd8a15
