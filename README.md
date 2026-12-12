# Handlight

An Android app that turns the flashlight on and off when you shake the phone. It is designed to work with the screen off.

Kotlin · Jetpack Compose · Material 3 · minSdk 26 (Android 8.0) · targetSdk 37 (Android 17)

> **Status, 12 December 2026.** v0.2.0 fits detection to each phone's accelerometer, starts with one button, and keeps an on-phone log of every detection. The app builds; its unit tests replay synthetic traces; injected strikes fire it on CI emulators of Android 8.0, 14 and 15 (API 26, 34, 35), the Android 11 emulator is inconclusive because its console does not deliver a short strike, and on Android 15 they toggle the emulated flash, also after the app is swiped away, after its process is killed and in forced Doze. No real hand's strike has been recorded or measured yet, and v0.2.0 has not met a phone (see [Verified and not verified](#verified-and-not-verified)).

| First start: one button | Detection on | Notification | Shake log | Dark | Light | About | Largest font |
|---|---|---|---|---|---|---|---|
| ![First start: one button](docs/screenshots/start.png) | ![Detection switched on](docs/screenshots/dark-detecting.png) | ![The ongoing notification with its Stop action](docs/screenshots/notification.png) | ![The shake log](docs/screenshots/log.png) | ![Main screen, dark theme](docs/screenshots/dark.png) | ![Main screen, light theme](docs/screenshots/light.png) | ![About: version, how it works, privacy, credits, licences](docs/screenshots/about.png) | ![Main screen at 200 % font scale](docs/screenshots/dark-font-200.png) |

The screenshots come from the CI emulator, an Android 15 Pixel 6 profile. That emulator has no flashlight, so the screen says so and the flashlight button is disabled. On a phone with a flash the button is expected to be active.

## Try it

The app is not on Google Play. A ready-made test build is attached to the release [v0.2.0](https://github.com/Grafica-Group/handlight/releases/tag/v0.2.0): the file `handlight-v0.2.0-debug.apk`, built by this repository's CI. Its size, sha256 and signer are in the release notes. Inside the app, **About Handlight** shows version 0.2.0 (7). It installs over v0.1.5 and keeps its settings (same signing key).

v0.2.0 (Commission 2440):
- **The same on every phone.** Phones differ in the range of their accelerometer and in how many readings they really deliver. Handlight reads both: on a phone whose accelerometer stops at ±2 g it reacts at 1.8 g instead of 2.0 g, which such a sensor may never reach; and when the phone delivers fewer readings than asked, it asks for more. On most phones (±4 g and wider) nothing changes.
- **One button on first start.** **Start Handlight** asks, one at a time, for the notification (Android 13 and later) and for permission to run in the background, then starts detection. Later launches show the on and off switch. Calibration moved to the main screen.
- **Kept alive.** Android restarts detection by itself if its process is killed, and detection keeps running in Doze (the deep sleep of an idle phone), both measured on the Android 15 emulator. The first start also asks Android to let Handlight run in the background, which Android documents as what lets a background app start such a service; the emulator restarted it even without that permission, so on a phone its effect is untested.
- **Shake log on the phone.** Each detection is written with its time, its strength in g and whether the flashlight changed. The notification shows the last one with a **Not a shake** button, which marks it and puts the flashlight back. **Shake log** on the main screen shows the list and exports it as a CSV file. The log is not backed up and the app has no internet permission.

v0.1.5 (Commission 2408):
- **One signing key from now on.** CI signs the test build with a persistent key kept in the repository's secrets, so later versions install over v0.1.5 and keep its settings. Android refuses v0.1.5 over v0.1.4 or earlier, once: uninstall the old one first (its settings go with it). Nothing else changed.

v0.1.4 (Commission 2403):
- **The gesture is two strikes**, between a tenth and half a second apart, with the hand still just before and after. v0.1.3 needed three strokes within 0.8 s, which a double strike does not give.
- **The sensitivity choice is gone.** The app tunes itself to your strikes when you calibrate.
- **Detection keeps running when you close the app**, including swiping it away from the recent apps, until you stop it.
- **An About screen**: version, how it works, privacy, credits, open-source licences, and for testers a recorder that saves ten seconds of the accelerometer as a CSV file.

Up to v0.1.4 each CI build carried a different debug signature, so Android refused each over an earlier version.

v0.1.3 added a fourth sensitivity step, Very high. v0.1.2 fixed shake detection on phones whose proximity sensor reads «near» while uncovered (an Honor VNE-LX3 reported 0 in every reading). The app was called Shake Light until v0.1.0, and this repository was `shake-light`; GitHub forwards the old links.

### On an Android phone (Android 8.0 or later)

1. On the phone, open [the release page](https://github.com/Grafica-Group/handlight/releases/tag/v0.2.0) in Chrome or another browser.
2. Under **Assets**, tap `handlight-v0.2.0-debug.apk`. The browser may warn that this type of file can harm your device; choose to download it anyway.
3. Open the downloaded file: tap the download notification, or find it in the Files or Downloads app. Android will say that the browser is not allowed to install unknown apps. Tap **Settings**, switch on **Allow from this source**, then go back and tap **Install**. The wording differs slightly between phone makers. Over v0.1.5 it installs as an update.
4. If Google Play Protect warns that the app is unknown to it, look for the option to install anyway (often under **More details**). This happens because the app is not from Play.
5. Open **Handlight** and tap **Start Handlight**. On Android 13 and later, allow the notification. Then Android asks whether Handlight may always run in the background: tap **Allow**. Detection starts, and the notification **Shake detection is on** appears with a **Stop** button.
6. Hold the phone firmly, like a drumstick, and strike down twice, quickly, as if hitting a snare twice. The flashlight should turn on about half a second after the second strike. Strike twice again to turn it off.
7. If it does not react, or reacts to other movement: tap **Calibrate the shake** on the main screen, strike twice, then **Done**. The screen says how strong your strikes were and the level Handlight will react at.
8. Then with the screen off: press the power button, wait a few seconds, and strike twice. Then close the app (swipe it away from the recent apps) and strike twice again.
9. If the flashlight turns on when you did not strike, open the notification and tap **Not a shake**: the flashlight goes back and the log marks that detection.
10. After a day of use, open **Shake log** on the main screen and tap **Export as CSV**; save the file and attach it to your report. It lists every detection with its time, its strength and whether the flashlight changed, and every pair of strikes Handlight turned down.
11. For tuning: **About Handlight › Record a test trace**, strike twice within the ten seconds, then **Save the trace** and attach the file too.

What to expect: v0.2.0 has not met a real phone yet (see [Verified and not verified](#verified-and-not-verified)). Some phone makers' battery managers stop background apps whatever Android allows (see [Limits](#limits)); **About Handlight › Open battery settings** leads to the place to allow it. Please note the phone model and Android version, and whether the strike worked with the screen on, with it off and with the app closed, and report it in [an issue](https://github.com/Grafica-Group/handlight/issues) on this repository.

When you are done:

- Tap **Stop** in the notification, or switch **Shake detection** off in the app.
- To uninstall, press and hold the Handlight icon, tap **App info**, then **Uninstall**. On most phones, Settings › Apps › Handlight › Uninstall also works.
- Switch the browser's **Allow from this source** back off: Settings › Apps › your browser › Install unknown apps. On some phones it is under Special app access; searching Settings for «install unknown apps» finds it.
- Test builds from v0.1.5 on share one signing key and install over each other. Over v0.1.4 or earlier, uninstall the old one first.

### On a Mac, with Android's emulator

A Mac cannot run an APK by itself. Google's free Android Studio includes an emulator: a virtual Android phone in a window.

What it needs, from Google's pages (read 9 December 2026):

- The Mac download of Android Studio is 1.5 GB ([developer.android.com/studio](https://developer.android.com/studio)).
- To run Studio with the emulator: macOS 12 or later, an Apple M1 chip or newer (or a 6th generation Intel Core), 16 GB of RAM, and 16 GB of free disk space. Google adds: «You might need up to 6GB of additional storage for each additional AVD created» (an AVD is one virtual phone) ([install page](https://developer.android.com/studio/install)).
- Time: Google gives no figure for the download or the setup. It says the emulator «might take a minute or so to launch for the first time» ([emulator page](https://developer.android.com/studio/run/emulator)).

Steps:

1. On [developer.android.com/studio](https://developer.android.com/studio), download the file for your Mac. For an Apple-silicon Mac (M1, M2, M3, M4) it is the one labelled **Mac (64-bit, ARM)**, `android-studio-…-mac_arm.dmg`. The plain **Mac (64-bit)** file is for Intel Macs. Both are 1.5 GB, so check the label.
2. Open the `.dmg` and drag Android Studio into Applications. On first launch, accept the setup wizard's standard install; it downloads the Android SDK and the emulator.
3. On the welcome screen, choose **More Actions › Virtual Device Manager**, then create a virtual device: pick a phone profile (for example Pixel 6), then a system image (Android 8.0 or later; a recent one is best), then **Finish** ([Google's steps](https://developer.android.com/studio/run/managing-avds)). On an Apple-silicon Mac, pick an image whose ABI is **arm64-v8a**. If the image shows a download icon, click it, accept the licence and wait for it to finish.
4. Start the virtual device and wait for its home screen.
5. Download `handlight-v0.2.0-debug.apk` from [the release](https://github.com/Grafica-Group/handlight/releases/tag/v0.2.0) on the Mac and drag the file onto the emulator window to install it.
6. Open **Handlight** in the emulator.

What you will see: the emulator has no flashlight. The screen says **This phone has no flashlight**, and the **Turn the flashlight on** button is greyed out. That is expected, not a fault. You can tap **Start Handlight**, try the **Shake detection** switch, the notification and its **Stop** button, the shake log, the About screen, and switching the pocket guard on and off.

The shake itself cannot be tested on the emulator. Its **Extended controls** (the **⋯** button beside it) have a **Virtual sensors** page whose **Move** sliders change the accelerometer readings, and a **Proximity** slider under **Additional sensors** ([Google's page](https://developer.android.com/studio/run/emulator-extended-controls)). Sliders make slow movements, not two sharp strikes in under half a second. And even a detected shake would show nothing, because there is no flash to turn on and the app gives no other sign. Whether a shake works can only be checked on a real phone.

## What it does

1. On first start, one button, **Start Handlight**: it asks for the notification (Android 13 and later) and for permission to run in the background, one at a time, then starts detection. A refusal does not stop it; the main screen then says what Android may do.
2. Later, the main screen has the **Shake detection** switch.
3. A notification, «Shake detection is on», stays in the shade while detection runs, with a **Stop** button; after a detection it shows the last one and a **Not a shake** button. Detection keeps running when the app is closed or swiped away, and Android restarts it if its process is killed.
4. Strike twice to turn the flashlight on, and again to turn it off.
5. **Calibrate the shake** on the main screen: strike twice once, and the app chooses the level it reacts at from your strikes. Without it, the standard level is 2.0 g (1.8 g on a ±2 g accelerometer).
6. Keep the **pocket guard** on so that strikes are ignored while the proximity sensor (the one that darkens the screen during a call) is covered, as in a pocket or a bag.
7. The **Turn the flashlight on** button works without striking.
8. **Shake log**: every detection with its time, strength and whether the flashlight changed, and every pair of strikes turned down; **Export as CSV** saves it where you choose.
9. **About Handlight**: version, how it works, privacy, credits, open-source licences, the battery settings, and the test-trace recorder.

## How it works

### The double-strike detector (`detect/`)

Pure Kotlin with no Android types, so it is unit-tested on an ordinary computer. `tools/strike_detector.py` mirrors it line for line, with times in integer nanoseconds so every boundary compares the same way.

- It reads the total acceleration in g. A phone at rest reads 1 g whichever way it faces, so orientation does not matter.
- A **strike** (`StrikeFinder.kt`) is the total rising through the threshold T and falling back under 0.7 T. It counts only if the total stayed at or above 0.7 T for at least 30 ms (a rigid tap on a table is one sample wide), and only if it starts at least 100 ms after the previous strike (a jolt that rings is one strike).
- **Two strikes fire** (`ShakeDetector.kt`) when they start 100 to 500 ms apart and the moments around them are quiet: no strike in the 500 ms before the first, and no sample at or above the quiet level (1.5 g, or 0.75 T for a calibrated T above 2 g) from 500 to 150 ms before the first or from 150 to 600 ms after the second. Walking and running are a rhythm, so the next step breaks the quiet. The decision waits for that quiet, so the torch answers 0.6 s after the second strike.
- **Free fall** under 0.4 g for 100 ms blocks strikes for 1.5 s: a dropped phone's impact and bounce look like two strikes.
- After a fire, a 1 s pause.
- The service logs every strike's g and width, and why a pair was refused (tag `Handlight`).

### Fitted to the phone (`detect/SensorFit.kt`, Commission 2440)

Phones differ in two ways that matter here, both read on the phone:

- **Range.** An accelerometer clips each axis at its range and saturates at its last count, just under the range it reports. On a ±2 g sensor (19.6 m/s²) a strike along one axis then never reaches 2.0 g. So the floor and the ceiling of the threshold are capped at 0.9 of the range: 1.8 g on a ±2 g sensor, unchanged (2.0 and 3.5 g) from ±4 g up. A threshold restored from another phone is held inside this phone's bounds.
- **Delivered rate.** A phone may deliver fewer readings than asked. The service measures the rate from the sensor's own timestamps every 2 s; under 0.8 of the rate asked, it asks for twice as fast, down to the sensor's minimum delay and 200 per second.

`tools/simulate_devices.py` measured both (300 modelled double strikes per cell, the strike on one axis):

| Accelerometer | 15 /s | 25 /s | 50 /s | 100 /s |
|---|---|---|---|---|
| ±2 g, at 2.0 g | 0 % | 0 % | 0 % | 0 % |
| ±2 g, at the fitted 1.8 g | 43 % | 96 % | 99.7 % | 99 % |
| ±4 g and ±8 g, at 2.0 g | 33 % | 88 % | 99.7 % | 99 % |

The cost, on a ±2 g phone only: 1.8 g fired 24 times in 115 minutes of real walking (the table below), against 2 at 2.0 g.

### Calibration (`detect/Calibrator.kt`)

Strikes are found at the floor, 2.0 g (lower on a narrow accelerometer, above). When a group of strikes ends (600 ms of quiet), the second-highest peak b sets the threshold: the first of 0.6, 0.7, 0.8, 0.5, 0.9 × b that stays above any third strike in the group, is high enough that the user's own wind-up or recoil does not break the quiet, lies between 2.0 and 3.5 g, and under which the detector itself, replaying the group, fires exactly once. So the calibration never ends on a level the user's own gesture would not fire. A lone strike, or a group no level fits, is refused and the screen says what to change. The threshold and the two peaks are kept in the app's preferences.

### The other parts

| Part | File | What it does |
|---|---|---|
| Pocket guard | `detect/PocketGuard.kt` | Reads the proximity sensor. Many sensors report only near (0) or far (their maximum range); others report centimetres. Anything under 5 cm, or under the maximum range when that is smaller, is near. The first reading after detection starts decides whether the sensor is trusted: detection is started from the visible screen, so a working sensor reads far then. A sensor that reads near at that moment is ignored until detection is started again (some, like the Honor VNE-LX3's, read 0 all the time). While a trusted sensor reads near, strokes are discarded. |
| Battery-aware sampling | `detect/SamplingPolicy.kt` | Reads the accelerometer 50 times a second. Under Battery Saver, or at 15 % battery or less while not charging, it drops to 25. At 5 % or less while not charging, detection stops itself. |
| Foreground service | `service/ShakeService.kt` | Android only lets an app keep working in the background through a «foreground service» that shows a notification. This one holds the sensor listeners, the notification and a **partial wake lock** (a request that keeps the processor awake while the screen is off). It is started only from the visible screen, never at boot. Closing the app, or swiping it away from the recent apps, does not stop it; only the app's switch, the notification's Stop, a critical battery or the system do. If its process is killed, Android restarts it (`START_STICKY`), and it resumes only while the user still wants detection on. Android's documentation lets an app exempt from battery optimisation start a foreground service from the background; on the Android 15 emulator the restart happened with and without the exemption. Where a phone refuses it, the refusal is caught and detection stays off until the user starts it. |
| Flashlight | `torch/TorchController.kt` | Uses `CameraManager.setTorchMode` on the back camera's flash, or on any camera with a flash when the back one has none. It needs no camera permission. The on/off state comes from the system's own callback, so it stays right when the quick-settings tile or a camera app changes the flashlight. |
| Shake log | `shakelog/` | `files/shake-log.csv` in the app's private storage: each fire (time, the higher of the two strike peaks, the threshold, whether the system's torch callback confirmed the change within a second, the state asked for) and each refused pair with its reason; «not a shake» marks. It keeps the newest 5,000 rows. The backup rules include only `settings.xml`, so the log is never in a cloud backup or a device transfer; a unit test checks the rules, with a planted rule that would include it as its red. |
| Screens | `ui/` | Compose screens: the first launch's one button (`onboarding/Onboarding.kt` decides each step), the main screen (the detection switch, one call to action, the calibrated level, the pocket-guard switch), calibration, the shake log, About with the test-trace recorder, and the Apache License text. The trace is saved only where the user picks, through Android's file picker, so the app needs no storage permission. |

### Why these numbers

The guards and numbers were chosen with `tools/simulate_detector.py` (`python3 tools/simulate_detector.py`), which replays the traces in `app/src/test/resources/traces/` and random modelled gestures through the Python mirror, and derives every expected count in the Kotlin tests. The traces are written by `tools/make_traces.py` from stated models; they are not recordings.

| Modelled double strikes caught at 2.0 g (300 per cell, peaks 2.2 to 5 g, gaps 150 to 450 ms, 10 % timing jitter) | |
|---|---|
| 50 readings per second (normal) | 99 % |
| 25 (battery saver) | 89 % |
| 100 | 97 % |

False fires on real walking: the UCI HAPT raw recordings, a phone worn at the waist at 50 Hz, 115 minutes of walking and stairs (Reyes-Ortiz et al., *Neurocomputing*, 2015). Measured once on a Mac; the data is not in this repository, because its licence forbids commercial use.

| Threshold | Walking, 40.7 min | Upstairs, 38.9 min | Downstairs, 36.0 min |
|---|---|---|---|
| 1.6 g (v0.1.3's Very high) | 136 | 6 | 33 |
| 1.8 g | 8 | 0 | 16 |
| **2.0 g (default and floor)** | **1** | **0** | **1** |
| 2.0 g with the rhythm guard off | 2 | 0 | 98 |
| 2.5 g | 0 | 0 | 0 |

That is why calibration never goes below 2.0 g, except on a ±2 g accelerometer, where 2.0 g is out of reach (above). The data is from a waist, not a hand or a pocket, and no gesture in it was a strike; a real hand's strikes have not been measured.

## Permissions and Android rules

| Permission | Why |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Android 14 and later need every foreground service to declare a type. In our reading, listening to the accelerometer for a flashlight gesture fits none of the fixed types. `camera` needs the CAMERA runtime permission, which the flashlight does not use. So the service is declared `specialUse`: the manifest's `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` gives the reason in words, and Google reviews it in the Play Console. |
| `POST_NOTIFICATIONS` | A runtime permission on Android 13+, asked once by the first launch's button. If the user refuses, detection still starts, because Android allows it. The screen then explains that the notification and its Stop button are hidden, and that detection can be stopped in the app. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Lets the first launch's button show Android's own «let the app always run in the background?» dialog. The exemption is meant to keep detection alive under Doze and battery managers: «The user turns off battery optimizations for your app» is one of the exemptions from background start restrictions ([Android's page](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start), read 12 December 2026). Google Play limits this permission; the app is not on Play. On the Android 15 emulator a killed service came back with and without the exemption, and forced Doze was tested only with it, so what it changes on a phone is unmeasured. |
| `WAKE_LOCK` | The partial wake lock. Without it, accelerometer readings stop when the phone sleeps. It is the feature's battery cost: the ongoing notification makes it visible, and the sampling policy limits it. |

No camera permission and no internet permission; CI fails the APK if `INTERNET` appears, after first failing a copy of its permission list with `INTERNET` added. The shake log stays on the phone.

## Accessibility

- Every target is at least 56 dp high. An instrumented test checks that every clickable node is at least 48 dp. A deliberately 30 dp control proves the check can fail.
- Each screen's title and About's sections are marked as headings for TalkBack, Android's screen reader.
- The status lines form one polite live region, so TalkBack announces «Shake detection is on» and the flashlight's state when they change.
- The calibration's status is a polite live region, so TalkBack reads «strike a little harder» or the result as it changes. Shake detection and the pocket guard are each one row with role Switch, so TalkBack reads the row and its state together.
- The colours are fixed, not taken from the wallpaper, so they are the ones tested. `PaletteContrastTest` checks every enabled text pair at 4.5:1 or more (the lowest is 6.62:1, the light theme's primary on its background). It checks outlines and dividers at 3:1 or more (the lowest is 4.53:1). Disabled controls, such as the flashlight button on a phone without a flash, are faint by Material's design; WCAG exempts them, and the line above the button says why it is disabled.
- The layout scrolls. CI captures it at Android's largest font scale (200 %), shown above. That is a screenshot, not an assertion.

## Build and test

The project builds in GitHub Actions; you do not need a local SDK to read the results.

| Job | What it runs |
|---|---|
| Unit tests and lint | `testDebugUnitTest lintDebug`: the detector replaying traces, calibration, the fit to a ±2 g accelerometer and to a slow rate (each with the unfitted 2.0 g as its red), the first launch's steps, the shake log's file and backup rules, the trace format, pocket guard, sampling policy, palette contrast (56 tests, one of them replaying a file the app's own recorder wrote on the emulator). Each guard's test plants its own red: the same trace through a detector with that guard off must fire. Then `ci/licences.py` checks that every Maven group in the APK's runtime classpath is in the About screen's licence list, after first failing on a list without `androidx.`. Then `tools/simulate_detector.py` must agree with every expected count. |
| Debug APK | `assembleDebug`. Then `ci/assert-apk.sh` reads the APK with `aapt2` and `apksigner`: package, target and min SDK, label, debuggable, and the signer: on a push, the persistent key's certificate SHA-256, decoded from the repository's secrets (an empty secret fails the step); on a pull request, which gets no secrets, the debug key. The step first runs it with a wrong target SDK and with the old label «Shake Light», and fails unless both are refused; it also reads the v0.1.4 release APK and fails unless its debug signer is refused. It also reads the v0.1.0 release APK and checks that it is still labelled Shake Light. `ci/permissions.py` then checks that the APK has no `INTERNET` permission and asks for the battery exemption, after first refusing a copy of the list with `INTERNET` added. The APK is uploaded as the `handlight-debug-apk` artefact. |
| Double strike to torch (emulator) | `ci/shake.sh` on an Android 15 emulator with an emulated back camera and flash. `ci/console.py` injects strikes through the emulator console, and the camera service's own log counts the torch turning on and off. v0.1.1 from its release keeps C2379's control (proximity far toggles) and red (proximity 0 does not). This build: first start shows one button, which goes through Android's battery dialog (the app must not be exempt before it) and starts detection; the second launch shows the switch, not the button, while a copy with the onboarding's write patched out shows the button again. Calibration from the main screen: a 1.8 g strike asks for harder strikes and two 3.5 g strikes calibrate it to 2.1 g; a copy with the calibration's write patched out loses it after a restart. Two 3.0 g strikes turn the torch on and off with proximity 0, and the shake log gains two fire rows, toggled, on then off; one strike (the red), two 1.9 g strikes and v0.1.3's four-stroke shake do nothing, each read in its own log window. The notification's **Not a shake** puts the torch back and marks the row. A process killed with `kill -9` comes back by itself and toggles again; a copy patched to `START_NOT_STICKY` must not come back. Without the exemption the same kill is measured, not asserted: in run 49031280043 it came back too. In forced Doze the strikes still toggle (no red: measured). Detection survives the app being swiped away; a copy patched to `stopWithTask="true"` must lose it. The pocket guard, the screen off and the trace recorder as before. Evidence: `shake-evidence`. |
| Instrumented tests (emulator) | Android 15 emulator (22 tests): the screens' semantics and 48 dp targets (with a 30 dp negative control), the first launch's one button, the switch, the battery row, the shake log screen, calibration's and About's texts, the real foreground service started and stopped both ways, and «Not a shake» marking the log through the service. Also captures the screenshots above. |
| Instrumented tests on API 26, 30, 34 (emulator) | `ci/matrix.sh`: the same 22 tests on Android 8.0, 11 and 14, then the installed app: the one button starts detection; one injected 80 ms strike of 3.0 g checks that the emulator console's injection reaches the app at all (on Android 11 it does not, and the job reports inconclusive and passes), and where it does, two injected 3.0 g strikes must add one fire row to the app's shake log and one strike (the red) none; the log names the range fit and the delivered rate. These emulators have no flash, so the log is the oracle. |

To build locally you need JDK 17 and the Android SDK with the platform `android-37.2`. Run `./gradlew testDebugUnitTest assembleDebug`, then `./gradlew connectedDebugAndroidTest` with a device attached.

| Tool | Version | Why this one |
|---|---|---|
| Android Gradle Plugin | 9.5.3 | Latest stable; Kotlin is built in |
| Kotlin and its Compose compiler plugin | 2.2.10 | The version AGP 9.5.3 itself depends on |
| Gradle | 9.6.1 | AGP 9.5's default line, with its first patch |
| JDK | 17 | AGP 9.5's requirement |
| Compose BOM | 2026.12.00 | Latest; needs compileSdk 37.1 or later, so the app compiles against 37.2 |

## Verified and not verified

| Verified, in CI | Not verified |
|---|---|
| The build, the APK's manifest values, its permissions and its signer | A real hand's double strike turning the flashlight on, on any phone |
| The detector, calibration and the fit to a ±2 g accelerometer on synthetic traces, each with its red | The models behind the traces: strike shape, wind-up, recoil, walking, a drop, a tap |
| Injected strikes firing on the Android 8.0, 14 and 15 emulators, and toggling the emulated flash on 15 (Android 11: inconclusive, its console does not deliver a short strike) | Any real ±2 g accelerometer, or a phone that delivers fewer readings than asked: the fit is simulated; the emulators report ±4 g, except Android 8.0's 2.80 m/s², which the fit refuses to believe |
| The one button, the second launch's switch, the shake log and «Not a shake» | False fires in a hand or a pocket (the walking figures are from a waist) |
| Detection after the app is swiped away, after its process is killed (with and without the exemption), and in forced Doze (with it) | Detection on phones whose maker kills background apps despite the exemption (Honor's App launch, Xiaomi's autostart, Samsung's sleeping apps) |
| The calibration surviving a killed process | The 25 Hz battery-saver rate on a real phone (88 % on modelled strikes) |
| The recorder's file replaying through the Python mirror | A trace or a shake log from a real phone |
| The screens' semantics, 48 dp targets and contrast; the licence list against the classpath | Battery use over an hour of detection |
| | The release build. R8 shrinking is on for release, but only debug is built in CI. |

## Limits

- Some manufacturers (Honor and Huawei, Xiaomi, Samsung with aggressive battery settings) are reported to stop foreground services despite Android's rules, even for an app exempt from battery optimisation. v0.2.0 asks for Android's own exemption, which is what Android's documentation describes; makers' own managers have their own switches, which an app cannot set, and whether a given phone honours the exemption is untested here. About has a button to the battery settings. On an Honor, the setting is usually Settings › Battery › App launch › Handlight › Manage manually. This is advice from makers' documentation and user reports, not something tested here.
- The torch answers 0.6 s after the second strike, the time the detector waits to be sure no third strike follows.
- A drummer's strong wind-up, or a recoil after the second strike, can break the quiet the detector needs; calibration raises the level so the user's own gesture fires, but a different gesture later may not.
- Real walking from a waist-worn phone fired twice in 115 minutes at 2.0 g. In a hand or a pocket the figure is unmeasured; the pocket guard is meant to cover the pocket.

## iPhone and other phone systems

**iPhone: not feasible as specified.** None of iOS's background modes gives an app continuous access to the accelerometer. On Apple's developer forums, developers report that Apple's support engineers have said as much ([thread 12923](https://developer.apple.com/forums/thread/12923), [thread 841616](https://developer.apple.com/forums/thread/841616), read 9 December 2026). A shake gesture would therefore work only while the app is open on screen, which defeats its purpose.

Apple's App Review Guideline 4.3(b) also names flashlight apps, verbatim: «Certain kinds of apps, such as dating, flashlight, sound effects, wallpaper, simple timers, and fortune telling, are well established on the App Store and we will not accept new submissions unless they offer a meaningfully different or improved experience.» ([guidelines](https://developer.apple.com/app-store/review/guidelines/#spam), read 9 December 2026).

**What an iPhone user can do instead:** iOS's own Back Tap (Settings › Accessibility › Touch › Back Tap) can run a Shortcut that toggles the flashlight with a double or triple tap on the back of the phone. No app is needed.

**Other systems.** HarmonyOS NEXT (Huawei) has its own language (ArkTS) and store, so this code would not carry over; it would be a separate build.

## Publishing on Google Play: what it needs

None of this has been done; the account, the money and the signing key belong to the owner. Policy figures were read on 9 December 2026.

1. **A Play Console developer account.** «There is a US$25 one-time registration fee.» ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/6112435)) Identity verification is also required.
2. **Closed testing first, on a personal account.** «Developers with personal accounts created after November 13, 2023, must run a closed test … with a minimum of 12 testers who have been opted in continuously for at least 14 days» before production access ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/14151465)). An organisation account avoids this, but it needs a D-U-N-S number, a free company identifier from Dun & Bradstreet.
3. **A release signing key and Play App Signing.** The CI's APK is a debuggable build, signed since v0.1.5 by a persistent key kept in the repository's secrets, and cannot be published. Whether that key also becomes the Play upload key is the owner's decision. A release needs an upload key kept by the owner, and an Android App Bundle (`bundleRelease`), whose shrunk build has not been run yet.
4. **Target API.** New apps and updates must target Android 16 (API 36) or higher since 31 August 2026 ([policy](https://developer.android.com/google/play/requirements/target-sdk)). This app targets 37.
5. **The foreground service declaration.** In the Play Console's App content page, declare the `specialUse` type with a description and a short video of the shake-to-toggle feature. Google can reject a `specialUse` reason it finds unconvincing. That is the main approval risk.
6. **Battery visibility risk.** Play's Android vitals track excessive partial wake locks, and poor vitals can lower an app's visibility in the store. Detection holds one for as long as it is on, so both the listing and the app should present detection as something to switch on when needed.
7. **The listing and its declarations.**
   - A privacy policy URL, even for an app that collects nothing.
   - The Data safety form, Google's questionnaire on data collection: none collected or shared.
   - The content rating, target audience, app access and Advertising ID declarations.
   - The trader status declaration for the EU, with a public address if a trader.
   - A support email and a category (Tools).
   - A 512 × 512 icon, a 1024 × 500 feature graphic, at least two phone screenshots, and short and full descriptions.
8. **Devices without a flash.** The manifest marks the flash as not required, so the app can be installed on an emulator. Play will therefore offer it to phones without a flashlight. Either mark it required before release, or keep the in-app message.

## Licence

A portfolio piece by Grafica Group. The source is public to read; all rights reserved. No open-source licence is granted.
