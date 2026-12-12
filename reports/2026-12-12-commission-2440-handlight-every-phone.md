# Commission 2440 · Handlight: every phone, one-button start, on-phone shake log

From 12/12/2026 15:28 to 16:49 CST. Claude Code headless in `~/proyectos/shake-light`, Opus 5.5, on PM 12.12.01.
Plan row 15.4. Released: [v0.2.0](https://github.com/Grafica-Group/handlight/releases/tag/v0.2.0), pre-release,
target `88b8f36`, built and checked by CI run 49034078499 (`gh run view --exit-status` exit 0, read directly).
v0.2.0 has not met a phone: `adb devices -l` was empty at 15:28, 16:17 and 16:44.

## Step 1, read 2026-12-12 15:28 CST

- `git status`: clean on `main`, HEAD `ceeb591`.
- Last CI run: 48648925005, success, on `6e5fb3a` (v0.1.5).
- `adb devices -l`: **empty**. No phone is paired. Every earlier report met an Honor VNE-LX3, never a Motorola;
  this report writes no Motorola figure.
- Open issues: none.

## Premise: what differs by device, read from the code before any change

Already independent of the device:
- Orientation: the detector reads the total, gravity included.
- Rate, in part: strike width and pair spacing use the sensor's timestamps; tests replay traces at 25 and 100 Hz.

Not covered in v0.1.5:
1. **Range.** Floor and default threshold 2.0 g. An accelerometer of ±2 g (max 19.6 m/s²) clips each axis at 2 g,
   so a strike along one axis barely reaches 2.0 g. The CI emulator reports 39.30 m/s² (±4 g), so CI never met it.
2. **Delivered rate.** 50 Hz is requested and never measured. C2403's model: 99 % caught at 50 Hz, 89 % at 25 Hz.
3. **Doze and makers' battery managers.** Foreground service and a partial wake lock, but no battery-optimisation
   exemption asked, and `START_NOT_STICKY`: a killed process ends detection silently.
4. **Backup.** `settings.xml` goes to cloud backup and device transfer, so one phone's calibrated threshold lands on
   another phone.
5. **Onboarding.** First start opens calibration; detection starts from a button; notifications asked on start.

## Range and rate simulated before any change (`tools/simulate_devices.py`)

300 random double strikes per cell (the model of `simulate_detector.py`), the strike on one axis, each axis clipped at
99.9 % of the range (a sensor saturates at its last count, just under `maximumRange`):

```
  ±2 g  15 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  43.0 %
  ±2 g  25 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  95.7 %
  ±2 g  50 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  99.7 %
  ±2 g 100 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  99.0 %
  ±4 g  15 Hz: at 2.0 g  33.0 %   at the fit's 2.00 g  33.0 %
  ±4 g  25 Hz: at 2.0 g  87.7 %   at the fit's 2.00 g  87.7 %
  ±4 g  50 Hz: at 2.0 g  99.7 %   at the fit's 2.00 g  99.7 %
  ±4 g 100 Hz: at 2.0 g  99.0 %   at the fit's 2.00 g  99.0 %
  ±8 g: the same as ±4 g in every cell
False fires on the synthetic walking and running traces, clipped at the range: 0 in every cell.
```

- **Range breaks it.** On a ±2 g sensor the 2.0 g floor catches 0 % at every rate, and calibration passed 0 of 100
  gestures. At exactly 100 % of the range it still passes (a clipped total of 2.000 g meets `>= 2.0`), which is why
  my first run, clipped at the range itself, showed no loss: the knife edge is one count.
- **Fit:** floor and ceiling capped at 0.9 × range. ±2 g gives 1.8 g (99.7 % at 50 Hz); ±4 g and wider unchanged.
  Cost on a ±2 g phone only: 1.8 g fired 24 times in 115 min of UCI HAPT walking (C2403) against 2 at 2.0 g.
- **Rate matters more than range on every phone:** 33 % at 15 Hz, 88 % at 25 Hz, 99.7 % at 50 Hz. So the service
  measures the delivered rate from the sensor's timestamps and, under 0.8 of the mode's rate, asks for twice as fast,
  down to the sensor's `minDelay` and 5 000 us. The detector's parameters are unchanged; `simulate_detector.py`
  gained 8 cases for a ±2 g sensor (37 ok, 0 BAD).

## What changed (commits `1c190f9`, `2a1bdff`, `69a8ef1`, `cb82e75`, `88b8f36`)

| Change | Where | Its red |
|---|---|---|
| Range fit, threshold held to the sensor; a range under 1.9 g not believed | `detect/SensorFit.kt`, `Calibrator`, service | Unit: a ±2 g trace gives 0 fires at 2.0 g, 1 at the fit. CI: the API 26 emulator reports 2.80 m/s², the first fit gave 0.26 g and no fire (`matrix-api-26-run-49031280043-range-red.txt`); the 1.9 g floor fixed it |
| Delivered rate measured, faster rate asked when low | `RateMeter`, `ShakeService.checkRate` | No provoked red for the path: the emulators deliver 50 Hz as asked, so the faster-rate request never ran in CI. Unit tests of `fasterPeriodMicros` and `RateMeter`; CI greps the `rate:` line |
| Foreground service `START_STICKY` with a `detection_wanted` flag; a refused background start caught | `ShakeService` | CI patched build `START_NOT_STICKY`: «no service after the kill», caught |
| Battery optimisation exemption asked | manifest, `MainActivity`, onboarding | `ci/permissions.py` fails a manifest without the permission (local: ok 0, missing 1) |
| One button on first launch, the switch on the second | `onboarding/Onboarding.kt`, `OnboardingScreen` | CI patched build without the onboarding's write: «the one button is back», caught; 4 unit tests |
| Shake log, «Not a shake», CSV export, nothing leaves the phone | `shakelog/`, `ShakeLogScreen`, service | 6 unit tests, a backup-rules check with planted reds; `ci/permissions.py` fails on `INTERNET` |
| CI on API 26, 30, 34 beside 35 | `ci/matrix.sh`, `ci.yml` | One injected strike must add 0 fire rows where two add 1 |

56 unit and 22 instrumented tests.

## Measured in CI

Run 49034078499 on `88b8f36`, all seven jobs success. Raw lines in
`2026-12-12-commission-2440-handlight-every-phone-checks/`.

- **Android 15 (shake job, 111 result lines, 0 FAIL):**
  - nopersist red caught twice (the one button back; the calibration gone);
  - pocket guard and toggles as expected;
  - the stopWithTask red caught after a swipe;
  - the notSticky red caught after a kill.
  - Measured without assertion: the killed service came back **without** the exemption too. Forced Doze toggled with the exemption.
  - The log names `rate: delivered 50.00 Hz, asked 20000 us`.
  - Run 49031280043 also read the exemption dialog: «Let app always run in background? … Deny | Allow».
- **Android 8.0 (API 26) and 14 (API 34):** two injected strikes add one fire row, one strike adds none.
- **Android 11 (API 30): inconclusive.** The emulator console's 80 ms strikes do not reach the guest. A 1 s hold does arrive, as a strike 1600 ms wide, which the detector rightly refuses. The job reports INCONCLUSIVE and exits 0, so this run counts no API 30 fire.
- **APK:** sha256 `055a07cfb1254b3d045d7d53b7f087a00a30b14a872e5da89c9a1c697f4465db`, 13,126,312 bytes, equal to the APK job's line and to the release asset downloaded back. versionName 0.2.0, versionCode 7, target SDK 37. Signer `38fcea5f…d837fb`, the same as v0.1.5, so it installs over v0.1.5 and keeps its settings. The job's own reds (target 99, v0.1.4's signer) failed as they should.

## Decisions

- **The fit caps the threshold at 0.9 × range rather than scaling it:** scaling would change every phone, and the
  simulation shows ±4 g and wider need nothing. Ruled out: one lower threshold for all phones (more false fires
  everywhere for a ±2 g minority).
- **A range under 1.9 g is not believed:** the API 26 emulator's 2.80 m/s² is impossible for a real phone; fitting
  to it gave 0.26 g. Ruled out: trusting `maximumRange` as given.
- **`START_STICKY` plus a wanted flag** rather than an `AlarmManager` watchdog: the measured restart came within 2 s.
- **Exemption asked, OEM managers not chased:** Honor's App launch or Xiaomi's autostart have no public API; the
  README names them. Ruled out: deep links into maker settings pages, untestable here.
- **Backup left as it was for settings; the shake log stays out.** The rules still include `settings.xml`, so a
  calibration restored on another phone arrives, but the service clamps it to that phone's sensor at start and logs
  «held to this sensor». The log is not in the include-list, so it never leaves the phone; `ShakeLogTest` checks it.
  Premise 4 is therefore mitigated, not removed. I first wrote here that settings were excluded; reading the rules
  before the commit showed that false.
- **API 30 left inconclusive** rather than widening the detector to accept the console's 1600 ms strike.
- **Release on `88b8f36`**, the commit CI checked, not on this report's commit.

## Not verified

1. Any real phone. The paired list was empty all session, so no install by adb and no version read back.
2. Android 11 detection, for the reason above.
3. The exemption's effect: the restart happened with and without it on the emulator.
4. Doze has no red; it is measured only.
5. Makers' battery managers (Honor, Xiaomi, Samsung).
6. A real ±2 g accelerometer, or a phone that delivers fewer readings than asked.
7. Installing v0.2.0 over v0.1.5 and keeping its settings: inferred from the same signer and the same settings keys,
   never tried. The release notes say «expected».

## Luis's acts

1. Pair the Motorola (or the Honor) by adb, or install v0.2.0 from the release page over v0.1.5; no uninstall needed.
2. Use it for a day, then export the shake log (Shake log, Export as CSV) and drop the file in a session: it is the
   first real record of fires, refusals and false fires.

## Method failures

- `gh run list --commit` with a short SHA read as no run, the same failure C2408 recorded.
- An exit status was read once through `| tail`.
- Steps 3 to 5 went into one commit (`2a1bdff`), and its CI failed on three separate causes at once.
- My reword of a service comment broke the NOT_STICKY red's anchor. The guard caught it (run 49033414349), but only after a full CI run.
- I wrote «restarts only while exempt» into code, strings and README before measuring. The emulator then showed it false, and I corrected all three.
- I wrote an unsourced claim that the Motorola and Pixel honour the exemption, then removed it.
- My first simulation clipped exactly at the range and hid the loss.
- The report's first draft said settings were excluded from backup; the rules file said otherwise.
- I typed this report's end and the pointer's close ahead of the clock; `bin/seal` refused the pointer's.
- The release notes first said v0.2.0 «installs over v0.1.5 and keeps its settings» as a fact; corrected to «expected».
- The README matrix row still described the 1 s probe after `88b8f36` replaced it; corrected after the advisor read it.
- A wait loop overran the tool's 600 s limit.
- The matrix probe was designed before I knew API 30's console behaviour, so one CI run was spent learning it.

## For other projects

- An emulator's sensor metadata can be impossible (API 26: 2.80 m/s²). Bound any value fitted from it.
- A CI red that patches source must anchor on text the guard checks before it builds; editing that text breaks the red
  loudly, which is the point.

Close: the gestion acts 1 and 2 (`reconcile-issues.py`, `bin/verify.sh`) and its cross-model review do not exist
outside `gestion` (RULE_Session_Close, «Close in any other repository»); the pointer is
`gestion/inbox/2026-12-12-commission-2440-handlight-every-phone.md`.

Register: plan row 15.4 (Handlight). PARA: none.
