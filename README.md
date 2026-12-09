# Handlight

An Android app that turns the flashlight on and off when you shake the phone. It is designed to work with the screen off.

Kotlin · Jetpack Compose · Material 3 · minSdk 26 (Android 8.0) · targetSdk 37 (Android 17)

> **Status, 9 December 2026.** The app builds, and its 37 unit tests and 10 emulator tests pass in CI, where injected shakes toggle the emulator's flash. On one physical phone, an Honor VNE-LX3, its owner reported that v0.1.2's shake works; that is a report in words, not a log. Other phones are untested, and no real hand's shake has been measured (see [Verified and not verified](#verified-and-not-verified)).

| Dark | Light | Detection on | Notification | Largest font |
|---|---|---|---|---|
| ![Main screen, dark theme](docs/screenshots/dark.png) | ![Main screen, light theme](docs/screenshots/light.png) | ![Detection switched on](docs/screenshots/dark-detecting.png) | ![The ongoing notification with its Stop action](docs/screenshots/notification.png) | ![Main screen at 200 % font scale](docs/screenshots/dark-font-200.png) |

The screenshots come from the CI emulator, an Android 15 Pixel 6 profile. That emulator has no flashlight, so the screen says so and the flashlight button is disabled. On a phone with a flash the button is expected to be active.

## Try it

The app is not on Google Play. A ready-made test build is attached to the release [v0.1.3](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.3): the file `handlight-v0.1.3-debug.apk` (13 MB), built by this repository's CI. Its sha256 is in the release notes. Inside the app, **App info** shows version 0.1.3.

v0.1.3 adds a fourth, more sensitive step, **Very high**, and makes **High** the default instead of Medium (see [Sensitivity steps](#sensitivity-steps)). The chosen step is kept when the app or the phone restarts. Each CI build carries a different debug signature, so Android refuses v0.1.3 over an earlier version: uninstall the old one first (its two settings go with it).

v0.1.2 fixed shake detection on phones whose proximity sensor reads «near» while uncovered. An Honor VNE-LX3 reported 0 in every reading, so v0.1.1 treated the phone as pocketed and ignored every shake.

The app was called Shake Light until v0.1.0, and this repository was `shake-light`; GitHub forwards the old links. Handlight 0.1.1 is the same app (the same package) under the new name, so it installs as an update over Shake Light 0.1.0. Each CI build may carry a different debug signature; if Android refuses the update, uninstall Shake Light first.

### On an Android phone (Android 8.0 or later)

1. On the phone, open [the release page](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.3) in Chrome or another browser.
2. Under **Assets**, tap `handlight-v0.1.3-debug.apk`. The browser may warn that this type of file can harm your device; choose to download it anyway.
3. Open the downloaded file: tap the download notification, or find it in the Files or Downloads app. Android will say that the browser is not allowed to install unknown apps. Tap **Settings**, switch on **Allow from this source**, then go back and tap **Install**. The wording differs slightly between phone makers.
4. If Google Play Protect warns that the app is unknown to it, look for the option to install anyway (often under **More details**). This happens because the app is not from Play.
5. Open **Handlight**. Check that the **Turn the flashlight on** button is active. Tapping it should light the flash, and the button then reads **Turn the flashlight off**.
6. Tap **Start shake detection**. On Android 13 and later the phone asks whether Handlight may send notifications; allow it. Older versions do not ask. The notification **Shake detection is on** appears, with a **Stop** button. If you refuse, detection still runs, but there is no notification and you stop it from the app.
7. Shake the phone firmly back and forth twice. The flashlight should turn on. Shake twice again to turn it off.
8. Then with the screen off: press the power button to lock the phone, wait a few seconds, and shake twice.
9. If nothing happens, choose **Very high: a gentle shake is enough** under **Sensitivity** and try again. If the flashlight turns on by itself while you walk, choose **Medium**. High is the default.

What to expect: this is the first time the app meets a real phone. The flashlight button and the shake are designed to work, but neither has been seen working yet (see [Verified and not verified](#verified-and-not-verified)). Some phone makers' battery settings stop background apps, which would stop detection with the screen off (see [Limits](#limits)). Please note the phone model and Android version, the sensitivity step, and whether the shake worked with the screen on and with it off, and report it in [an issue](https://github.com/Grafica-Group/handlight/issues) on this repository.

When you are done:

- Tap **Stop** in the notification, or **Stop shake detection** in the app.
- To uninstall, press and hold the Handlight icon, tap **App info**, then **Uninstall**. On most phones, Settings › Apps › Handlight › Uninstall also works.
- Switch the browser's **Allow from this source** back off: Settings › Apps › your browser › Install unknown apps. On some phones it is under Special app access; searching Settings for «install unknown apps» finds it.
- A later test build may be signed differently. If Android refuses to install it over this one, uninstall this one first.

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
5. Download `handlight-v0.1.3-debug.apk` from [the release](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.3) on the Mac and drag the file onto the emulator window to install it.
6. Open **Handlight** in the emulator.

What you will see: the emulator has no flashlight. The screen says **This phone has no flashlight**, and the **Turn the flashlight on** button is greyed out. That is expected, not a fault. You can try **Start shake detection**, the notification and its **Stop** button, the sensitivity choices, and switching the pocket guard on and off.

The shake itself cannot be tested on the emulator. Its **Extended controls** (the **⋯** button beside it) have a **Virtual sensors** page whose **Move** sliders change the accelerometer readings, and a **Proximity** slider under **Additional sensors** ([Google's page](https://developer.android.com/studio/run/emulator-extended-controls)). Sliders make slow movements, not two firm strokes in under a second. And even a detected shake would show nothing, because there is no flash to turn on and the app gives no other sign. Whether a shake works can only be checked on a real phone.

## What it does

1. Tap **Start shake detection**. On Android 13 and later, the app asks for permission to show its notification each time detection starts, until the permission is granted.
2. A notification, «Shake detection is on», stays in the shade while detection runs. It has a **Stop** button.
3. Shake the phone firmly back and forth twice to turn the flashlight on, and again to turn it off.
4. Choose the **sensitivity**: Low (only a hard shake), Medium, High (the default) or Very high (a gentle shake is enough). The choice is kept across restarts.
5. Keep the **pocket guard** on so that shakes are ignored while the proximity sensor (the one that darkens the screen during a call) is covered, as in a pocket or a bag.
6. The **Turn the flashlight on** button works without shaking.

## How it works

### The shake detector (`detect/ShakeDetector.kt`)

Pure Kotlin with no Android types, so it is unit-tested on an ordinary computer.

- It reads the total acceleration in g. A phone at rest reads 1 g whichever way it faces, so orientation does not matter.
- A **stroke** is one acceleration peak, the moment the total rises through the threshold: 1.6 g on Very high, 2.0 g on High, 2.6 g on Medium, 3.2 g on Low. One back-and-forth movement makes about two strokes.
- A **shake** is 3 strokes within 800 ms. «Back and forth twice» gives 3 or 4 strokes.
- A new stroke counts only after the acceleration falls back below 70 % of the threshold, and at least 70 ms after the last one. This way one jolt that rings is not counted twice.
- After a shake, a 1 s pause keeps one long shake from toggling the flashlight twice.

### Sensitivity steps

| Step | Threshold | Where the number comes from |
|---|---|---|
| Low | 3.2 g | The simulation of Commission 2278. Commission 2379's injected 3.2 g strokes arrived in the app as 3.20 g and toggled the flash at the default of the time. |
| Medium | 2.6 g | 2278's simulation; the default until v0.1.2. In 2379, an injected 2.2 g shake, read by the app as 2.20 g, toggled nothing at 2.6 g. |
| **High (default from v0.1.3)** | 2.0 g | 2278's simulation. One step more sensitive than 2379's default of 2.6 g, as asked after the owner's phone worked. |
| Very high | 1.6 g | The floor. A stroke counts again only after the total falls below 70 % of the threshold. The Honor VNE-LX3 read 9.74 to 9.89 m/s² at rest in 2379, which is 0.993 to 1.009 g. At 1.6 g the re-arm level is 1.12 g, above that band. A threshold of 1.44 g or less would re-arm at or below 1 g, so a phone settling back to rest would not re-arm. |

No real hand's shake has been measured: 2379 measured rest on the phone and injected shakes on the emulator. The app logs each stroke's g and each second's peak at or above 1.5 g (tag `Handlight`), so a tester's logcat would measure it.

The steps are stored by name (`LOW`, `MEDIUM`, `HIGH`, `VERY_HIGH`) in the app's preferences, so a stored choice keeps its meaning across versions. An unknown or missing name falls back to the default.

### The other parts

| Part | File | What it does |
|---|---|---|
| Pocket guard | `detect/PocketGuard.kt` | Reads the proximity sensor. Many sensors report only near (0) or far (their maximum range); others report centimetres. Anything under 5 cm, or under the maximum range when that is smaller, is near. The first reading after detection starts decides whether the sensor is trusted: detection is started from the visible screen, so a working sensor reads far then. A sensor that reads near at that moment is ignored until detection is started again (some, like the Honor VNE-LX3's, read 0 all the time). While a trusted sensor reads near, strokes are discarded. |
| Battery-aware sampling | `detect/SamplingPolicy.kt` | Reads the accelerometer 50 times a second. Under Battery Saver, or at 15 % battery or less while not charging, it drops to 25. At 5 % or less while not charging, detection stops itself. |
| Foreground service | `service/ShakeService.kt` | Android only lets an app keep working in the background through a «foreground service» that shows a notification. This one holds the sensor listeners, the notification and a **partial wake lock** (a request that keeps the processor awake while the screen is off). It is started only from the visible screen, never at boot. If the system kills it, detection stays off until the user starts it again. |
| Flashlight | `torch/TorchController.kt` | Uses `CameraManager.setTorchMode` on the back camera's flash, or on any camera with a flash when the back one has none. It needs no camera permission. The on/off state comes from the system's own callback, so it stays right when the quick-settings tile or a camera app changes the flashlight. |
| Screen | `ui/ShakeLightScreen.kt` | One Compose screen: two calls to action, a sensitivity radio group and a pocket-guard switch. |

### Why these numbers

The detector's parameters were chosen by simulation. `tools/simulate_detector.py` is a Python mirror of the detector. It feeds it back-and-forth shakes of 3 to 6 Hz at random phases and strengths (300 per cell, fixed seed, so the figures repeat):

| Readings per second | Low | Medium | High | Very high |
|---|---|---|---|---|
| 50 (normal) | 100 % | 100 % | 100 % | 98 % |
| 25 (battery saver) | 100 % | 99 % | 92 % | 64 % |
| 15 (rejected) | 75 % | 66 % | 46 % | 18 % |

Very high's 64 % at 25 readings per second is a weakness of that step, recorded rather than hidden. The simulated shake moves sideways on top of gravity, so its total never drops below 1 g, and it falls under Very high's 1.12 g re-arm level only briefly near each turn, which 25 readings a second often miss. A real hand's total does drop below 1 g at each turn, so the real figure may be better; it has not been measured. The reduced rate applies only under Battery Saver or at 15 % battery or less.

The same script derives every expected count in `ShakeDetectorTest.kt`. That includes no trigger from 10 s of sensor noise at rest or from a slow tilt, on High and on Very high, nor from a single 5 g jolt. Run it with `python3 tools/simulate_detector.py`. These are synthetic signals; a real hand has not been measured.

## Permissions and Android rules

| Permission | Why |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Android 14 and later need every foreground service to declare a type. In our reading, listening to the accelerometer for a flashlight gesture fits none of the fixed types. `camera` needs the CAMERA runtime permission, which the flashlight does not use. So the service is declared `specialUse`: the manifest's `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` gives the reason in words, and Google reviews it in the Play Console. |
| `POST_NOTIFICATIONS` | A runtime permission on Android 13+. If the user refuses, detection still starts, because Android allows it. The screen then explains that the notification and its Stop button are hidden, and that detection can be stopped in the app. |
| `WAKE_LOCK` | The partial wake lock. Without it, accelerometer readings stop when the phone sleeps. It is the feature's battery cost: the ongoing notification makes it visible, and the sampling policy limits it. |

No camera permission, no internet permission, no data collected.

## Accessibility

- Every target is at least 56 dp high. An instrumented test checks that every clickable node is at least 48 dp. A deliberately 30 dp control proves the check can fail.
- The title and the «Sensitivity» section are marked as headings for TalkBack, Android's screen reader.
- The status lines form one polite live region, so TalkBack announces «Shake detection is on» and the flashlight's state when they change.
- Sensitivity is a real radio group: each whole row is the target, with role RadioButton. The pocket guard is one row with role Switch, so TalkBack reads its title and description together.
- The colours are fixed, not taken from the wallpaper, so they are the ones tested. `PaletteContrastTest` checks every enabled text pair at 4.5:1 or more (the lowest is 6.62:1, the light theme's primary on its background). It checks outlines and dividers at 3:1 or more (the lowest is 4.53:1). Disabled controls, such as the flashlight button on a phone without a flash, are faint by Material's design; WCAG exempts them, and the line above the button says why it is disabled.
- The layout scrolls. CI captures it at Android's largest font scale (200 %), shown above. That is a screenshot, not an assertion.

## Build and test

The project builds in GitHub Actions; you do not need a local SDK to read the results.

| Job | What it runs |
|---|---|
| Unit tests and lint | `testDebugUnitTest lintDebug`: detector, pocket guard, sampling policy, palette contrast (37 tests) |
| Debug APK | `assembleDebug`. Then `ci/assert-apk.sh` reads the APK with `aapt2` and `apksigner`: package, target and min SDK, label, debuggable, and the debug signer. The step first runs it with a wrong target SDK and with the old label «Shake Light», and fails unless both are refused. It also reads the v0.1.0 release APK and checks that it is still labelled Shake Light. The APK is uploaded as the `handlight-debug-apk` artefact. |
| Shake to torch (emulator) | `ci/shake.sh` on an Android 15 emulator with an emulated back camera and flash. `ci/console.py` injects shakes through the emulator console, and the camera service's own log counts the torch turning on and off. v0.1.1 from its release, with the proximity sensor far, must turn the torch on and off (the control). With proximity 0, as the Honor reported, it must not (the red). This build must turn it on and off with proximity 0, still block a shake when a trusted sensor is covered, and work with the screen off. For the sensitivity steps, a 1.8 g shake must toggle nothing at the default High and at Low (the red) and toggle on and off at Very high (the green). The chosen step must survive a killed process: read on the screen, in the preferences file, and by a 1.8 g shake after the restart. The same check runs first on a copy of this build with the preference write patched out, and must fail there. The app's lines tagged `Handlight` are uploaded as `shake-evidence`. |
| Instrumented tests (emulator) | Android 15 emulator (10 tests): the screen's semantics and target sizes, and the real foreground service started and stopped both ways. Also captures the screenshots above. |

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
| The build, the APK's manifest values and its debug signature | A shake by a real hand turning the flashlight on |
| The detector's logic on synthetic signals, and injected shakes toggling the emulated flash at each step's threshold | The thresholds against a real hand's magnitudes (the app logs them, tag `Handlight`) |
| The chosen sensitivity surviving a killed process | Very high's false triggers while walking or running |
| The screen's semantics, 48 dp targets and contrast | Detection with the screen off on a real phone, where makers' battery managers may stop it |
| The foreground service starting, and stopping from the app and from its Stop action | Battery use over an hour of detection |
| One phone, the Honor VNE-LX3, by its owner's word for v0.1.2 | Any other phone; v0.1.3 on any phone |
| | The release build. R8 shrinking is on for release, but only debug is built in CI. |

## Limits

- Some manufacturers (Xiaomi, Huawei, Samsung with aggressive battery settings) are reported to stop foreground services despite Android's rules. On those phones the user may have to exempt the app from battery optimisation.
- Running and jogging may reach the High threshold (2 g), and brisk walking may reach Very high's 1.6 g; these are estimates, not measurements. A shake needs 3 strokes within 0.8 s, which ordinary walking steps (about 2 a second) do not give, but running can. The pocket guard is meant to cover the phone-in-pocket case.

## iPhone and other phone systems

**iPhone: not feasible as specified.** None of iOS's background modes gives an app continuous access to the accelerometer. On Apple's developer forums, developers report that Apple's support engineers have said as much ([thread 12923](https://developer.apple.com/forums/thread/12923), [thread 841616](https://developer.apple.com/forums/thread/841616), read 9 December 2026). A shake gesture would therefore work only while the app is open on screen, which defeats its purpose.

Apple's App Review Guideline 4.3(b) also names flashlight apps, verbatim: «Certain kinds of apps, such as dating, flashlight, sound effects, wallpaper, simple timers, and fortune telling, are well established on the App Store and we will not accept new submissions unless they offer a meaningfully different or improved experience.» ([guidelines](https://developer.apple.com/app-store/review/guidelines/#spam), read 9 December 2026).

**What an iPhone user can do instead:** iOS's own Back Tap (Settings › Accessibility › Touch › Back Tap) can run a Shortcut that toggles the flashlight with a double or triple tap on the back of the phone. No app is needed.

**Other systems.** HarmonyOS NEXT (Huawei) has its own language (ArkTS) and store, so this code would not carry over; it would be a separate build.

## Publishing on Google Play: what it needs

None of this has been done; the account, the money and the signing key belong to the owner. Policy figures were read on 9 December 2026.

1. **A Play Console developer account.** «There is a US$25 one-time registration fee.» ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/6112435)) Identity verification is also required.
2. **Closed testing first, on a personal account.** «Developers with personal accounts created after November 13, 2023, must run a closed test … with a minimum of 12 testers who have been opted in continuously for at least 14 days» before production access ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/14151465)). An organisation account avoids this, but it needs a D-U-N-S number, a free company identifier from Dun & Bradstreet.
3. **A release signing key and Play App Signing.** The CI's APK is debug-signed and cannot be published. A release needs an upload key kept by the owner, and an Android App Bundle (`bundleRelease`), whose shrunk build has not been run yet.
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
