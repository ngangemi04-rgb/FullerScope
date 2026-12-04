#!/usr/bin/env python3
"""
Per-stage timing of the app's live waveform, from the phone's LAT log.

On the phone: Settings -> Testing mode ON, then Start Listening with the board attached
for ~20 s. On the PC, phone plugged in:

    python tools/latency_report.py            # reads `adb logcat -d -s LAT`, then clears it
    python tools/latency_report.py log.txt    # or a saved logcat

Stages (app/src/.../audio/LatencyLog.kt):
    usb   a USB bulk read returned and was decoded   (n = samples it carried)
    read  the monitor loop received samples          (n = samples)
    emit  a new frame was published to the trace
    draw  the trace's Canvas drew

It reports how often each stage happens (the cadence that showed as 64 ms steps on
video), how many samples each USB read carries, and the in-app delays from a USB read
to the frame that shows it and from that frame to the next draw. It cannot see the
board's own buffering or the display's scan-out; those are what the 240 fps video adds.
"""
import os
import re
import shutil
import statistics
import subprocess
import sys
from pathlib import Path

LINE = re.compile(r"\bLAT\s*:\s*(\w+) n=(\d+) t=(\d+)")


def find_adb():
    p = Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk/platform-tools/adb.exe"
    return str(p) if p.is_file() else shutil.which("adb")


def load(argv):
    if len(argv) > 1:
        return Path(argv[1]).read_text(encoding="utf-8", errors="replace").splitlines()
    adb = find_adb()
    if not adb:
        sys.exit("adb not found; pass a saved logcat file instead.")
    out = subprocess.run([adb, "logcat", "-d", "-s", "LAT"], capture_output=True, text=True).stdout
    subprocess.run([adb, "logcat", "-c"], capture_output=True)
    return out.splitlines()


def stats(values):
    if not values:
        return "—"
    v = sorted(values)
    p90 = v[min(len(v) - 1, int(0.9 * len(v)))]
    return (f"mean {statistics.mean(v):6.1f}  median {statistics.median(v):6.1f}  "
            f"p90 {p90:6.1f}  max {v[-1]:6.1f} ms  (n={len(v)})")


def main():
    events = []
    for line in load(sys.argv):
        m = LINE.search(line)
        if m:
            events.append((m.group(1), int(m.group(2)), int(m.group(3)) / 1e6))
    if not events:
        sys.exit("No LAT lines. Is Testing mode on, and did you Start Listening after turning it on?")
    events.sort(key=lambda e: e[2])
    span = (events[-1][2] - events[0][2]) / 1000
    print(f"{len(events)} events over {span:.1f} s\n")

    by = {}
    for s, n, t in events:
        by.setdefault(s, []).append((n, t))

    print("How often each stage happens (gap between consecutive events):")
    for s in ("usb", "read", "emit", "draw"):
        ts = [t for _, t in by.get(s, [])]
        gaps = [b - a for a, b in zip(ts, ts[1:])]
        print(f"  {s:5} {stats(gaps)}")

    usb = [(n, t) for n, t in by.get("usb", []) if n > 0]
    if usb:
        ns = [n for n, _ in usb]
        print(f"\nSamples per USB read: mean {statistics.mean(ns):.0f}, min {min(ns)}, max {max(ns)}")
        empty = sum(1 for n, _ in by.get("usb", []) if n == 0)
        if empty:
            print(f"  ({empty} reads carried no complete frame, e.g. header-only transfers)")

    # In-app delays: each USB read -> the first emit after it; each emit -> the first draw after it.
    def follow(src, dst):
        out, j = [], 0
        dts = [t for _, t in by.get(dst, [])]
        for _, t in by.get(src, []):
            while j < len(dts) and dts[j] < t:
                j += 1
            if j < len(dts):
                out.append(dts[j] - t)
        return out

    print("\nDelays inside the app:")
    print(f"  usb  -> emit  {stats(follow('usb', 'emit'))}")
    print(f"  emit -> draw  {stats(follow('emit', 'draw'))}")
    print("\nTo read it: a usb gap near 16 ms means firmware 2.1 is streaming; near 64 ms means the")
    print("board still runs 2.0 (Settings -> Hardware diagnostics -> Upload firmware). The total a")
    print("tap sees is board buffering (avg half a frame) + usb->emit + emit->draw + ~1-2 display frames.")


if __name__ == "__main__":
    main()
