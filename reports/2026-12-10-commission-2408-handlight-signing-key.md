# Commission 2408 · Handlight: one persistent release signing key, v0.1.5 released

| | |
|---|---|
| **Session** | From 10/12/2026 14:58 to 15:27 CST. Claude Code headless in `~/proyectos/shake-light`, Opus 5.5, on PM 12.10.03. Plan row 15.4. |
| **Outcome** | **DONE AND MEASURED.** One PKCS12 keystore with one key; its file and passwords are Actions secrets in Grafica-Group/handlight; CI's APK job signs with it and refuses to run when a secret is missing; [v0.1.5](https://github.com/Grafica-Group/handlight/releases/tag/v0.1.5) is the first build signed by it. |
| **Luis's acts** | 1. Store the two files of `~/Desktop/handlight-signing-key-for-1password` in 1Password, then delete the folder. 2. On his Honor, uninstall Handlight (v0.1.4) and install v0.1.5: the last uninstall; later versions install over it. 3. Decide whether this key also becomes the Play upload key (not done: Play Console is his). 4. Optional: delete the branch `c2408-red-misspelled-secrets`, kept as the red's evidence. |
| **Commits** | `af99d3e` signing and v0.1.5; `6e5fb3a` the alias out of the secrets (method failure 1); red branch commit `9abf222` |
| **CI** | Red run 48647184372 (branch, dispatched): APK job fails in its signing step. Main run 48647178316 on `af99d3e`, and 48648925005 on `6e5fb3a`: all four jobs green. |
| **Release** | v0.1.5, pre-release, target `6e5fb3a`, `handlight-v0.1.5-debug.apk`, 13,084,954 bytes, sha256 `dccb3e38e0f76765f96be1d96ab4d301a8616c8b90a1bcd5347674374b959977`, equal to the APK job's line in run 48648925005 |

## Premise, as read at 14:58 CST

1. **Latest release: v0.1.4**, pre-release, `handlight-v0.1.4-debug.apk`, target `dd74ef5`. Its signer, recorded by C2403 as `178b27a0…6562`, was measured again with apksigner in this commission's CI: `178b27a03bf88dccc56caffcec21853e050939c913727e2cc31bc723305e6562`, `C=US, O=Android, CN=Android Debug`. The record holds.
2. **`gh secret list` reaches the repository:** exit 0, no secrets before this commission. The repository is **public**; secrets are not readable from it, and a fork's pull request gets none.
3. **The Mac has no Java:** `/usr/bin/keytool` is the macOS stub (exit 1, «Unable to locate a Java Runtime»).

## Route, and what was ruled out

- **keytool from a portable JDK.** Temurin 17.0.21.1+2 for aarch64 was downloaded from Adoptium into a throwaway temp folder, its sha256 checked against Adoptium's (`2a88ccb0…2109`, OK), used, and deleted with the folder. Nothing was installed. Ruled out: openssl's PKCS12 (further from «with keytool», and a compatibility risk with the JDK that reads it in CI); generating the key in CI (the repository is public and the key would leave a runner).
- **What CI signs is the build type every release has been: debug.** Only the APK job signs it with the persistent key. Ruled out: switching the release to `assembleRelease` (R8 and the release build have never run on this app, and About › For testers exists only in debug; that is a behaviour change this commission did not ask for). The shake and instrumented jobs and pull requests keep the throwaway debug key.
- **Checklist pass:** none, as commissioned: a signing change to the CI release, no design change, so the Design Reviewer Checklist has nothing to read.
- **The standard** (`standards/STANDARD_Website_Design_and_Build.md`) was read. DS29 and DS30 are about web pages and do not apply to a signing change. The nearest rule is BU15, a key kept in Gráfica's own place: here the repository's secrets and Luis's 1Password.

## 1. The keystore and the secrets

- **Keystore:** PKCS12, alias `handlight`, RSA 4096, SHA384withRSA, owner `CN=Handlight, O=Grafica Group, C=HN`, valid from 10/12/2026 until 27/04/2054. Certificate SHA-256 by keytool: `38:FC:EA:5F:87:75:A3:1A:9B:01:7C:17:B4:BA:4F:8C:68:DE:69:DF:99:4B:59:B5:C3:AE:AF:1A:EC:D8:37:FB`. In PKCS12 the key password is the keystore password; both secrets hold that one value.
- **The password** was generated with `openssl rand` into a file and passed to keytool and to `gh secret set` by `:file` and by stdin, never on a command line and never printed. **Control:** `keytool -list` with a wrong password, exit 1; with the right one, exit 0.
- **Secrets, read back by `gh secret list` (names only):** `HANDLIGHT_KEYSTORE_BASE64`, `HANDLIGHT_KEYSTORE_PASSWORD`, `HANDLIGHT_KEY_PASSWORD`. A fourth, `HANDLIGHT_KEY_ALIAS`, was set and then deleted (method failure 1); the alias is written in the workflow.
- **Nothing committed:** a scan of the diff and of the working tree for the password and the keystore's base64 found 0 of each, and found the password when it was planted in a copy of the diff (the control). gitleaks on the commits: «no leaks found», exit 0.

## 2. CI signs with that key

- `app/build.gradle.kts`: when `HANDLIGHT_KEYSTORE_FILE` is set, a `persistent` signing config is made from it and the debug build type signs with it. If a password or the alias is empty, the build stops with a GradleException; it never falls back to the debug key. Otherwise nothing changes. versionCode 6, versionName 0.1.5.
- `.github/workflows/ci.yml`, APK job: the step «The persistent signing key from the repository's secrets» (skipped on pull requests) fails with `FAIL: the secret behind X is empty or not set` for any empty secret, decodes the keystore into the runner's temp folder, and an `always()` step removes it after the build.
- `ci/assert-apk.sh`: with `SIGNER_SHA256` set, the signer's certificate SHA-256 must equal it; otherwise the Android Debug DN is checked as before (v0.1.0's read keeps that path).
- **Red, run 48647184372**, branch `c2408-red-misspelled-secrets` with two names misspelled (`HANDLIGHT_KEYSTOR_BASE64`, `HANDLIGHT_KEYSTORE_PASWORD`): the APK job failed in the signing step, the build skipped, and the log reads `FAIL: the secret behind KEYSTORE_BASE64 is empty or not set` and `… KEYSTORE_PASSWORD …`, exit 1. The other three jobs, which do not sign, were green. The red was cut from `af99d3e`; `6e5fb3a` changed only the alias lines, not the two names it misspells.
- **Green, runs 48647178316 and 48648925005:** `keystore decoded: 4318 bytes` (the Desktop file's size), `ok signer certificate SHA-256 = 38fcea5f…d837fb` on the built APK, the wrong-target and old-label controls still refused.

## 3. v0.1.5, and its signer against v0.1.4's

- **apksigner, in run 48648925005:** the built APK `V2 Signer: certificate DN: CN=Handlight, O=Grafica Group, C=HN`, `certificate SHA-256 digest: 38fcea5f8775a31a9b017c17b4ba4f8c68de69df994b59b5c3aeaf1aecd837fb`. That is the keystore's keytool fingerprint, colons removed and lower-cased (compared in Python: True). v0.1.4, fetched and sha256-checked (`8465078e…3f7c`, OK): `178b27a0…6562`, Android Debug. They differ.
- **The signer check's red:** `SIGNER_SHA256` set to the persistent key's fingerprint and run on v0.1.4's APK, which matches it in every other field: `FAIL signer certificate SHA-256 … read 178b27a0…`, exit 1, «control ok». It runs on every push.
- **The release ties to that reading by its bytes:** the artifact of run 48648925005, downloaded with `gh run download`, matched the job's sha256 line before upload. Read back from the release with `curl` and no token into a fresh folder: 13,084,954 bytes, `shasum -c` OK, exit 0. **Red:** v0.1.4's sha256 against the same file, FAILED, exit 1. Runs 48647178316 and 48648925005 built the same bytes (`dccb3e38…9977`) from the same source.
- README: v0.1.5 note, one key from now on, the last uninstall, the CI table's signer row, and the Play section saying the upload key is the owner's decision.

## 4. The folder for 1Password

`~/Desktop/handlight-signing-key-for-1password` holds two files, both mode 600: the keystore and a text file of its passwords, alias, fingerprint and the secrets' names. Their contents are not in this report. The temp copies used to set the secrets were deleted with the JDK.

## Not done, and why

- No Play Console, no other repository, no release build type, no change to the app's behaviour.
- v0.1.5 has not met a phone. It installs over nothing earlier; the first install over v0.1.5 will be the first proof of the persistent key on a device.

## Method failure

1. **I set the alias `handlight` as a secret.** GitHub then masked every «handlight» in the logs as `***`, file names included (run 48647178316). It cost an extra commit, an extra CI run, and the deletion of that secret; the alias now sits in the workflow.
2. **`gh run list --commit af99d3e` (a short sha) returned `[]`** while the run existed; I nearly read that as «no run». The full sha found it.
3. **gitleaks' green had no red of its own** in this session; the control that counts is the Python scan's planted password.
4. **The keystore's fingerprint compared in Python was the string keytool printed, copied by me**, not read from the keystore again at compare time.
5. **The first reply came after several orientation reads**, not first.
6. **A foreground `gh run watch` outran the tool's 600 s limit** and went to the background; I then waited on it a second time.

Filed: PARA none · Drive none · Asana none · claude.ai none · gestion: a pointer in `gestion/inbox/`

PARA: none - the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer

Deposit bytes above this line: 9331 · sha256 above this line: a06df0cffa581d07527b418e1218eabfab07d4fbb3e8e71fae3f117ce9b00399
