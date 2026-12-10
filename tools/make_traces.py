#!/usr/bin/env python3
"""tools/make_traces.py: writes the synthetic accelerometer traces that ShakeDetectorTest.kt,
CalibratorTest.kt and TraceReplayTest.kt replay (Commission 2403), into app/src/test/resources/traces/.
Run: python3 tools/make_traces.py. Fixed seeds, so the files repeat byte for byte.

These are models, not recordings. No real hand has been recorded yet; the debug recorder in the app
(About > Record a test trace) writes the same CSV format, so a tester's real trace drops in beside these.

The models, all assumptions to be replaced by recordings:
- Held like a drumstick: gravity mostly along the phone's x axis. A strike is a downswing (the total dips
  under 1 g for about 100 ms) and then the stop, a half-sine 60 ms long that adds (peak - 1) g along gravity.
- Hand tremor: 0.02 g of noise on each axis.
- Walking, phone in a trouser pocket: one heel strike per step (a 70 ms half-sine of 0.9 to 1.7 g) on a 0.25 g sway, steps 430 to 470 ms
  apart. Running: 1.2 to 2.2 g strikes 340 to 370 ms apart, with a 90 ms flight phase near 0.2 g.
- Dropped: 0.35 s of free fall near 0.05 g, a 40 ms impact of 6 g, a 0.15 s bounce, a 40 ms 3.5 g second impact.
- Table taps: flat on a table (gravity on z), two knuckle taps 250 ms apart, each a single sample of 3 g.
"""
import math
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from strike_detector import G, MS, write_csv  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'test', 'resources', 'traces')


def half_sine(t, start, dur, amp):
    if start <= t < start + dur:
        return amp * math.sin(math.pi * (t - start) / dur)
    return 0.0


def hit(t, at, peak_g, down_g=0.6):
    """Vertical acceleration (in g, along gravity) of one strike whose stop is at `at` seconds."""
    return half_sine(t, at - 0.11, 0.1, -down_g) + half_sine(t, at, 0.06, peak_g - 1.0)


def times(duration_s, rate_hz, jitter, rng):
    period = 1.0 / rate_hz
    out, t = [], 0.0
    while t < duration_s:
        out.append(t)
        t += period * (1 + rng.uniform(-jitter, jitter))
    return out


def sample(fn, duration_s, rate_hz=50, jitter=0.05, seed=1, axis='x', noise=0.02):
    """fn(t) gives the vertical acceleration in g; returns samples with gravity along `axis`."""
    rng = random.Random(seed)
    out = []
    for t in times(duration_s, rate_hz, jitter, rng):
        v = 1.0 + fn(t)
        n = [rng.gauss(0, noise) for _ in range(3)]
        if axis == 'x':
            x, y, z = v + n[0], 0.15 + n[1], 0.2 + n[2]
        else:
            x, y, z = n[0], n[1], v + n[2]
        out.append((int(round(t * 1e9)), x * G, y * G, z * G))
    return out


def walking(seed, duration, step_lo=0.43, step_hi=0.47, amp_lo=0.9, amp_hi=1.7):
    rng = random.Random(seed)
    steps, t = [], 0.5
    while t < duration:
        steps.append((t, rng.uniform(amp_lo, amp_hi)))
        t += rng.uniform(step_lo, step_hi)
    return lambda tt: 0.25 * math.sin(2 * math.pi * tt / 0.9) + sum(half_sine(tt, s, 0.07, a) for s, a in steps)


def running(seed, duration):
    rng = random.Random(seed)
    steps, t = [], 0.5
    while t < duration:
        steps.append((t, rng.uniform(1.2, 2.2)))
        t += rng.uniform(0.34, 0.37)

    def fn(tt):
        v = sum(half_sine(tt, s, 0.06, a) for s, a in steps)
        for s, _ in steps:
            if s + 0.17 <= tt < s + 0.26:
                return -0.8 + v
        return v
    return fn


def dropped(tt):
    if 1.0 <= tt < 1.35:
        return -0.95
    if 1.35 <= tt < 1.39:
        return 5.0
    if 1.39 <= tt < 1.54:
        return -0.9
    if 1.54 <= tt < 1.58:
        return 2.5
    return 0.0


def table_taps():
    rng = random.Random(7)
    out = []
    for i, t in enumerate(times(3.0, 50, 0.0, rng)):
        ns = int(round(t * 1e9))
        tap = i in (50, 62)  # 1.00 s and 1.24 s
        z = 3.0 if tap else 1.0 + rng.gauss(0, 0.01)
        out.append((ns, rng.gauss(0, 0.01) * G, rng.gauss(0, 0.01) * G, z * G))
    return out


TRACES = {
    'two-strikes': ('two strikes of 3.0 and 2.8 g, 300 ms apart, at 50 Hz',
                    sample(lambda t: hit(t, 1.0, 3.0) + hit(t, 1.3, 2.8), 3.0)),
    'two-strikes-25hz': ('the same two strikes sampled at 25 Hz (battery saver)',
                         sample(lambda t: hit(t, 1.0, 3.0) + hit(t, 1.3, 2.8), 3.0, rate_hz=25, seed=2)),
    'two-strikes-100hz': ('the same two strikes sampled at 100 Hz',
                          sample(lambda t: hit(t, 1.0, 3.0) + hit(t, 1.3, 2.8), 3.0, rate_hz=100, seed=3)),
    'two-strikes-gentle': ('two gentle strikes of 1.9 and 1.8 g, 280 ms apart: under the 2.0 g default',
                           sample(lambda t: hit(t, 1.0, 1.9, 0.4) + hit(t, 1.28, 1.8, 0.4), 3.0, seed=4)),
    'two-strikes-windup': ('a 1.9 g wind-up 250 ms before two strikes of 3.2 and 3.0 g, 300 ms apart',
                           sample(lambda t: half_sine(t, 0.7, 0.08, 0.9) + hit(t, 1.0, 3.2) + hit(t, 1.3, 3.0), 3.0,
                                  seed=5)),
    'one-strike': ('one strike of 3.0 g',
                   sample(lambda t: hit(t, 1.0, 3.0), 3.0, seed=6)),
    'walking': ('20 s of brisk walking, phone in a pocket, heel strikes of 1.9 to 2.9 g, 430 to 470 ms apart',
                sample(walking(8, 20.0), 20.0, seed=8)),
    'running': ('15 s of running, strikes of 2.2 to 3.2 g, 340 to 370 ms apart, with a flight phase',
                sample(running(9, 15.0), 15.0, seed=9)),
    'dropped': ('held, then dropped: 0.35 s free fall, a 6 g impact, a bounce, a 3.5 g second impact',
                sample(dropped, 3.0, seed=10)),
    'table-taps': ('flat on a table, two knuckle taps 240 ms apart, each one sample of 3 g', table_taps()),
}


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, (comment, samples) in TRACES.items():
        write_csv(os.path.join(OUT, f'{name}.csv'), samples,
                  [f'{name}: {comment}', 'synthetic, from tools/make_traces.py (a model, not a recording)'])
        print(f'{name}.csv: {len(samples)} samples')


if __name__ == '__main__':
    main()
