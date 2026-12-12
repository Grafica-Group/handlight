#!/usr/bin/env python3
"""tools/simulate_detector.py: derives every expected count in the Kotlin detector tests from the Python
mirror (tools/strike_detector.py), replaying the traces in app/src/test/resources/traces/ (written by
tools/make_traces.py), and prints detection and false-fire rates.

Run: python3 tools/simulate_detector.py [--hapt DIR]
Exit 1 when a case differs from what the Kotlin tests expect, so a change to the mirror that the tests
do not follow is caught here first.

--hapt DIR: also replays the walking, upstairs and downstairs segments of the UCI «Smartphone-Based
Recognition of Human Activities and Postural Transitions» raw data (DIR/RawData/acc_*.txt and labels.txt;
a phone worn at the waist, 50 Hz, in g). That data is not in this repository: its licence forbids
commercial use, and whether a Grafica Group portfolio app counts is not a technical question. Citation:
Reyes-Ortiz, Oneto, Samà, Parra, Anguita, Transition-Aware Human Activity Recognition Using Smartphones,
Neurocomputing, 2015.
"""
import glob
import math
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from strike_detector import (G, MS, DEFAULT_T, FLOOR_T, calibrate, count, count_v013,  # noqa: E402
                             read_csv)

TRACES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'test', 'resources',
                      'traces')


def trace(name):
    return read_csv(os.path.join(TRACES, f'{name}.csv'))


def rest(n=500, noise=0.3):
    return [(i * 20 * MS, noise * math.sin(i * 1.7), noise * math.sin(i * 2.3), G + noise * math.sin(i * 3.1))
            for i in range(n)]


def tilt(n=500):
    return [(i * 20 * MS, G * math.sin(i * 0.01), 0.0, G * math.cos(i * 0.01)) for i in range(n)]


def fmt(x):
    return 'None' if x is None else f'{x:.4f}'


def cases():
    """(name, got, expected): the expected values are the ones the Kotlin tests hold."""
    out = []

    def case(name, got, want):
        out.append((name, got, want))

    t2 = trace('two-strikes')
    case('two strikes fire once', count(t2), 1)
    case('RED two strikes, v0.1.3 rule (3 strokes)', count_v013(t2), 0)
    case('two strikes at 25 Hz fire once', count(trace('two-strikes-25hz')), 1)
    case('two strikes at 100 Hz fire once', count(trace('two-strikes-100hz')), 1)
    # C2440: a ±2 g sensor saturating at 99.9 % of 19.6133 m/s², the strike on one axis (y and z x 0.1).
    narrow = 19.6133 * 0.999
    fit = 0.9 * 19.6133 / G

    def clipped(name):
        c = lambda v: max(-narrow, min(narrow, v))  # noqa: E731
        return [(t, c(x), c(y * 0.1), c(z * 0.1)) for t, x, y, z in trace(name)]
    for name in ('two-strikes', 'two-strikes-25hz', 'two-strikes-100hz'):
        case(f'RED {name} on a ±2 g sensor at 2.0 g', count(clipped(name)), 0)
        case(f'{name} on a ±2 g sensor at the fit', count(clipped(name), fit), 1)
    case('RED calibration on a ±2 g sensor at the 2.0 g floor: threshold', fmt(calibrate(clipped('two-strikes'))[0]), 'None')
    case('calibration on a ±2 g sensor with the fit: threshold',
         fmt(calibrate(clipped('two-strikes'), fit, fit)[0]), '1.8000')
    one = trace('one-strike')
    case('one strike does not fire', count(one), 0)
    case('RED one strike, a detector that needs one strike', count(one, strikes_required=1), 1)
    walk = trace('walking')
    case('walking does not fire', count(walk), 0)
    case('RED walking, rhythm guard off', count(walk, rhythm_guard=False), 6)
    run = trace('running')
    case('running does not fire', count(run), 0)
    case('RED running, rhythm guard off', count(run, rhythm_guard=False), 3)
    drop = trace('dropped')
    case('a dropped phone does not fire', count(drop), 0)
    case('RED dropped, free-fall guard off', count(drop, free_fall_guard=False), 1)
    taps = trace('table-taps')
    case('two taps on a table do not fire', count(taps), 0)
    case('RED table taps, width guard off', count(taps, width_guard=False), 1)
    windup = trace('two-strikes-windup')
    case('a 1.9 g wind-up breaks the quiet at the default', count(windup), 0)
    gentle = trace('two-strikes-gentle')
    case('two 1.9 and 1.8 g strikes stay under the 2.0 g default', count(gentle), 0)
    case('rest noise does not fire at the floor', count(rest(), FLOOR_T), 0)
    case('a slow tilt does not fire at the floor', count(tilt(), FLOOR_T), 0)

    rec = trace('emulator-recorder')
    case("the app's own recording from the emulator: samples", len(rec), 498)
    case("the app's own recording from the emulator fires once", count(rec), 1)

    th, refused = calibrate(t2)
    case('calibration on two strikes: threshold', fmt(th), '2.0000')
    case('calibration on two strikes: groups refused', refused, 0)
    th, refused = calibrate(windup)
    case('calibration on the wind-up: threshold', fmt(th), '2.5917')
    case('the calibrated threshold fires once on the wind-up trace', count(windup, th), 1)
    th, refused = calibrate(trace('two-strikes-100hz'))
    case('calibration at 100 Hz: threshold', fmt(th), '2.0000')
    th, refused = calibrate(one)
    case('calibration refuses one strike: threshold', fmt(th), 'None')
    case('calibration refuses one strike: groups refused', refused, 1)
    th, refused = calibrate(gentle)
    case('calibration on strikes under the floor: threshold', fmt(th), 'None')
    case('calibration on strikes under the floor: groups refused', refused, 0)
    return out


def gesture(rng, rate, peak_lo=2.2, peak_hi=5.0, recoil=(0.1, 0.5)):
    """A random double strike, the model of tools/make_traces.py with random peaks, gap, downswing and a
    recoil after the second strike; samples at `rate` Hz with 10 % timing jitter."""
    p1, p2 = rng.uniform(peak_lo, peak_hi), rng.uniform(peak_lo, peak_hi)
    gap, down, rc = rng.uniform(0.15, 0.45), rng.uniform(0.3, 0.8), rng.uniform(*recoil)

    def hit(t, at, pk):
        r = 0.0
        if at - 0.11 <= t < at - 0.01:
            r -= down * math.sin(math.pi * (t - at + 0.11) / 0.1)
        if at <= t < at + 0.06:
            r += (pk - 1) * math.sin(math.pi * (t - at) / 0.06)
        return r

    def fn(t):
        v = hit(t, 1.0, p1) + hit(t, 1.0 + gap, p2)
        at = 1.0 + gap + 0.08
        if at <= t < at + 0.15:
            v += rc * math.sin(math.pi * (t - at) / 0.15)
        return v

    out, t = [], rng.uniform(0, 0.02)
    while t < 3.0:
        v = 1 + fn(t)
        out.append((int(t * 1e9), (v + rng.gauss(0, .02)) * G, (0.15 + rng.gauss(0, .02)) * G,
                    (0.2 + rng.gauss(0, .02)) * G))
        t += (1 / rate) * (1 + rng.uniform(-0.1, 0.1))
    return out


def rates():
    rng = random.Random(3)
    print('Double strikes caught at the 2.0 g default (300 random gestures per cell, peaks 2.2 to 5 g, gaps '
          '150 to 450 ms, a 0.1 to 0.5 g recoil, 10 % timing jitter):')
    for rate in (25, 50, 100):
        ok = sum(count(gesture(rng, rate)) == 1 for _ in range(300))
        print(f'  {rate:3} Hz: {ok / 300:.0%}')


def hapt(d):
    labels = [line.split() for line in open(os.path.join(d, 'RawData', 'labels.txt'))]
    names = {1: 'walking', 2: 'upstairs', 3: 'downstairs'}
    segs = {k: [] for k in names}
    for f in sorted(glob.glob(os.path.join(d, 'RawData', 'acc_exp*.txt'))):
        exp = int(os.path.basename(f)[7:9])
        rows = [tuple(map(float, line.split())) for line in open(f)]
        for e, _, act, a, b in labels:
            if int(e) == exp and int(act) in segs:
                segs[int(act)].append([(i * 20 * MS, x * G, y * G, z * G)
                                       for i, (x, y, z) in enumerate(rows[int(a):int(b) + 1])])
    print('False fires on UCI HAPT raw data (waist-worn phone, 50 Hz; not in this repository):')
    for k, name in names.items():
        minutes = sum(len(s) for s in segs[k]) * 0.02 / 60
        row = ' · '.join(f'{th} g: {sum(count(s, th) for s in segs[k])}' for th in (1.6, 1.8, 2.0, 2.5))
        off = sum(count(s, DEFAULT_T, rhythm_guard=False) for s in segs[k])
        print(f'  {name:10} {minutes:5.1f} min, {len(segs[k])} segments: {row} · 2.0 g, rhythm guard off: {off}')


def main(argv):
    rates()
    if len(argv) == 2 and argv[0] == '--hapt':
        hapt(argv[1])
    print('Expected values used by the Kotlin tests:')
    bad = 0
    for name, got, want in cases():
        ok = got == want
        bad += not ok
        print(f'  {"ok " if ok else "BAD"} {name}: {got} (tests expect {want})')
    return 1 if bad else 0


if __name__ == '__main__':
    raise SystemExit(main(sys.argv[1:]))
