#!/usr/bin/env python3
"""What differs by phone, simulated (Commission 2440): the accelerometer's range, which clips each axis, and the
rate the phone actually delivers. Uses the gesture model of simulate_detector.py and the detector mirror of
strike_detector.py; changes neither.

For each range (the sensor's maximumRange in m/s2: ±2, ±4, ±8 g) and each delivered rate, it counts how many of
300 random double strikes fire once, at the 2.0 g default and at the threshold the range fit chooses
(device_fit below, mirrored by detect/SensorFit.kt). Then the synthetic walking and running traces, clipped the
same way, for false fires.

Run: python3 tools/simulate_devices.py
"""
import os
import random
import sys

sys.path.insert(0, os.path.dirname(__file__))
from strike_detector import G, count, read_csv  # noqa: E402
from simulate_detector import gesture  # noqa: E402

# The clip is at 99.9 % of the range: a sensor saturates at its last count, a hair under maximumRange, and
# exactly at the range a clipped total of 2.000 g still passes the detector's >= 2.0 g (Commission 2440).
RANGES = {'±2 g': 2 * G, '±4 g': 4 * G, '±8 g': 8 * G}
SATURATION = 0.999
RATES = (15, 25, 50, 100)


def clip(samples, max_range):
    m = max_range * SATURATION
    c = lambda v: max(-m, min(m, v))  # noqa: E731
    return [(t, c(x), c(y), c(z)) for t, x, y, z in samples]


RANGE_FRACTION = 0.9
MIN_PLAUSIBLE_RANGE_G = 1.9


def device_fit(max_range_ms2, floor=2.0, ceiling=3.5):
    """The threshold bounds for a sensor of this range: SensorFit.kt mirrors it line for line. A sensor
    saturates at its last count, which can sit just under maximumRange, so the cap is 0.9 of the range."""
    range_g = max_range_ms2 / G
    if range_g < MIN_PLAUSIBLE_RANGE_G:  # the API 26 emulator reports 2.80 m/s2 (C2440): not believed
        return floor, ceiling
    cap = RANGE_FRACTION * range_g
    return min(floor, cap), min(ceiling, cap)


def main():
    print('Double strikes that fire once, of 300 random gestures per cell (peaks 2.2 to 5 g, the model of '
          'simulate_detector.py, on one axis), each axis clipped at 99.9 % of the range:')
    for name, r in RANGES.items():
        floor, _ = device_fit(r)
        for rate in RATES:
            rng = random.Random(7)
            # The strike on one axis, the other two at about 0.02 g: the worst case for clipping.
            gs = [clip([(t, x, y * 0.1, z * 0.1) for t, x, y, z in gesture(rng, rate)], r) for _ in range(300)]
            at_default = sum(count(g, 2.0) == 1 for g in gs)
            at_fit = sum(count(g, floor) == 1 for g in gs)
            print(f'  {name} {rate:3} Hz: at 2.0 g {at_default / 3:5.1f} %   at the fit\'s {floor:.2f} g {at_fit / 3:5.1f} %')
    here = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'test', 'resources', 'traces')
    print('False fires on the synthetic walking and running traces, clipped at the range:')
    for trace in ('walking.csv', 'running.csv'):
        s = read_csv(os.path.join(here, trace))
        minutes = (s[-1][0] - s[0][0]) / 60e9
        row = []
        for name, r in RANGES.items():
            floor, _ = device_fit(r)
            row.append(f'{name}: {count(clip(s, r), floor)} at {floor:.2f} g')
        print(f'  {trace} ({minutes:.1f} min): ' + ' · '.join(row))


if __name__ == '__main__':
    main()
