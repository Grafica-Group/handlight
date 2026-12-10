#!/usr/bin/env python3
"""Drives the emulator's sensors through its console, on one socket so that a stroke's timing is not
paid per adb call (Commission 2379).

Usage:
  ci/console.py get proximity             prints the console's reading
  ci/console.py prox CM                   sets the proximity distance
  ci/console.py shake G [STROKES]         STROKES strokes (default 4) of magnitude G (in g), then rest
  ci/console.py strikes G [N] [GAP]       N strikes (default 2) of G g, each held STRIKE_HOLD s, starting GAP s
                                          (default 0.25) apart, with rest at 1 g before and after (C2403)
  ci/console.py rest                      the phone lying still: 1 g

A stroke is the magnitude G held HOLD seconds (gravity on z, the rest on y, alternating sign as a
hand going back and forth), then 1 g held HOLD seconds so the detector re-arms (below 0.7 of the
threshold). With HOLD 0.12 the strokes start 0.24 s apart, so three fit in the detector's 0.8 s window.
Exit 0 when every command answered OK, 1 otherwise.
"""
import math
import os
import socket
import sys
import time

G = 9.80665
HOLD = 0.12
STRIKE_HOLD = 0.08
PORT = int(os.environ.get("EMULATOR_CONSOLE_PORT", "5554"))


class Console:
    def __init__(self):
        self.sock = socket.create_connection(("127.0.0.1", PORT), timeout=10)
        self.buf = b""
        self.read_reply()  # the banner ends with OK
        token_path = os.path.expanduser("~/.emulator_console_auth_token")
        token = open(token_path).read().strip() if os.path.exists(token_path) else ""
        if token:
            self.cmd(f"auth {token}")

    def read_reply(self):
        lines = []
        while True:
            while b"\n" not in self.buf:
                chunk = self.sock.recv(4096)
                if not chunk:
                    raise SystemExit("console closed the connection")
                self.buf += chunk
            line, self.buf = self.buf.split(b"\n", 1)
            text = line.decode(errors="replace").rstrip("\r")
            if text == "OK":
                return lines
            if text.startswith("KO"):
                raise SystemExit(f"console refused: {text}")
            lines.append(text)

    def cmd(self, text):
        self.sock.sendall((text + "\n").encode())
        return self.read_reply()


def accel(c, x, y, z):
    c.cmd(f"sensor set acceleration {x:.3f}:{y:.3f}:{z:.3f}")


def main(argv):
    if not argv:
        print(__doc__)
        return 2
    c = Console()
    op = argv[0]
    if op == "get":
        print("\n".join(c.cmd(f"sensor get {argv[1]}")))
    elif op == "prox":
        c.cmd(f"sensor set proximity {float(argv[1]):.2f}")
        print("\n".join(c.cmd("sensor get proximity")))
    elif op == "rest":
        accel(c, 0, 0, G)
    elif op == "shake":
        g = float(argv[1])
        strokes = int(argv[2]) if len(argv) > 2 else 4
        lateral = G * math.sqrt(max(g * g - 1.0, 0.0))
        start = time.monotonic()
        for i in range(strokes):
            accel(c, 0, lateral if i % 2 == 0 else -lateral, G)
            time.sleep(HOLD)
            accel(c, 0, 0, G)
            time.sleep(HOLD)
        print(f"shake: {strokes} strokes of {g} g (lateral {lateral:.2f} m/s2) in {time.monotonic() - start:.2f} s")
    elif op == "strikes":
        g = float(argv[1])
        n = int(argv[2]) if len(argv) > 2 else 2
        gap = float(argv[3]) if len(argv) > 3 else 0.25
        lateral = G * math.sqrt(max(g * g - 1.0, 0.0))
        accel(c, 0, 0, G)
        time.sleep(0.7)  # the quiet before the first strike
        start = time.monotonic()
        for i in range(n):
            t0 = time.monotonic()
            accel(c, 0, lateral, G)
            time.sleep(STRIKE_HOLD)
            accel(c, 0, 0, G)
            if i < n - 1:
                time.sleep(max(gap - (time.monotonic() - t0), 0.0))
        took = time.monotonic() - start
        time.sleep(0.9)  # the quiet after, past the detector's 600 ms decision
        print(f"strikes: {n} of {g} g (lateral {lateral:.2f} m/s2), {gap} s apart, in {took:.2f} s")
    else:
        print(__doc__)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
