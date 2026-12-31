# SPDX-License-Identifier: GPL-3.0-only
"""Erzeugt den eingebauten Weckton app/src/main/res/raw/weckton.wav. Selbst berechnet, keine fremde Aufnahme."""
import math
import struct
import wave
from pathlib import Path

RATE = 22_050
LENGTH = 3.0
# Beginn in Sekunden und Tonhöhe: zweimal ein aufsteigender Dreiklang, dann eine Pause.
NOTES = [(0.0, 659.26), (0.2, 783.99), (0.4, 1046.5), (0.9, 659.26), (1.1, 783.99), (1.3, 1046.5)]

samples = [0.0] * int(RATE * LENGTH)
for start, pitch in NOTES:
    for i in range(int(RATE * 0.9)):
        t = i / RATE
        shape = min(t / 0.005, 1) * math.exp(-5 * t) * min((0.9 - t) / 0.05, 1)
        tone = math.sin(2 * math.pi * pitch * t) + 0.35 * math.sin(4 * math.pi * pitch * t) + 0.15 * math.sin(6 * math.pi * pitch * t)
        samples[int(start * RATE) + i] += shape * tone
peak = max(abs(s) for s in samples)
target = Path(__file__).resolve().parent.parent / "app/src/main/res/raw/weckton.wav"
with wave.open(str(target), "wb") as out:
    out.setnchannels(1)
    out.setsampwidth(2)
    out.setframerate(RATE)
    out.writeframes(b"".join(struct.pack("<h", int(s / peak * 30_000)) for s in samples))
