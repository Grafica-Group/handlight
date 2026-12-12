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

## Step 3, range and rate simulated before any change (`tools/simulate_devices.py`)

300 random double strikes per cell (the model of `simulate_detector.py`), the strike on one axis, each axis clipped at
99.9 % of the range (a sensor saturates at its last count, just under `maximumRange`):

```
Double strikes that fire once, of 300 random gestures per cell (peaks 2.2 to 5 g, the model of simulate_detector.py, on one axis), each axis clipped at 99.9 % of the range:
  ±2 g  15 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  43.0 %
  ±2 g  25 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  95.7 %
  ±2 g  50 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  99.7 %
  ±2 g 100 Hz: at 2.0 g   0.0 %   at the fit's 1.80 g  99.0 %
  ±4 g  15 Hz: at 2.0 g  33.0 %   at the fit's 2.00 g  33.0 %
  ±4 g  25 Hz: at 2.0 g  87.7 %   at the fit's 2.00 g  87.7 %
  ±4 g  50 Hz: at 2.0 g  99.7 %   at the fit's 2.00 g  99.7 %
  ±4 g 100 Hz: at 2.0 g  99.0 %   at the fit's 2.00 g  99.0 %
  ±8 g  15 Hz: at 2.0 g  33.0 %   at the fit's 2.00 g  33.0 %
  ±8 g  25 Hz: at 2.0 g  87.7 %   at the fit's 2.00 g  87.7 %
  ±8 g  50 Hz: at 2.0 g  99.7 %   at the fit's 2.00 g  99.7 %
  ±8 g 100 Hz: at 2.0 g  99.0 %   at the fit's 2.00 g  99.0 %
False fires on the synthetic walking and running traces, clipped at the range:
  walking.csv (0.3 min): ±2 g: 0 at 1.80 g · ±4 g: 0 at 2.00 g · ±8 g: 0 at 2.00 g
  running.csv (0.2 min): ±2 g: 0 at 1.80 g · ±4 g: 0 at 2.00 g · ±8 g: 0 at 2.00 g
```

- **Range breaks it.** On a ±2 g sensor the 2.0 g floor catches 0 % at every rate, and calibration passed 0 of 100
  gestures. At exactly 100 % of the range it still passes (a clipped total of 2.000 g meets `>= 2.0`), which is why
  my first run, clipped at the range itself, showed no loss: the knife edge is one count.
- **Fit:** floor and ceiling capped at 0.9 × range. ±2 g gives 1.8 g (99.7 % at 50 Hz); ±4 g and wider unchanged.
  Cost on a ±2 g phone only: 1.8 g fired 24 times in 115 min of UCI HAPT walking (C2403) against 2 at 2.0 g.
- **Rate matters more than range on every phone:** 33 % at 15 Hz, 88 % at 25 Hz, 99.7 % at 50 Hz. So the service
  measures the delivered rate from the sensor's timestamps and, under 0.8 of the mode's rate, asks for twice as fast,
  down to the sensor's `minDelay` and 5 000 us. The detector's parameters are unchanged.
