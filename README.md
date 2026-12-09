# Shake Light

An Android app that turns the flashlight on and off when you shake the phone. It works with the screen off.

Kotlin · Jetpack Compose · Material 3 · minSdk 26 (Android 8.0) · targetSdk 37 (Android 17)

| Dark | Light | Detection on | Notification | Largest font |
|---|---|---|---|---|
| ![Main screen, dark theme](docs/screenshots/dark.png) | ![Main screen, light theme](docs/screenshots/light.png) | ![Detection switched on](docs/screenshots/dark-detecting.png) | ![The ongoing notification with its Stop action](docs/screenshots/notification.png) | ![Main screen at 200 % font scale](docs/screenshots/dark-font-200.png) |

The screenshots come from the CI emulator, an Android 15 Pixel 6 profile. That emulator has no flashlight, so the screen says so and the flashlight button is disabled. On a phone with a flash the button is active.

## What it does

1. Tap **Start shake detection**. Android 13 and later ask once for permission to show the notification.
2. A notification, «Shake detection is on», stays in the shade while detection runs. It has a **Stop** button.
3. Shake the phone firmly twice to turn the flashlight on, and again to turn it off. This works with the screen locked or off.
4. Choose the **sensitivity**: Low (only a hard shake), Medium, or High (a light shake is enough).
5. Keep the **pocket guard** on so shakes are ignored while the proximity sensor is covered, as in a pocket or a bag.
6. The **Turn the flashlight on** button works without shaking.

## How it works

| Part | File | What it does |
|---|---|---|
| Shake detector | `detect/ShakeDetector.kt` | Pure Kotlin with no Android types, unit-tested on the JVM. It computes the acceleration magnitude in g, so the phone's orientation does not matter (at rest it reads 1 g). A **stroke** is the magnitude rising through the threshold: 2.0, 2.6 or 3.2 g by sensitivity. A **shake** is 3 strokes within 800 ms. A new stroke counts only after the magnitude falls back below 70 % of the threshold and at least 70 ms have passed, so a single jolt that rings is not counted twice. After a shake, 1 s of cooldown keeps one long shake from toggling twice. |
| Pocket guard | `detect/PocketGuard.kt` | Reads the proximity sensor. Many sensors report only near (0) or far (their maximum range); others report centimetres. Anything under 5 cm, or under the maximum range when that is smaller, is near. While near, strokes are discarded. |
| Battery-aware sampling | `detect/SamplingPolicy.kt` | Samples at 50 Hz. Under Battery Saver, or at 15 % battery or less while not charging, it drops to 25 Hz. At 5 % or less while not charging, detection stops itself. |
| Foreground service | `service/ShakeService.kt` | Holds the sensor listeners, a partial wake lock and the notification. Its type is `specialUse` (see Permissions). It is started only from the visible screen, never at boot, and it is not sticky: if the system kills it, detection stays off until the user starts it again. |
| Torch | `torch/TorchController.kt` | `CameraManager.setTorchMode` on the back camera's flash. It needs no camera permission. The on/off state comes from the system's `TorchCallback`, so it stays right when the quick-settings tile or a camera app changes the torch. |
| Screen | `ui/ShakeLightScreen.kt` | One Compose screen with two calls to action, a sensitivity radio group and a pocket-guard switch. |

### Why these numbers

The detector's parameters were chosen by simulation. Back-and-forth shakes of 3 to 6 Hz were generated at random phases and amplitudes and fed to a Python mirror of the detector:

| Sampling | Shakes caught (Low / Medium / High) |
|---|---|
| 50 Hz | 100 % / 100 % / 100 % |
| 25 Hz (saver) | 99 % / 99 % / 93 % |
| 15 Hz | 56 % to 76 % (rejected) |

The same simulation found no false trigger from 10 s of sensor noise at rest, from a slow tilt, or from a single 5 g jolt. Real-phone behaviour has **not** been measured: it needs a device in hand (see Limits).

## Permissions and Android rules

| Permission | Why |
|---|---|
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Android 14+ needs every foreground service to declare a type. Listening to the accelerometer for a flashlight gesture fits none of the fixed types. `camera` would need the CAMERA runtime permission, which the torch does not use. The manifest's `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` gives the reason, and Google reviews it in the Play Console. |
| `POST_NOTIFICATIONS` | A runtime permission on Android 13+. If the user refuses, detection still starts, because Android allows it. The screen then explains that the notification and its Stop button are hidden, and that detection can be stopped in the app. |
| `WAKE_LOCK` | A partial wake lock keeps the CPU awake for the accelerometer while detection is on. Without it, events stop when the phone sleeps. This is the feature's battery cost: the ongoing notification makes it visible, and the sampling policy limits it. |

No camera permission, no internet permission, no data collected.

## Accessibility

- Every target is at least 56 dp high. An instrumented test checks that every clickable node is at least 48 dp. A deliberately 30 dp control proves the check can fail.
- The title and the «Sensitivity» section are marked as headings for TalkBack.
- The status lines form one polite live region, so TalkBack announces «Shake detection is on» and the flashlight's state when they change.
- Sensitivity is a real radio group: each whole row is the target, with role RadioButton. The pocket guard is one row with role Switch, so TalkBack reads its title and description together.
- The colours are fixed, not dynamic, so they are the ones tested. `PaletteContrastTest` checks every text pair at 4.5:1 or more and outlines at 3:1 or more, in both themes. The lowest pair is 4.53:1, the light theme's outline.
- The layout scrolls, and the CI captures it at Android's largest font scale (200 %).

## Build and test

The project builds in GitHub Actions; no local SDK is needed to read the results.

| Job | What it runs |
|---|---|
| Unit tests and lint | `testDebugUnitTest lintDebug`: detector, pocket guard, sampling policy, palette contrast |
| Debug APK | `assembleDebug`, then `ci/assert-apk.sh` reads the APK with `aapt2` and `apksigner`: package, target and min SDK, debuggable, debug signer. The step first runs it with a wrong target SDK and fails unless that is refused. The APK is uploaded as the `shake-light-debug-apk` artefact. |
| Instrumented tests (emulator) | Android 15 emulator: the screen's semantics and target sizes, and the real foreground service started and stopped both ways. It also captures the screenshots above. |

Locally, with JDK 17 and the Android SDK: `./gradlew testDebugUnitTest assembleDebug`, then `./gradlew connectedDebugAndroidTest` with a device attached.

Versions follow what the Android Gradle Plugin declares: AGP 9.5.3 with built-in Kotlin, the Compose compiler at Kotlin 2.2.10 (AGP's own), Gradle 9.6.1, JDK 17, and the Compose BOM 2026.12.00.

## Limits

- **Not yet tried on a physical phone.** The emulator has no flash and cannot be shaken. The torch call and the detector's feel need a real device, and the thresholds may need tuning after that.
- Some manufacturers (Xiaomi, Huawei, Samsung with aggressive battery settings) stop foreground services despite the rules. On those phones the user may have to exempt the app from battery optimisation.
- Running and jogging can reach 2 g. On High sensitivity, a run may toggle the torch, though the pocket guard catches the phone-in-pocket case.

## iPhone and other phone systems

**iPhone: not feasible as specified.** iOS gives a backgrounded app no way to read the accelerometer continuously: there is no motion background mode, only audio and location keep an app awake. Apple's engineers have said so on the developer forums ([thread 12923](https://developer.apple.com/forums/thread/12923), [thread 841616](https://developer.apple.com/forums/thread/841616)). A shake gesture would work only while the app is open on screen, which defeats its purpose. Apple's App Review Guideline 4.3(b) also names flashlight apps verbatim: «Certain kinds of apps, such as dating, flashlight, sound effects, wallpaper, simple timers, and fortune telling, are well established on the App Store and we will not accept new submissions unless they offer a meaningfully different or improved experience.» ([guidelines](https://developer.apple.com/app-store/review/guidelines/#spam)).

**Other systems.** HarmonyOS NEXT (Huawei) has its own ArkTS stack and store, so this code would not carry over; it would be a separate build. Nothing else holds a share of the phone market worth a port.

## Publishing on Google Play: what it needs

None of this has been done; all of it is Luis's.

1. **A Play Console developer account.** «There is a US$25 one-time registration fee.» ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/6112435)), plus identity verification.
2. **Closed testing first, on a personal account.** «Developers with personal accounts created after November 13, 2023, must run a closed test … with a minimum of 12 testers who have been opted in continuously for at least 14 days» before production access ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/14151465)). An organisation account avoids this but needs a D-U-N-S number.
3. **A release signing key and Play App Signing.** The CI's APK is debug-signed and cannot be published. A release build needs an upload key kept by Luis and an Android App Bundle (`bundleRelease`).
4. **Target API.** New apps and updates must target Android 16 (API 36) or higher since 31 August 2026 ([policy](https://developer.android.com/google/play/requirements/target-sdk)). This app targets 37.
5. **Foreground service declaration.** In the Play Console's App content page, declare the `specialUse` type with a description and a short video of the shake-to-toggle feature.
6. **The listing.** A privacy policy URL (even for an app that collects nothing), the Data safety form (no data collected or shared), a content rating, a 512 × 512 icon, a 1024 × 500 feature graphic, at least two phone screenshots, and short and full descriptions.
7. **A store note on the battery.** Detection keeps the CPU awake while it is on. Play's Android vitals track excessive partial wake locks, so the listing and the app should both say that detection is meant to be switched on when needed.

## Licence

Private, all rights reserved, Grafica Group.
