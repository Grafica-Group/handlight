#!/usr/bin/env python3
"""tools/simulate_detector.py: a Python mirror of app/.../detect/ShakeDetector.kt, used to choose its
parameters and to derive the expected counts in ShakeDetectorTest.kt. Run: python3 tools/simulate_detector.py
Keep it in step with the Kotlin: same threshold, 3 strokes in 800 ms, rearm below 70 % of the threshold,
70 ms between strokes, 1 s cooldown. Random cases use a fixed seed, so the figures repeat."""
import math, random

G = 9.80665
SENSITIVITY = {'LOW': 3.2, 'MEDIUM': 2.6, 'HIGH': 2.0, 'VERY_HIGH': 1.6}
# VERY_HIGH (Commission 2383): the lowest threshold whose re-arm level, 0.7 x 1.6 = 1.12 g, stays above
# the rest band the Honor VNE-LX3 measured in C2379 (9.74 to 9.89 m/s2, 0.993 to 1.009 g).


def detect(samples, th, peaks_req=3, win=0.8, gap=0.07, cool=1.0, rearm_fraction=0.7):
    peaks, armed, last, n = [], True, None, 0
    for t, x, y, z in samples:
        g = math.sqrt(x * x + y * y + z * z) / G
        if last is not None and t - last < cool:
            continue
        while peaks and t - peaks[0] > win:
            peaks.pop(0)
        if not armed:
            if g < th * rearm_fraction:
                armed = True
            continue
        if g >= th:
            armed = False
            if not peaks or t - peaks[-1] >= gap:
                peaks.append(t)
            if len(peaks) >= peaks_req:
                peaks, last, n = [], t, n + 1
    return n


def shake(hz, amp_g, dur_s, period_s, phase=0.0):
    return [(i * period_s, amp_g * G * math.sin(2 * math.pi * hz * i * period_s + phase), 0, G)
            for i in range(int(dur_s / period_s))]


def strokes(times_ms, peak_g, end_ms=2500):
    return [(t / 1000, 0, 0, G * (peak_g if t in times_ms else 1.0)) for t in range(0, end_ms + 1, 20)]


def detection_rates():
    random.seed(1)
    print('Detection of 0.6 s shakes, 3 to 6 Hz, random phase, amplitude threshold+0.4 to +1.5 g (300 each):')
    for name, th in SENSITIVITY.items():
        row = []
        for period in (0.02, 0.04, 0.066):
            ok = sum(detect(shake(random.uniform(3, 6), random.uniform(th + 0.4, th + 1.5), 0.6, period,
                                  random.uniform(0, 2 * math.pi)), th) >= 1 for _ in range(300))
            row.append(f'{1 / period:.0f} Hz {ok / 300:.0%}')
        print(f'  {name:6} ' + ' · '.join(row))


def test_cases():
    print('Expected counts used by ShakeDetectorTest.kt:')
    rest = [(i * 0.02, 0.3 * math.sin(i * 1.7), 0.3 * math.sin(i * 2.3), G + 0.3 * math.sin(i * 3.1)) for i in range(500)]
    tilt = [(i * 0.02, G * math.sin(i * 0.01), 0, G * math.cos(i * 0.01)) for i in range(500)]
    ring = [(i * 0.02, 0, 0, G * (5 if i in (10, 11, 13) else 1)) for i in range(100)]
    m, h, low, vh = SENSITIVITY['MEDIUM'], SENSITIVITY['HIGH'], SENSITIVITY['LOW'], SENSITIVITY['VERY_HIGH']
    cases = [
        ('rest, HIGH', detect(rest, h), 0),
        ('slow tilt, HIGH', detect(tilt, h), 0),
        ('4 Hz 3.5 g shake at 50 Hz', detect(shake(4, 3.5, 0.6, 0.02), m), 1),
        ('4 Hz 3.5 g shake at 25 Hz', detect(shake(4, 3.5, 0.6, 0.04), m), 1),
        ('single 5 g jolt', detect(strokes([200], 5), m), 0),
        ('ringing jolt', detect(ring, m), 0),
        ('two strokes', detect(strokes([100, 260], 3.5), m), 0),
        ('three strokes', detect(strokes([100, 260, 420], 3.5), m), 1),
        ('strokes beyond the window', detect(strokes([100, 560, 1020], 3.5), m), 0),
        ('six strokes in the cooldown', detect(strokes([100, 260, 420, 580, 740, 900], 3.5), m), 1),
        ('second shake after cooldown', detect(strokes([100, 260, 420, 580, 740, 900, 1600, 1760, 1920], 3.5), m), 2),
        ('2.3 g strokes, HIGH', detect(strokes([100, 260, 420], 2.3), h), 1),
        ('2.3 g strokes, MEDIUM', detect(strokes([100, 260, 420], 2.3), m), 0),
        ('3.0 g strokes, LOW', detect(strokes([100, 260, 420], 3.0), low), 0),
        ('3.4 g strokes, LOW', detect(strokes([100, 260, 420], 3.4), low), 1),
        ('rest, VERY_HIGH', detect(rest, vh), 0),
        ('slow tilt, VERY_HIGH', detect(tilt, vh), 0),
        ('1.8 g strokes, VERY_HIGH', detect(strokes([100, 260, 420], 1.8), vh), 1),
        ('1.8 g strokes, HIGH', detect(strokes([100, 260, 420], 1.8), h), 0),
        ('1.8 g strokes, LOW', detect(strokes([100, 260, 420], 1.8), low), 0),
        ('1.4 g strokes, VERY_HIGH', detect(strokes([100, 260, 420], 1.4), vh), 0),
    ]
    bad = 0
    for name, got, want in cases:
        flag = 'ok ' if got == want else 'BAD'
        bad += got != want
        print(f'  {flag} {name}: {got} (test expects {want})')
    return bad


if __name__ == '__main__':
    detection_rates()
    raise SystemExit(1 if test_cases() else 0)
