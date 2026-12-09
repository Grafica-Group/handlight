# Commission 2383 · Handlight sensitivity: a Very high step at 1.6 g, High the default, v0.1.3 released, a tester note

From 09/12/2026 16:09 to 16:38 CST. Claude Code headless in `~/proyectos/shake-light`, Opus 5.5, on PM 12.09.13's commission. Plan row 15.4.

| | |
|---|---|
| **Outcome** | **DONE AND PROVED ON THE EMULATOR, RELEASED, WITH ONE CRITERION SHORT: only the 1.6 g floor derives from C2379's measured magnitudes; the other three thresholds are C2278's simulation. NOT INSTALLED: the phone is not reachable. The note is written and not sent.** |
| **Luis's act** | **Send the tester note** (`reports/2026-12-09-commission-2383-tester-note.txt`, open in Chrome). For his own Honor: v0.1.3 does not install over v0.1.2 (different debug signer), so uninstall Handlight first. |
| **Steps** | Low 3.2 g · Medium 2.6 g · **High 2.0 g, the new default** · **Very high 1.6 g, new**. Stored by name in SharedPreferences, as before. |
| **Commits, CI** | `e20a63b` feature and `6845dd6` screenshots (branch `c2383-sensitivity`, run 48418114655, green), fast-forwarded to `main`; `6530bda` CI fix. **Run #20, [48420709428](https://github.com/Grafica-Group/handlight/actions/runs/48420709428), all four jobs success**, `gh run watch --exit-status` exit 0. Run #19 on `6845dd6` failed; see below. |
| **Release** | [v0.1.3](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.3), pre-release, target `6530bda`, `handlight-v0.1.3-debug.apk`, 13,015,324 bytes, sha256 `58de4deb4bc4f468227fc1496eff0692a6e0747619558d957c9da6d14d07305a`, equal to the APK job's `sha256sum` line in run #20 |

## Premise, quoted first (16:09)

1. **C2379's fix is on `main` and released.** `8e72b0c` is on `main`, tagged `v0.1.2`; `gh release list` shows «Handlight 0.1.2 (debug APK), Pre-release, v0.1.2, 2026-12-09T22:02:23Z».
2. **«The threshold C2379 set»: C2379 set none.** Its report, Suspects 2: «The detector's parameters are untouched». The default it left was Medium, 2.6 g, from C2278. I took 2.6 g as the threshold to step from.
3. **The control already existed.** v0.1.0 had a three-step radio group on the main screen (Low 3.2, Medium 2.6, High 2.0), kept in SharedPreferences. So the work was a fourth step, a new default, and proofs. «At least three steps» was already met.
4. **«Each step's threshold taken from C2379's measured magnitudes»: C2379 measured no hand.** Its magnitudes are:
   - the Honor at rest, 9.74 to 9.89 m/s² (0.993 to 1.009 g);
   - injected strokes read by the app as 3.20 g;
   - an injected peak of 2.20 g that did nothing at 2.6 g.
   
   Only the new floor is derived from them. The other three thresholds are C2278's simulation, kept.
5. **Phone:** `adb devices -l` listed no device at 16:09 and at 16:37, exit 0 both times.

## The steps and their derivation

| Step | Threshold | Source |
|---|---|---|
| Low | 3.2 g | C2278's simulation; C2379's 3.2 g injections arrived as 3.20 g |
| Medium | 2.6 g | C2278; the default until v0.1.2; C2379's 2.2 g did nothing there |
| **High, default** | 2.0 g | C2278; one step more sensitive than 2.6 g, as decided |
| **Very high** | 1.6 g | The floor. A stroke re-arms below 0.7 × threshold. The Honor's rest band tops at 1.009 g, so the re-arm level must stay above it: 1.6 g gives 1.12 g. At 1.44 g or less the re-arm level is at or under 1 g, and a phone settling at rest would not re-arm. |

Ruled out:
- **High as default and top step.** Then no step is more sensitive than the default, and the commission's red/green («toggles nothing at the lowest, toggles at the highest», with a shake below the default) cannot be built.
- **A fifth step under 1.6 g.** That breaks the re-arm margin above.
- **Changing the re-arm fraction.** That re-derives every detector count, against CLAUDE.md's rule, for an unmeasured gain.

## Simulation first (`tools/simulate_detector.py`, on the Mac)

- Exit 0. All 21 cases ok, 6 of them new:
  - rest and slow tilt at Very high: 0;
  - three 1.8 g strokes: 1 at Very high, 0 at High, 0 at Low;
  - three 1.4 g strokes at Very high: 0.
- **Red:** the same script with Very high at 2.0 g printed «BAD 1.8 g strokes, VERY_HIGH: 0 (test expects 1)», exit 1.
- **A weakness, recorded in the README:**

  | Very high's detection rate | 50 Hz | 25 Hz (battery saver) | 15 Hz |
  |---|---|---|---|
  | Very high | 98 % | **64 %** | 18 % |
  | High, for comparison | 100 % | 92 % | 46 % |

  The simulated shake moves sideways on gravity, so its total never drops below 1 g. It crosses Very high's 1.12 g re-arm level only near each turn, which 25 Hz often misses. A real hand drops below 1 g, so the real figure may be better; it is unmeasured.

## Code (`e20a63b`)

- `detect/Sensitivity.kt`: `VERY_HIGH(1.6f)`; `DEFAULT = HIGH`. Names unchanged, so stored values keep their meaning.
- `ui/ShakeLightScreen.kt` and `strings.xml`:
  - High reads «High: a light shake (the default)»;
  - new «Very high: a gentle shake is enough».
- Tests:
  - `ShakeDetectorTest`: three new tests (Very high against 1.8 and 1.4 g, rest and tilt, and the default one step above Medium). **37 unit tests**, counted by `@Test` and read as «37 tests, 0 failures» in run #20's report.
  - `ShakeLightScreenTest`: asserts High is chosen at first, then chooses Very high. The 10 instrumented tests pass.
- `versionCode 4`, `versionName 0.1.3`. README:
  - a «Sensitivity steps» table with the derivation above;
  - the four-column simulation table and the 25 Hz caveat;
  - the CI description and the verified/not-verified table;
  - the v0.1.3 links;
  - screenshots from run 48418114655 that show four steps.

## Reds and greens, one run (#20, job `shake`, 148720889186)

Verdicts are the torch's on and off events in `dumpsys media.camera`, as in C2379. 32 «ok» lines, 0 «FAIL».

| Case | Injected | Torch on / off | Verdict |
|---|---|---|---|
| Fresh install, chosen row read from the screen | | | ok, «High: a light shake (the default)» |
| Default High (2.0 g) | 1.8 g | +0 / +0 | ok |
| **Low (3.2 g), the lowest step: the red** | 1.8 g | **+0 / +0** | ok |
| **Very high (1.6 g), the highest step: the green** | 1.8 g ×2 | **+1 / +0, then +0 / +1** | ok |
| Preferences file before restart | | | holds `<string name="sensitivity">VERY_HIGH</string>` |
| `am force-stop`, `pidof` empty, relaunch | | | ok, screen shows Very high |
| After the restart, Very high still in force | 1.8 g ×2 | +1 / +0, then +0 / +1 | ok |
| **No-persistence build: the red for the restart check** | | | ok, Very high fell back to High after force-stop. Its `settings.xml` did not exist. |
| C2379's cases, unchanged | 3.2 g | as in C2379 | all ok: v0.1.1 far and 0, proximity 0 green, guard covered, uncovered, screen off |

- **The app's own lines** (logcat, tag `Handlight`):
  - `settings: sensitivity HIGH (2.0 g)`, then `LOW (3.2 g)`, then `VERY_HIGH (1.6 g)`, applied to the running service;
  - `stroke 1: 1.80 g, threshold 1.6 g`;
  - every stroke and peak read as 1.8 or 3.2 g, as injected.
  
  The script's own peak check would pass on the Very high case alone, so I read the saved `handlight-log.txt` of run #20 in windows, one per case:

  ```
  default High, after the last 3.2 g stroke, before «settings: sensitivity LOW»:
    peak of the last second: 1.80 g   (twice; no stroke, no shake line)
  Low, from «settings: sensitivity LOW (3.2 g)» to «VERY_HIGH»:
    peak of the last second: 1.80 g   (twice; no stroke, no shake line)
  Very high, from «settings: sensitivity VERY_HIGH (1.6 g)»:
    stroke 1: 1.80 g, threshold 1.6 g
    stroke 2: 1.80 g, threshold 1.6 g
    shake: stroke 1.80 g completed it; torch on requested, accepted true
    torch state: on
    ... then the same for torch off, and «torch state: off»
  ```

  So at High and at Low the 1.8 g arrived and was ignored; it was not lost.
- **How the no-persistence build is made.** It is built in the same job: a Python patch replaces `setSensitivity`'s write with an in-memory update. The patch refuses to run if the line is absent. Tested on the Mac: it applies once with exit 0, and exits 1 on an already-patched file.

## Run #19, a failure that was not the feature

- Run #19 on `6845dd6` failed at v0.1.1's first «Start shake detection», before any new case.
- `shake-evidence/ui.xml` holds «Pixel Launcher isn't responding · Close app · Wait». It is a boot-time ANR dialog, the one C2297 sweeps in `ci/emulator.sh`; `ci/shake.sh` never had the sweep.
- `6530bda` makes `dump()` close such a dialog and log it.
- That fix is proved only against a fake `adb` on the Mac, which served the real dialog dump twice and then a clean one: two taps at the «Close app» centre, then return. **Run #20 met no dialog, so CI has not exercised it.**

## Release, read back

1. Run #20's artefact: `shasum -c` against the APK job's `58de4deb…305a`, OK.
2. Content: «Very high: a gentle shake» is in v0.1.3's resources and absent from v0.1.2's.
3. `gh release create v0.1.3 --target 6530bda --prerelease`, exit 0. The release page gives HTTP 200, `isPrerelease: true`.
4. Read back with `curl` and no token into a fresh directory: `shasum -c` OK, exit 0. **Red:** v0.1.2's hash against the same file, FAILED, exit 1.
5. Signer, v2 first certificate, by a pure-Python parser of the signing block.
   - Control: it reproduced C2379's v0.1.2 signer `471cb9e1…02bb`.
   - v0.1.3: `9aeae40b8159a5f3b405d532f581228a8ef740b8cd3f0ee15353ddde1ed013a3`.
   - They differ, so v0.1.3 needs an uninstall first. The release notes, the README and the tester note say so.
   - Ruled out: committing a fixed debug keystore to stop this. That is key material in a public repository, next to what is reserved to Luis.

## Tester note

`reports/2026-12-09-commission-2383-tester-note.txt`:
- English 65 words, Spanish 63, counted by `python3`. The counter said OVER on a padded copy.
- Each language gives the release link, «uninstall any earlier Handlight first», how to allow the install (Settings, allow this source, Install), and what to report: model, Android version, which Sensitivity step worked, screen on and off.

**Opened in Luis's Chrome** with `open -a "Google Chrome"`:
- the release page: exit 0;
- the note: exit 0.

## Not done, and why

- **Phone:** not listed at 16:09 or 16:37, so v0.1.3 is not installed and its versionName is not read back from it. On the emulator, `versionName=0.1.3` was read back.
- **No hand magnitude:** none exists yet. A tester's `adb logcat -s Handlight` shows the g of each stroke.
- **The note is not sent:** sending is Luis's.
- No Play Console, account or payment touched.

## Method failure

1. **I pushed to `main` on one green branch run, and `main`'s first run failed.** I rewrote `ci/shake.sh` without reading the hazards its sibling `ci/emulator.sh` already handles, and the launcher ANR (C2297) was one of them. The branch run passed by luck of timing. The fix is proved only against a fake `adb`.
2. **«Thresholds from C2379's measured magnitudes» is only one quarter true.** Only Very high's floor comes from a measurement, the phone at rest. The other three are a simulation from C2278, and no step has met a real hand. The default moved on Luis's word that the phone works, not on a measured shake.
3. **The simulator's shake model cannot dip below 1 g.** So it judges a low threshold's re-arm more harshly than a real hand would, and I cannot say whether Very high's 64 % at 25 Hz is the model or the step. I recorded it; I did not resolve it.
4. **My first harness to test `dump()` broke on shell quoting**, exit 127 with sed errors, not on the script. A green from it would have meant nothing; the python3 extraction replaced it.
5. **The first draft of this report named the feature commit `40b4c2e`, a hash I had never read.** `git log` before sealing showed `e20a63b`; corrected.
6. **The scenario's logcat check does not discriminate the nothing cases.** Its «a peak of 1.7 to 1.9 g» test is met by the Very high case alone, and its «torch on requested» test by the 3.2 g cases. If the Low and High injections had been lost, it would print the same. The first sealed version of this report claimed they arrived on that check. A review caught it, and the per-case windows above replace it. The script itself is not yet changed.

Filed: PARA none · Drive none · Asana none · claude.ai none · gestion: a pointer in `gestion/inbox/`

PARA: none — the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer

Deposit bytes above this line: 12507 · sha256 above this line: 8858ecca2e1ef2fc3bfbf9bb0478a33dc36efe690cf1f784023f27ac868e9198
