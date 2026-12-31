#!/usr/bin/env python3
"""Makes every sound of the game: python3 tools/sound.py [check]

No recordings and nothing from elsewhere: each sound is a few tones and some noise, added up here. The notes come from
one scale of five (D E G A B), so that whatever plays at the same time fits together. The files are small, mono and
quiet at their beginning and end, so nothing clicks.
"""
import math
import random
import struct
import sys
import wave
from pathlib import Path

RATE = 22050
OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/sounds"
D, E, G, A, B = 293.66, 329.63, 392.00, 440.00, 493.88


def empty(seconds): return [0.0] * int(RATE * seconds)


def add(track, at, sound, volume=1.0):
    start = int(at * RATE)
    if len(track) < start + len(sound): track.extend([0.0] * (start + len(sound) - len(track)))
    for i, s in enumerate(sound): track[start + i] += s * volume
    return track


def tone(pitch, seconds, partials, decay, attack=0.004, glide=0.0):
    """A struck tone. [partials] are pairs of multiple and strength, and higher ones fade sooner."""
    out = empty(seconds); phase = [0.0] * len(partials)
    for i in range(len(out)):
        t = i / RATE; f = pitch * (1 + glide * t); s = 0.0
        for k, (m, v) in enumerate(partials):
            phase[k] += 2 * math.pi * f * m / RATE
            s += v * math.sin(phase[k]) * math.exp(-t * decay * (0.6 + 0.4 * m))
        out[i] = s * min(1, t / attack)
    return out


def noise(seconds, decay, low, high, seed, attack=0.002):
    """Noise between two pitches, through two simple filters."""
    r = random.Random(seed); out = empty(seconds); a = b = 0.0
    up = 1 - math.exp(-2 * math.pi * high / RATE); down = 1 - math.exp(-2 * math.pi * low / RATE)
    for i in range(len(out)):
        t = i / RATE; a += up * (r.uniform(-1, 1) - a); b += down * (a - b)
        out[i] = (a - b) * math.exp(-t * decay) * min(1, t / attack)
    return out


WOOD = [(1, 1.0), (3.9, 0.28), (9.2, 0.08)]          # a marimba
BELL = [(1, 1.0), (2.76, 0.45), (5.4, 0.22), (8.9, 0.1)]
SOFT = [(1, 1.0), (2, 0.25), (3, 0.08)]              # a flute without breath
STEEL = [(1, 0.7), (1.51, 0.6), (2.93, 0.5), (4.18, 0.35), (6.3, 0.2)]


def wood(p, s=0.35, d=11): return tone(p, s, WOOD, d)
def bell(p, s=0.9, d=4.5): return tone(p, s, BELL, d)
def soft(p, s=0.3, d=6): return tone(p, s, SOFT, d, attack=0.03)
def thud(p, s=0.22, d=17): return tone(p, s, [(1, 1.0), (1.6, 0.4)], d, glide=-1.6)


def melody(notes, step, make, volume=1.0):
    track = empty(0.01)
    for i, n in enumerate(notes): add(track, i * step, make(n), volume)
    return track


def mix(*parts):
    track = empty(0.01)
    for at, sound, volume in parts: add(track, at, sound, volume)
    return track


SOUNDS = {
    # name: (loudness from 0 to 1, what it is made of)
    "tap": (0.16, lambda: mix((0, wood(2 * A, 0.07, 60), 1), (0, noise(0.02, 200, 1500, 6000, 1), 0.3))),
    "page": (0.16, lambda: mix((0, noise(0.16, 18, 900, 5200, 2, attack=0.05), 1))),
    "steps": (0.24, lambda: mix(*[(i * 0.17, noise(0.08, 45, 120, 1100, 3 + i, attack=0.006), 1 - 0.15 * i) for i in range(3)])),
    "right": (0.42, lambda: melody([2 * G, 2 * B], 0.07, lambda n: wood(n, 0.4, 9))),
    "wrong": (0.34, lambda: melody([G / 1.0, E], 0.11, lambda n: tone(n / 1.5, 0.3, SOFT, 9, attack=0.012))),
    "new": (0.36, lambda: mix((0, bell(2 * D, 0.9), 0.8), (0.09, bell(2 * A, 0.9), 0.6))),
    "late": (0.26, lambda: melody([2 * A, 2 * A], 0.13, lambda n: wood(n, 0.12, 26))),
    "hit": (0.52, lambda: mix((0, thud(150), 1), (0, noise(0.12, 34, 300, 3600, 7), 0.9), (0.01, wood(D, 0.18, 20), 0.35))),
    "graze": (0.3, lambda: mix((0, noise(0.12, 28, 700, 4200, 8, attack=0.02), 1), (0.02, thud(190, 0.12, 30), 0.4))),
    "critical": (0.6, lambda: mix((0, thud(130), 1), (0, noise(0.16, 26, 300, 5200, 9), 1), (0.02, tone(2 * A, 0.5, STEEL, 8), 0.4), (0.05, bell(4 * D, 0.6, 6), 0.25))),
    "spell": (0.5, lambda: mix((0, melody([2 * D, 2 * G, 2 * A, 4 * D], 0.055, lambda n: bell(n, 0.8, 5)), 1), (0.2, noise(0.3, 9, 2500, 9000, 10, attack=0.08), 0.25), (0.2, thud(140), 0.7))),
    "block": (0.46, lambda: mix((0, wood(D / 1.0, 0.2, 18), 1), (0, tone(3 * A / 2, 0.3, STEEL, 13), 0.35), (0, noise(0.05, 70, 500, 5000, 11), 0.5))),
    "hurt": (0.5, lambda: mix((0, thud(95, 0.3, 12), 1), (0, noise(0.1, 30, 90, 900, 12), 0.7))),
    "stagger": (0.46, lambda: mix((0, thud(110), 1), (0.05, melody([A, G, E], 0.06, lambda n: wood(n, 0.2, 15)), 0.6), (0, noise(0.2, 14, 200, 2000, 13), 0.5))),
    "heal": (0.36, lambda: mix(*[(i * 0.06, tone(n, 0.18, SOFT, 14, attack=0.01, glide=1.8), 0.8) for i, n in enumerate([D, G, A, 2 * D])])),
    "win": (0.52, lambda: mix((0, melody([G, B, 2 * D], 0.1, lambda n: wood(n, 0.5, 6)), 1), (0.3, mix((0, wood(2 * G, 0.9, 4), 1), (0, wood(2 * D, 0.9, 4), 0.6), (0, bell(4 * G, 1.0, 4), 0.2)), 1))),
    "lose": (0.4, lambda: melody([A, G, E, D], 0.16, lambda n: tone(n / 2, 0.6, SOFT, 5, attack=0.02))),
    "quest": (0.42, lambda: mix((0, melody([2 * D, 2 * A], 0.12, lambda n: soft(n, 0.5, 5)), 1), (0.12, bell(4 * A, 0.7, 6), 0.12))),
    "done": (0.5, lambda: mix((0, melody([2 * D, 2 * E, 2 * A, 4 * D], 0.1, lambda n: bell(n, 1.0, 4)), 1), (0.3, soft(D, 0.7, 4), 0.5))),
    "level": (0.54, lambda: mix((0, melody([G, A, B, 2 * D, 2 * E, 2 * G], 0.07, lambda n: wood(n, 0.5, 7)), 0.8), (0.42, bell(4 * G, 1.2, 3.4), 0.35), (0.42, bell(4 * D, 1.2, 3.4), 0.3))),
    "item": (0.32, lambda: mix((0, bell(4 * E, 0.35, 11), 0.8), (0.06, bell(4 * A, 0.45, 9), 0.8))),
    "plop": (0.42, lambda: mix((0, tone(240, 0.16, [(1, 1.0)], 16, glide=6.5), 1), (0, noise(0.1, 30, 500, 3000, 14), 0.35))),
    "anvil": (0.4, lambda: mix((0, tone(4 * D, 0.6, STEEL, 8), 0.8), (0, noise(0.03, 90, 1500, 8000, 15), 0.8), (0, thud(170, 0.1, 30), 0.6))),
    "pick": (0.42, lambda: mix((0, noise(0.09, 42, 400, 3800, 16), 1), (0, tone(3 * D, 0.14, STEEL, 26), 0.45), (0.05, noise(0.14, 22, 150, 1300, 17), 0.5))),
}


def finish(track, loudness):
    """The loudest moment is always the same, and both ends are silent."""
    top = max(abs(s) for s in track); fade = int(0.012 * RATE)
    out = [s / top * loudness for s in track]
    for i in range(min(fade, len(out))): out[-1 - i] *= i / fade
    out[0] = 0.0
    return out


def make():
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.wav"):
        if old.stem not in SOUNDS: old.unlink()
    for name, (loudness, recipe) in SOUNDS.items():
        track = finish(recipe(), loudness)
        with wave.open(str(OUT / f"{name}.wav"), "wb") as f:
            f.setnchannels(1); f.setsampwidth(2); f.setframerate(RATE)
            f.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, s)) * 32000)) for s in track))


def check():
    problems = []; total = 0
    for name, (loudness, _) in SOUNDS.items():
        path = OUT / f"{name}.wav"
        if not path.exists(): problems.append(f"{name} is missing"); continue
        with wave.open(str(path)) as f:
            n = f.getnframes(); s = struct.unpack(f"<{n}h", f.readframes(n))
        total += path.stat().st_size
        seconds = n / RATE; top = max(map(abs, s)) / 32000; mean = math.sqrt(sum(x * x for x in s) / n) / 32000; drift = abs(sum(s) / n) / 32000
        if "-v" in sys.argv: print(f"{name:9} {seconds:5.2f} s  loudest {top:.2f}  mean {mean:.3f}")
        if not 0.05 <= seconds <= 2.2: problems.append(f"{name} takes {seconds:.2f} s")
        if abs(top - loudness) > 0.02: problems.append(f"{name} is as loud as {top:.2f}")
        if abs(s[0]) > 200 or abs(s[-1]) > 200: problems.append(f"{name} clicks at one end")
        if drift > 0.01: problems.append(f"{name} is not centred")
    for path in OUT.glob("*.wav"):
        if path.stem not in SOUNDS: problems.append(f"{path.name} belongs to nothing")
    print("\n".join(problems + [f"{len(SOUNDS)} sounds, {total // 1024} KB, {len(problems)} problems"]))
    return not problems


if __name__ == "__main__":
    if "check" not in sys.argv: make()
    sys.exit(0 if check() else 1)
