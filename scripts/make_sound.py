#!/usr/bin/env python3
"""Makes the alarm sound inside the app: seven struck notes and a pause. Original work, made only from sine waves."""
# SPDX-License-Identifier: Apache-2.0
import array
import math
import pathlib
import wave

RATE = 22_050
LENGTH = 4.0
# (start in seconds, pitch in hertz): a rising figure in G major, answered once.
NOTES = [(0.0, 392.0), (0.3, 493.9), (0.6, 587.3), (0.9, 784.0), (1.5, 587.3), (1.8, 784.0), (2.1, 987.8)]
# A struck bar has a strong ground note and higher parts that fade sooner: (times the pitch, strength, seconds to fade).
PARTS = [(1.0, 1.0, 0.55), (3.93, 0.35, 0.16), (9.2, 0.12, 0.06)]


def main() -> None:
    mix = [0.0] * int(RATE * LENGTH)
    for start, pitch in NOTES:
        first = int(start * RATE)
        for i in range(first, len(mix)):
            t = (i - first) / RATE
            attack = min(1.0, t / 0.004)
            mix[i] += attack * sum(s * math.exp(-t / fade) * math.sin(2 * math.pi * pitch * m * t) for m, s, fade in PARTS)
    # The end fades to nothing, so the repeat has no click.
    for i in range(1, 2001):
        mix[-i] *= (i - 1) / 2000
    loudest = max(abs(v) for v in mix)
    samples = array.array("h", (round(v / loudest * 30_000) for v in mix))
    path = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/raw/morning.wav"
    with wave.open(str(path), "wb") as file:
        file.setnchannels(1)
        file.setsampwidth(2)
        file.setframerate(RATE)
        file.writeframes(samples.tobytes())
    print(path.name, path.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
