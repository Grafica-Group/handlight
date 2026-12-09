# Handlight (formerly Shake Light), for Claude sessions

Android app (Kotlin, Jetpack Compose) that toggles the flashlight on a shake. Portfolio piece of Grafica Group.

- **Build runs in CI only.** The Mac has no Java and no Android SDK; nothing is installed system-wide.
  Push to `main` and read the run with `gh run list --commit "$(git rev-parse HEAD)"`.
- **Versions are pinned to what AGP declares**, not to the newest: AGP 9.5.3 (Kotlin built in, so no
  `kotlin-android` plugin), Kotlin and the Compose compiler plugin at 2.2.10 (AGP's own), Gradle 9.6.1, JDK 17,
  compileSdk 37.2 (Compose 1.13 needs 37.1+), targetSdk 37, minSdk 26.
- **The detector is pure Kotlin** (`detect/`), no Android imports, tested on the JVM. Change its parameters only
  with a simulation and the tests' expected counts re-derived; the report of Commission 2278 has the method.
- **Colours live in `ui/theme/Palette.kt`** and `PaletteContrastTest` checks every pair against WCAG; add a pair
  to the test when you add a colour.
- **CI holds its own reds:** the APK step runs `ci/assert-apk.sh` with a wrong target SDK first and needs it to
  fail; the instrumented 48 dp test has a 30 dp negative control.
- **Reserved to Luis:** the Play Console account and its US$25, the release signing key, any publication.
- Reports go in `reports/`, named `YYYY-MM-DD-commission-NNNN-slug.md`.
