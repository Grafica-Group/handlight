"""tools/strike_detector.py: the Python mirror of app/.../detect/ (StrikeFinder.kt, ShakeDetector.kt,
Calibrator.kt, TraceCsv.kt), Commission 2403. Times are integer nanoseconds, as in the Kotlin, so a boundary
such as «100 ms» compares the same way in both. Keep the two in step: every expected count in the Kotlin
tests comes from this file (python3 tools/simulate_detector.py prints them and exits 1 on a mismatch).

The gesture: two sharp strikes, as a drumstick hitting a snare twice.
- A strike is the total acceleration rising through the threshold T and falling back under 0.7 T. It counts
  only if the total stayed at or above 0.7 T for at least MIN_WIDTH (a rigid tap on a table is one sample
  wide), and only if it starts at least RING_GAP after the previous strike (a jolt that rings is one strike).
- Two strikes fire when they start PAIR_MIN to PAIR_MAX apart and the moments around them are quiet: no
  strike in the ISOLATION_BEFORE before the first, and no sample at or above the quiet level from 500 to
  150 ms before the first nor from 150 to 600 ms after the second. Walking and running are a rhythm, so the
  next step breaks the quiet. The decision waits ISOLATION_AFTER, so the torch answers 0.6 s after the
  second strike.
- Free fall (under FREE_FALL_G for FREE_FALL_MIN) blocks strikes for FREE_FALL_HOLD: a dropped phone's impact
  and bounce look like two strikes.
- After a fire, COOLDOWN.

Every number here is a model's or a public dataset's, not a measured hand's; see the report of C2403.
"""
import math

G = 9.80665
MS = 1_000_000

DEFAULT_T = 2.0
FLOOR_T = 2.0
CEILING_T = 3.5
REARM_FRACTION = 0.7
MIN_WIDTH = 30 * MS
RING_GAP = 100 * MS
PAIR_MIN = 100 * MS
PAIR_MAX = 500 * MS
ISOLATION_BEFORE = 500 * MS
ISOLATION_AFTER = 600 * MS
QUIET_SKIP = 150 * MS
QUIET_MIN_G = 1.5
QUIET_FRACTION = 0.75
HISTORY = 2000 * MS
FREE_FALL_G = 0.4
FREE_FALL_MIN = 100 * MS
FREE_FALL_HOLD = 1500 * MS
COOLDOWN = 1000 * MS
NOMINAL_PERIOD = 20 * MS


def magnitude(x, y, z):
    return math.sqrt(x * x + y * y + z * z) / G


def quiet_level(threshold):
    return max(QUIET_MIN_G, QUIET_FRACTION * threshold)


class StrikeFinder:
    """Finds strikes in a stream of magnitudes (in g). feed() returns (start, peak, width) or None."""

    def __init__(self, threshold, width_guard=True):
        self.t = threshold
        self.rearm = threshold * REARM_FRACTION
        self.width_guard = width_guard
        self.last_start = None
        self.reset()

    def reset(self):
        self.in_strike = False
        self.rising = False
        self.start = self.rise_start = self.rise_dt = self.last_high = 0
        self.peak = 0.0
        self.prev_t = None

    def feed(self, t, g):
        done = None
        dt = t - self.prev_t if self.prev_t is not None else NOMINAL_PERIOD
        if not self.in_strike:
            if g >= self.rearm:
                if not self.rising:
                    self.rising = True
                    self.rise_start, self.rise_dt = t, dt
                self.last_high = t
            else:
                self.rising = False
            if g >= self.t:
                self.in_strike = True
                self.start = t
                self.peak = g
        else:
            if g > self.peak:
                self.peak = g
            if g >= self.rearm:
                self.last_high = t
            else:
                self.in_strike = self.rising = False
                width = self.last_high - self.rise_start + self.rise_dt
                wide = width >= MIN_WIDTH or not self.width_guard
                apart = self.last_start is None or self.start - self.last_start >= RING_GAP
                if wide and apart:
                    self.last_start = self.start
                    done = (self.start, self.peak, width)
        self.prev_t = t
        return done


class ShakeDetector:
    """The flags exist for the planted reds only; the app runs with every guard on and two strikes."""

    def __init__(self, threshold=DEFAULT_T, rhythm_guard=True, width_guard=True, free_fall_guard=True,
                 strikes_required=2):
        self.threshold = threshold
        self.quiet = quiet_level(threshold)
        self.rhythm_guard = rhythm_guard
        self.width_guard = width_guard
        self.free_fall_guard = free_fall_guard
        self.required = strikes_required
        self.finder = StrikeFinder(threshold, width_guard)
        self.strikes = []
        self.recent = []
        self.handled = None
        self.after_max = 0.0
        self.low_start = None
        self.prev_t = None
        self.blocked_until = None
        self.last_fire = None
        self.paused = False

    def _restart(self):
        self.finder = StrikeFinder(self.threshold, self.width_guard)
        self.strikes = []
        self.recent = []
        self.handled = None
        self.after_max = 0.0

    def on_sample(self, t, x, y, z):
        g = magnitude(x, y, z)
        prev, self.prev_t = self.prev_t, t
        if self.free_fall_guard:
            if g < FREE_FALL_G:
                if self.low_start is None:
                    self.low_start = t - (t - prev if prev is not None else NOMINAL_PERIOD)
                if t - self.low_start >= FREE_FALL_MIN:
                    self.blocked_until = t + FREE_FALL_HOLD
            else:
                self.low_start = None
        if (self.blocked_until is not None and t < self.blocked_until) or \
                (self.last_fire is not None and t - self.last_fire < COOLDOWN):
            self.paused = True
            return False
        if self.paused:
            self.paused = False
            self._restart()

        self.recent.append((t, g))
        if t - self.recent[0][0] > HISTORY:
            self.recent = [r for r in self.recent if t - r[0] <= HISTORY]
        s = self.finder.feed(t, g)
        if s is not None:
            self.strikes.append(s[0])
            self.strikes = [x for x in self.strikes if t - x <= HISTORY]
            self.after_max = 0.0
        elif self.strikes and t - self.strikes[-1] >= QUIET_SKIP and g > self.after_max:
            self.after_max = g

        if self.finder.in_strike or len(self.strikes) < self.required:
            return False
        last = self.strikes[-1]
        if self.handled is not None and last <= self.handled:
            return False
        if self.rhythm_guard and t - last < ISOLATION_AFTER:
            return False
        self.handled = last
        first = self.strikes[-self.required]
        ok = PAIR_MIN <= last - first <= PAIR_MAX if self.required == 2 else True
        if self.rhythm_guard:
            if len(self.strikes) > self.required:
                ok = ok and first - self.strikes[-self.required - 1] >= ISOLATION_BEFORE
            ok = ok and self.after_max < self.quiet
            ok = ok and all(v < self.quiet for tt, v in self.recent
                            if first - ISOLATION_BEFORE <= tt <= first - QUIET_SKIP)
        if ok:
            self.last_fire = t
            self.strikes = []
            return True
        return False


def count(samples, threshold=DEFAULT_T, **flags):
    d = ShakeDetector(threshold, **flags)
    return sum(d.on_sample(*s) for s in samples)


def count_v013(samples, threshold=2.0):
    """v0.1.3's rule at its default, for the red of «two strikes fire»: 3 strokes in 800 ms, re-arm below
    0.7 of the threshold, 70 ms between strokes, 1 s cooldown."""
    peaks, armed, last, n = [], True, None, 0
    for t, x, y, z in samples:
        g = magnitude(x, y, z)
        if last is not None and t - last < 1000 * MS:
            continue
        while peaks and t - peaks[0] > 800 * MS:
            peaks.pop(0)
        if not armed:
            if g < threshold * 0.7:
                armed = True
            continue
        if g >= threshold:
            armed = False
            if not peaks or t - peaks[-1] >= 70 * MS:
                peaks.append(t)
            if len(peaks) >= 3:
                peaks, last, n = [], t, n + 1
    return n


CLUSTER_GAP = 600 * MS
LEAD_IN = 1000 * MS
CALIBRATION_BUFFER = 10_000 * MS
CANDIDATE_FRACTIONS = (0.6, 0.7, 0.8, 0.5, 0.9)
QUIET_MARGIN_G = 0.05


class Calibrator:
    """Shake twice to calibrate. Strikes are found at the floor threshold; a group of strikes ends after
    CLUSTER_GAP of quiet. From a group of two or more, b is the second-highest peak and c the highest of the
    rest (none: 0); q is the highest total in the quiet windows around the two highest strikes, and when it
    reaches the quiet minimum the threshold must be at least q / 0.75 + 0.05 g, so that the user's own
    wind-up or recoil does not break the quiet. The threshold is the first of 0.6, 0.7, 0.8, 0.5, 0.9 x b,
    raised to that bound and to the floor, capped at the ceiling, that is above c and at most b, and under
    which the detector itself, replaying the group with a second of lead-in, fires exactly once. None passes, or a lone strike: the group is refused (refused
    counts them) and the user tries again."""

    def __init__(self, floor=FLOOR_T, ceiling=CEILING_T):
        self.floor, self.ceiling = floor, ceiling
        self.finder = StrikeFinder(floor)
        self.buffer = []
        self.group = []
        self.result = None
        self.refused = 0

    def on_sample(self, t, x, y, z):
        """Returns the chosen threshold once, when a group passes; None otherwise."""
        if self.result is not None:
            return None
        self.buffer.append((t, x, y, z))
        if t - self.buffer[0][0] > CALIBRATION_BUFFER:
            self.buffer = [s for s in self.buffer if t - s[0] <= CALIBRATION_BUFFER]
        s = self.finder.feed(t, magnitude(x, y, z))
        if s is not None:
            self.group.append(s)
        if not self.group or self.finder.in_strike or t - self.group[-1][0] < CLUSTER_GAP:
            return None
        group, self.group = self.group, []
        if len(group) < 2:
            self.refused += 1
            return None
        peaks = sorted((p for _, p, _ in group), reverse=True)
        b = peaks[1]
        c = peaks[2] if len(peaks) > 2 else 0.0
        hits = sorted(sorted(group, key=lambda s: s[1], reverse=True)[:2])
        s1, s2 = hits[0][0], hits[1][0]
        q = max((magnitude(*x[1:]) for x in self.buffer
                 if s1 - ISOLATION_BEFORE <= x[0] <= s1 - QUIET_SKIP or
                 s2 + QUIET_SKIP <= x[0] <= s2 + ISOLATION_AFTER), default=0.0)
        quiet_floor = q / QUIET_FRACTION + QUIET_MARGIN_G if q >= QUIET_MIN_G else 0.0
        start = group[0][0] - LEAD_IN
        replay = [x for x in self.buffer if x[0] >= start]
        for f in CANDIDATE_FRACTIONS:
            th = min(max(f * b, quiet_floor, self.floor), self.ceiling)
            if th <= c or th > b:
                continue
            if count(replay, th) == 1:
                self.result = (th, peaks[0], b)
                return th
        self.refused += 1
        return None


def calibrate(samples, floor=FLOOR_T, ceiling=CEILING_T):
    """(threshold or None, groups refused) after feeding every sample."""
    c = Calibrator(floor, ceiling)
    for s in samples:
        th = c.on_sample(*s)
        if th is not None:
            return th, c.refused
    return None, c.refused


# The trace format, as TraceCsv.kt writes and reads it: '#' lines are comments, then the header line, then
# one sample per line: the sensor timestamp in ns and the three axes in m/s2.
HEADER = 't_ns,x_ms2,y_ms2,z_ms2'


def write_csv(path, samples, comments=()):
    with open(path, 'w') as f:
        for c in comments:
            f.write(f'# {c}\n')
        f.write(HEADER + '\n')
        for t, x, y, z in samples:
            f.write(f'{t},{x:.4f},{y:.4f},{z:.4f}\n')


def read_csv(path):
    out = []
    with open(path) as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith('#') or line == HEADER:
                continue
            t, x, y, z = line.split(',')
            out.append((int(t), float(x), float(y), float(z)))
    return out
