# Commission 2299 · Shake Light renamed Handlight, v0.1.1 released

| | |
|---|---|
| **Plan row** | 15.4, `plans/10-growth.md` · sent by PM 12.09.06 · the name is Luis's, 09/12 between 09:46 and 10:05 local, by the question tool: «How about Handlight?» |
| **Session** | 09/12/2026 10:06 to 10:24 CST · Claude Code headless, `~/proyectos/shake-light`, Opus 5.5, the Mac's plan login · Browser: none |
| **Repository** | `Grafica-Group/handlight`, formerly `Grafica-Group/shake-light` · commits `6734aa2` (rename) and `88a8575` (screenshots, the release commit) · the local folder stays `~/proyectos/shake-light` |
| **Released** | [v0.1.1](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.1), a debug APK as a GitHub pre-release beside v0.1.0. Nothing sent, nothing paid, no Play Console, no licence change. Two CI runs used. |

## 1. Premise and the Play search, read at 10:06 CST

1. main = origin/main = `3384302` after a fetch; the tree was clean.
2. `bin/lanes` in gestion: three running. Their working directories, read with `lsof -d cwd`: C2287 in `grafica-website`, C2300 in `polache-site`, C2299 in `shake-light`. No other lane held this repository.
3. gh can rename: `viewerPermission` ADMIN on the repository; `Grafica-Group/handlight` answered 404 before the rename.
4. **Google Play, «Handlight»: no app of that name.** Read twice.
   - A web-fetch agent: the quoted search returned 3 apps, the unquoted page was cut after 23 entries, so not conclusive alone.
   - Then the pages themselves, by `curl`, parsed whole with Python: «Handlight» 30 app ids, «Hand Light» 30, «"Handlight"» 3. The only title holding the string is **«GEO-HANDlight»** (Hochschule Biberach, `com.thu.geohandlightmobile.geo_hand_light_mobile`), a university geo tool with a different, hyphenated name. Every other hit of the regex was the page echoing the query («Handlight - Android Apps on Google Play»), which also shows the regex finds the name when it is there.
   - Decision: «GEO-HANDlight» does not stop the lane; the stop condition is an app of that name. It is named here so the PM can judge it otherwise.

## 2. What changed

1. **Visible name** (`app/src/main/res/values/strings.xml`): `app_name` (the launcher label and the screen title) and the two strings that named the app (`notifications_denied`, `channel_description`) read Handlight. The manifest has one `android:label`, on the application.
2. **Version** (`app/build.gradle.kts`): versionName `0.1.1`, versionCode 2. The code must rise for 0.1.1 to install over 0.1.0, and App info now matches the tag, so the README's paragraph explaining 1.0.0 against v0.1.0 is gone.
3. **Tests and CI:**
   - the instrumented heading test reads «Handlight»;
   - `ci/assert-apk.sh` takes an optional 5th argument, the expected `application-label`, and prints aapt2's package and label lines;
   - the APK step refuses the old label on the new APK, then reads the v0.1.0 release asset (its published sha256 checked first) as «Shake Light» and refuses «Handlight» on it;
   - the artefact is `handlight-debug-apk`.
4. **README:** title, Try it moved to v0.1.1 and `handlight-v0.1.1-debug.apk`, links to `Grafica-Group/handlight`, the app's name in the steps, one paragraph for anyone with Shake Light installed, and the five screenshots retaken by CI run 48345661456 (`control-red.png` left out).
5. **GitHub:** the repository renamed with `gh repo rename handlight` (gh moved `origin` itself); the About text now opens «Handlight: an Android app…». The repository's `CLAUDE.md` title reads «Handlight (formerly Shake Light)».
6. **Kept, with the reason:**
   - the package id `group.grafica.shakelight`: no clash forces it, and a new id would install 0.1.1 as a second app beside 0.1.0;
   - the Kotlin names `ShakeLightScreen` and `ShakeLightTheme`, `Theme.ShakeLight`, the wake-lock tag `ShakeLight:detector`, `rootProject.name` and the source folders: no user sees them, and renaming them is churn with no reader.
7. **Ruled out:** tagging `6734aa2` and adding the screenshots in a `[skip ci]` commit, because the tagged tree would still have shown the old title in the README.

## 3. The red and the green

| Read | Where | Result |
|---|---|---|
| v0.1.0 APK label | run 48347093749, job 148457078616, log 401 to 420 (also run 48345661456) | sha256 `701d2ab8…ab246` OK; aapt2 `application-label:'Shake Light'`, versionName 1.0.0, code 1; expecting Handlight: `FAIL application-label: expected Handlight, read Shake Light`, exit 1 |
| v0.1.1 APK label | same job, log 344 to 373 | aapt2 `application-label:'Handlight'`, versionName 0.1.1, code 2; expecting Shake Light: `FAIL … read Handlight`, exit 1; expecting Handlight: `ok` |
| CI on the release commit | `gh run watch 48347093749 --exit-status`, exit 0 read directly | success: unit tests and lint, debug APK, instrumented tests and screenshots; head `88a8575` |
| CI on the rename commit | run 48345661456, exit 0 | success, the same three jobs |
| The released APK, signed out | `curl -fsSL` with no gh and no token, into a fresh directory | 13,014,888 bytes, sha256 `bf54089b49485bd5773c415fd3fe0eb633273564dbcdb4974c5a2af81d4ea01b`, equal to the CI log's line 378 and to the artefact; the same check against the v0.1.0 file fails, exit 1 |
| The old repository URL | `curl -D` on `https://github.com/Grafica-Group/shake-light` | `HTTP/2 301`, `location: https://github.com/Grafica-Group/handlight`; the old v0.1.0 download URL still serves its file |

The two APKs share their byte count, 13,014,888, with different hashes. Their entries are aligned, so a one-word string change may not move the size; the hashes and the labels tell them apart.

## 4. Not verified

1. Handlight installing over Shake Light on a phone. The package and the rising version code allow it; a different debug signature between CI builds would refuse it, and the README and the release notes say to uninstall first.
2. The launcher label on a real launcher. aapt2 reads it from the APK, and the instrumented test reads the screen title, but no home screen was captured.

## 5. For Luis

Nothing to decide. The near match «GEO-HANDlight» on Play is recorded in §1 should a store listing ever be weighed.

Method failure: my first Play read was delegated to a fetch agent whose page was cut after 23 entries, and my first reply gave «no app of that name» on that partial read; only the advisor's check sent me to read the pages whole, which then confirmed it. My first job-log download exited 1 on terminal escape sequences, the trap C2297's report had already named, and had to be repeated with `--allow-escape-sequences`.
PARA: none — the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer

Deposit bytes above this line: 6778 · sha256 above this line: 559f8d9ac44fb3500bf36abfd30ec7226d56ee94c04f68aced16a8a001286649
