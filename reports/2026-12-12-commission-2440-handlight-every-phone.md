# Commission 2440 · Handlight: every phone, one-button start, on-phone shake log

DRAFT, written at the start so the premise is durable. Plan row 15.4.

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
