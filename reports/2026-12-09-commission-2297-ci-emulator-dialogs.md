# Commission 2297 · The CI emulator job made to survive Android's «isn't responding» dialogs

| | |
|---|---|
| **Plan row** | 15.4, `plans/10-growth.md` · sent by PM 12.09.06 · from C2290's pointer: «Attempts 1 and 2 lost the emulator job to system dialogs» |
| **Session** | 09/12/2026 09:14 to 09:43 CST · Claude Code headless, `~/proyectos/shake-light`, Opus 5.5, the Mac's plan login · Browser: none |
| **Repository** | `Grafica-Group/shake-light` · fix commits `7259c8e`, `b3ea0e3`, `5ecf42b` · only `ci/emulator.sh` changed; nothing in `app/`, the workflow unchanged |
| **Sent, paid, signed** | Nothing. No release, tag or licence change. Three CI runs used of three. |

## 1. Premise, read at 09:14 CST

1. main = origin/main = `6fbc433` after a fetch; the tree was clean.
2. `bin/lanes` in gestion: three running. Their working directories, read with `lsof -d cwd`: C2287 in `grafica-website`, C2295 in `gestion`, C2297 in `shake-light`. No other lane held this repository.
3. C2290's failing runs, read with `gh api .../actions/jobs/<id>/logs`: run 48325668908, attempts 1 and 2. In both, `connectedDebugAndroidTest` had printed BUILD SUCCESSFUL, and then `tap "Start shake detection"` found only the dialog:
   - job 148379951272, log line 852: `["Messages isn't responding", 'Close app', 'Wait']`
   - job 148384031627, log line 860: `["Pixel Launcher isn't responding", 'Close app', 'Wait']`

## 2. The fix, with its sources

The fix prevents new dialogs and clears one that is already showing. It needs both parts because the setting cannot act before the script runs, and the emulator runner hands over only after boot completes.

1. **Prevent:** `adb shell settings put global hide_error_dialogs 1` is the script's first act on the device. Source: AOSP `android15-release`, the same line as the CI image (`google/sdk_gphone64_x86_64/emu64xa:15/AE3A.240806.043/12960925:userdebug`, printed by the run):
   - `services/core/java/com/android/server/wm/ActivityTaskManagerService.java`:
     - line 4909: `updateShouldShowDialogsLocked` reads `HIDE_ERROR_DIALOGS` and clears `mShowDialogs`;
     - lines 813 and 833: a content observer reapplies it as soon as the setting changes.
   - `services/core/java/com/android/server/am/AppErrors.java`, lines 1109 and 1133: when `canShowErrorDialogs()` is false, «Just kill the app if there is no dialog to be shown».
   - `core/java/android/provider/Settings.java` line 16687: the key is `hide_error_dialogs`.
2. **Dismiss what predates it:** a `sweep` runs at the start and again before the first screenshot. It prints the setting, any «Application Not Responding» window (`dumpsys window windows`) and any `am_anr` event. It closes a dialog with the same uiautomator dump and `tap "Close app"` that failed, then fails the job if a dialog is still there.
3. **Ruled out:**
   - Waiting for boot and launcher idle: the runner already polls `sys.boot_completed`. A wait does not close a dialog already up, and it does not stop an ANR under the later test load; attempts 1 and 2 were caught at the tap after the tests.
   - Retrying the failing step only: a retry finds the same dialog, which stays until someone closes it.

## 3. Red and green

| Run | Commit | Emulator job | What it shows |
|---|---|---|---|
| 48325668908 att. 1, 2 | `6fbc433`, old script | failure | **Red, the old script:** the two dialogs above covered the screen |
| 48334665771 | `7259c8e`, setting only | failure | **Red, a fix without a sweep:** the setting was applied first (line 558), yet «Pixel Launcher isn't responding» was already in the first screenshot, `dark.png`, and `tap` failed on it |
| 48336084979 | `b3ea0e3`, + sweep | failure | No ANR in the screenshot phase, so its clean screenshots prove nothing about the setting. The control failed on its own fault (section 4) |
| **48337945495** | **`5ecf42b`** | **success** | **Green**, all three jobs; `gh run watch --exit-status` exit 0, read directly |

In run 48337945495, both halves of the control ran in the same job:

- **Red, provoked:** with `hide_error_dialogs=0` the app was frozen (`run-as ... kill -STOP`) and tapped once. The tap blocked from 15:38:16 to 15:38:46 UTC. The dump then read `["Shake Light isn't responding", 'Close app', 'Wait']`; the artefact `control-red.png` shows the dialog. «Close app» closed it, and the window was gone.
- **Green:** with `hide_error_dialogs=1`, the same freeze and tap produced `am_anr: [0,5301,group.grafica.shakelight,...,Input dispatching timed out ... Waited 5006ms ...]`. Pid 5301 was then killed, no ANR window appeared at any poll, and the dump showed the home screen.
- **Sweeps:** start and screenshots both read `hide_error_dialogs=1`, no ANR window, no `am_anr`. The screenshot `dark.png` is clean.
- **Push, read back:** after `git fetch`, origin/main = local = `5ecf42b` before this report's commit.

## 4. What this does not prove

1. **Why run 48334665771 still showed the dialog.** I think the launcher hung between `sys.boot_completed` and the script's first line, before the setting was applied. That is unproven: no later run had a natural ANR, so the start sweep never caught one. The next run that does will print which case it was.
2. **The sweep's close path** never fired on a natural dialog in these runs. The same `tap "Close app"` and window-gone check did run in the control's red half, on the provoked dialog.
3. **Load.** The dialogs are intermittent. Run 2 of 3 and run 3 of 3 had no natural ANR, so the protection in the wild rests on the provoked control, not on a lucky run.
4. **Artefact.** The `screenshots` artefact now also holds `control-red.png`. Anyone copying README images from it must leave that one out.

## 5. For Luis

Nothing to decide. The emulator job now carries its own red for this case, as it already did for the APK target SDK and the 48 dp tap target.

Method failure: my first version assumed that a setting which stops new dialogs also covered one already showing, and never checked the screen when the script started; run 1 of 3 went on learning that. My control's centre-screen second tap was placed without checking where the dialog draws, though run 1's screenshot already showed «Close app» at y≈1170 to 1300. The first tap blocked 30 s until the ANR, the second closed the dialog, and run 2 of 3 failed on my instrument, not on the fix. My first log download exited 1 on terminal escape sequences and had to be repeated.
PARA: none — the deposit is this project's own report in shake-light/reports/; gestion holds only the pointer

Deposit bytes above this line: 6569 · sha256 above this line: e640cd48459f18322f365409c3d531419e4b8b33a01652c0dde3d8458c9fdae7
