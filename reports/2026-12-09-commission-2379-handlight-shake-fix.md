# Commission 2379 · Handlight shake fix: the pocket guard read a stuck proximity sensor as a pocket; v0.1.2 released

From 09/12/2026 15:45 to 16:03 CST. Claude Code headless in `~/proyectos/shake-light`, Opus 5.5, on PM 12.09.13's commission. Plan row 15.4.

| | |
|---|---|
| **Outcome** | **CAUSE FOUND, FIXED, PROVED BY INJECTED SHAKES, RELEASED. NOT INSTALLED: the phone is not reachable.** |
| **Luis's act** | **Turn on Wireless debugging on the Honor and give a session its pairing code.** `adb devices -l` listed no device at 15:45 and again at 16:02. Second, because the signers differ, v0.1.2 will not install over v0.1.1. v0.1.1 must be uninstalled first, which deletes its two settings. Uninstall it by hand, or tell the paired session it may. |
| **Cause** | The Honor VNE-LX3's MTK proximity sensor reported **0.00 in every event**: 21 of them while ShakeService was registered, phone face up at 1.00 g, screen in use. v0.1.1's pocket guard read 0 as «near» and dropped every accelerometer sample before the detector saw it. |
| **Fix** | The first proximity reading after each registration decides whether the sensor is trusted. Registration happens only from the visible screen. A sensor that reads near at that moment is ignored until detection starts again; a sensor that reads far guards as before. The feature is kept and narrowed, not removed. |
| **Commit, CI** | `8e72b0c` on `main`; CI run **#17**, [48414306097](https://github.com/Grafica-Group/handlight/actions/runs/48414306097), all four jobs success, `gh run watch --exit-status` exit 0 |
| **Release** | [v0.1.2](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.2), pre-release, `handlight-v0.1.2-debug.apk`, 13,014,888 bytes, sha256 `78c5849343a178eff2bfd8fcd71a03ea02d4a3139ec35517e8c5823826be98b2` |

## Premise, quoted first

1. **Phone:** `adb devices -l` printed the header and no device, exit 0, at 15:45 and again at 16:02. Nothing was done to reconnect.
2. **Emulator: the route changed.** The commission said «an emulator on the Mac». The Mac has `adb` (Homebrew) but no `emulator` and no SDK, and the repository's CLAUDE.md keeps builds in CI with nothing installed system-wide.
   - So the emulator is CI's: a new job, `shake`, on an Android 15 x86_64 emulator with `-camera-back emulated`.
   - The existing emulator job keeps `-camera-back none` and its README screenshots.
   - The job's first check is `dumpsys media.camera` → `Has a flash unit: true`, and it held.
3. **«v0.1.1 reproduces the failure on the emulator» is false as stated, true under the phone's condition.**
   - The emulator's default proximity read `proximity = 1` with max 1.00, which is far. There v0.1.1 turned the torch on (+1) and off (+1) with injected shakes.
   - Set to 0, what the phone reported, v0.1.1 lit nothing in two shakes.

## Suspects, in the commission's order

1. **Proximity gate: confirmed, the cause.** Evidence: C2347's `dumpsys sensorservice` from the phone, `~/proyectos/_scratch/c2347/state/sensorservice.txt`.
   - Its PROXIMITY ring holds 30 events. All read `0.00, 51135.00, 0.00`: 21 between 13:20:59 and 13:21:15, inside Handlight's registrations, and 9 at 13:22:03 for the keyguard.
   - The ACCELEROMETER ring, same capture, reads about (−0.08, 0.25, 9.81): face up, at rest. Luis pressed the screen's torch button at 13:21:11 and 13:21:18.
   - `PocketGuard.isNear(0, max)` is true for any max, so `near` never left true.
   - Each of the three bursts (13:20:59, 13:21:06, 13:21:14.55) comes about a second after a Handlight registration (`+ 0x00000008` at 13:20:58, 13:21:05, 13:21:14). They are the sensor's first readings after registration, the very reading v0.1.2's rule judges, and all are 0.
   - **A correction to C2347:** it read those proximity re-registrations as `SamplingPolicy`. They are `updateProximityListener` re-registering on a settings change; Luis had moved sensitivity to High. `SamplingPolicy` re-registers only the accelerometer.
   - A sensor that never reports is not the case here: it reports, always 0.
2. **Threshold and window: not changed, and not measured on a hand.**
   - The phone's only magnitudes are at rest, 9.74 to 9.89 m/s², so the sensor scales to m/s² with gravity as the detector assumes.
   - No shake magnitude exists, so the thresholds stay; that was ruled out without a measurement.
   - v0.1.2 now logs each stroke's g and each second's peak at or above 1.5 g, so Luis's first shake measures it.
   - The detector's parameters are untouched. `tools/simulate_detector.py` and the tests' expected counts need no re-derivation; the detector gained two read-only properties for the log.
3. **Service lifetime with the screen off: emulator yes, Honor's power manager untested.**
   - With `KEYCODE_SLEEP`, `mWakefulness=Asleep` and `SCREEN_OFF` logged, v0.1.2 turned the torch on and off.
   - The Honor's PowerGenie (`com.hihonor.powergenie` is in the phone's dump) can still stop the service; only the phone can show it.
   - The log now writes `create`, `start`, `destroy`, `screen` and `sampling` lines to tell.

## What changed (`8e72b0c`)

1. `detect/PocketGuard.kt`
   - The `isNear` rule is unchanged.
   - A `PocketGuard` instance holds `trust`: UNKNOWN, TRUSTED or DISTRUSTED. The first reading after `restart()` decides it.
   - `blocking` is true only when the sensor is trusted and reads near.
   - A later far does not re-arm a distrusted sensor, so one glitch cannot bring back a stuck guard.
   - Ruled out: «trusted after any far», which on the Honor would re-arm on a single glitch.
2. `service/ShakeService.kt`
   - Uses the guard, re-deciding trust at each registration (start, or a settings change).
   - Logs with tag `Handlight`:
     - at start: both sensors' name, vendor, max range and resolution, and the flash;
     - each proximity reading, with its trust verdict;
     - the first discarded sample of each covered spell;
     - each stroke's g, each second's peak, and each shake's torch request with its result;
     - the torch state, screen off and on, sampling mode, and destroy.
3. `detect/ShakeDetector.kt`: `lastMagnitudeG` and `strokesInWindow`, read-only, for the log.
4. Tests: `PocketGuardTest` gained 5 cases, including the Honor's: 0 forever is distrusted and blocks nothing. There are 34 unit tests, counted by `@Test`.
5. CI: job `shake`, with `ci/shake.sh` (the scenario) and `ci/console.py` (one emulator-console socket; strokes 0.24 s apart).
   - The verdicts are the torch's on and off events counted in `dumpsys media.camera`, the camera service's record, independent of the app.
   - The job fetches v0.1.1 from its release, sha256 checked, and prints both signers.
6. Version 0.1.2, code 3. README: release links, the pocket-guard rule, the test count, the new job, and the verified/not-verified table.

## Reds and greens, one run (#17, job `shake`, 148698050482)

| Case | Proximity | Shake | Torch on / off events | Verdict |
|---|---|---|---|---|
| v0.1.1, emulator default | 1 of max 1 (far) | 3.2 g ×2 | +1 / +1 | recorded: the premise fails at defaults |
| v0.1.1 control | 5 (far) | 3.2 g ×2 | +1 / +1 | ok: injection and flash work |
| **v0.1.1 red** | **0** | 3.2 g ×2 | **+0 / +0** | **ok: the failure reproduced** |
| **v0.1.2 green** | **0** | 3.2 g ×2 | **+1 / +1** | **ok** |
| v0.1.2 below threshold | 0 | 2.2 g | +0 / +0 | ok, and the app read `peak of the last second: 2.20 g`, so the injection arrived |
| v0.1.2 guard kept | 5 at start, then 0 | 3.2 g | +0 / +0 | ok, `accelerometer: discarded, the pocket guard reads near` |
| v0.1.2 uncovered | back to 5 | 3.2 g ×2 | +1 / +1 | ok |
| v0.1.2 screen off | 5 | 3.2 g ×2 | +1 / +1 | ok, `mWakefulness=Asleep` |

The app's own lines, from the green case:

```
I Handlight: proximity: 0.00 cm of max 1.00, near true, trust DISTRUSTED (decided by this first reading), blocking false
I Handlight: stroke 1: 3.20 g, threshold 2.6 g
I Handlight: stroke 2: 3.20 g, threshold 2.6 g
I Handlight: shake: stroke 3.20 g completed it; torch on requested, accepted true
I Handlight: torch state: on
I Handlight: shake: stroke 3.20 g completed it; torch off requested, accepted true
I Handlight: torch state: off
```

The magnitudes the app read were 3.20 g for strokes and 2.20 and 3.20 g for peaks, as injected. The emulator's accelerometer max is 39.30 m/s², so nothing was clamped. The job's 115 lines are kept in `reports/2026-12-09-commission-2379-shake-run-48414306097.txt`.

## Release, read back

1. The artefact `handlight-debug-apk` of run 48414306097 has sha256 `78c58493…98b2`, equal to the APK job's own `sha256sum` line.
2. **The same byte count as v0.1.1 (13,014,888) made me check that it is not the old file.** The dex differs: 32,702,924 bytes against 32,694,328. Only the new one contains `decided by this first reading`.
3. `gh release create v0.1.2 --target 8e72b0c --prerelease`, exit 0.
4. Read back with `curl` and no token into a fresh directory: `shasum -c` OK, exit 0. Red: the v0.1.1 hash against the same file, FAILED, exit 1.
5. Signers, from `apksigner` in run 17:
   - v0.1.1: `c2b9e5d13800b3ef1df2730987316d674e78d84ffdf789464f4df51f783b8903`.
   - v0.1.2: `684f48ca15b7cd49204875401480e3577ad868f52c0044c2d977f57b0eef949a`.
   - They differ, so an update over v0.1.1 is refused, as 2299 predicted. The release notes and the README say to uninstall first.

## Not done, and why

- **Phone:** not listed, so not installed, versionName not read back, no logcat. The shake proof stays Luis's hands: Start shake detection, shake, and `adb logcat -s Handlight` shows the trust verdict, the g of each stroke, and the torch.
- No Play Protect or device setting touched; nothing sent to anyone; the proximity feature kept and narrowed, said here and in the README and release notes.

## Method failure

1. **Code reached `main` before any compiler had read it.** There is no Kotlin toolchain on the Mac, and the commission's path is push-then-CI. A compile error would have landed on `main` and in its history; it passed only because the edits were read whole before the push. A branch push to CI first would have kept `main` clean at the cost of one more run.
2. **The cause rests on one capture of about 70 seconds.** 30 proximity events from one session, in one posture. «Stuck at 0» could also be «0 whenever the screen faces up under this light»; the emulator reproduces the value I set, not the Honor's sensor. Luis's first logcat line `proximity: … trust …` is what confirms it on the phone.
3. **My first content check of the release was a byte count, and it could not tell two builds apart.** v0.1.1 and v0.1.2 are both 13,014,888 bytes. The hash settles that they differ; only the dex string settles that the published file carries the fix. The byte count in 2299's and this release's notes proves nothing about content.

Filed: PARA none · Drive none · Asana none · claude.ai none · gestion: a pointer in `gestion/inbox/`

PARA: none — the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer

Deposit bytes above this line: 11075 · sha256 above this line: b98a0f0d781cdff9026b2f3bdc74d545916fe13ccb6ae29015a9141a42766677
