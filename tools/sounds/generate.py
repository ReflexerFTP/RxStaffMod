"""Synthesize RxStaff's interface sounds (soft sine tones). Requires numpy and soundfile.

    python tools/sounds/generate.py

Writes ui_open.ogg, ui_close.ogg, ui_click.ogg, check_minute.ogg and check_timeup.ogg (mono, 44.1 kHz, Vorbis) to
src/main/resources/assets/rxgui/sounds. Everything is generated here; no samples are used.
"""

from pathlib import Path

import numpy as np
import soundfile

RATE = 44100


def tone(freq, length, start=0.0, attack=0.008, decay=0.25, level=1.0, glide=1.0):
    """Sine with a short fade-in and an exponential tail; ``glide`` bends the pitch towards freq*glide."""
    t = np.arange(int(RATE * length)) / RATE
    f = freq * (1 + (glide - 1) * (1 - np.exp(-t / 0.04)))
    phase = 2 * np.pi * np.cumsum(f) / RATE
    envelope = np.minimum(1, t / attack) * np.exp(-t / decay)
    wave = np.sin(phase) + 0.12 * np.sin(2 * phase)  # a faint octave keeps it round, not hollow
    return np.concatenate([np.zeros(int(RATE * start)), wave * envelope * level])


def mix(*parts):
    size = max(len(p) for p in parts)
    out = np.zeros(size)
    for p in parts:
        out[:len(p)] += p
    # Gentle fade at the very end so the tail never clicks.
    fade = min(len(out), int(RATE * 0.03))
    out[-fade:] *= np.linspace(1, 0, fade)
    return out


def save(name, samples, peak):
    samples = samples / np.max(np.abs(samples)) * peak
    destination = Path(__file__).resolve().parents[2] / "src/main/resources/assets/rxgui/sounds" / name
    soundfile.write(destination, samples.astype(np.float32), RATE, format="OGG", subtype="VORBIS")
    print(f"{name}: {len(samples) / RATE:.2f} s")


def main():
    # Open: two quiet notes rising a fifth (A5 -> E6) with a soft low bed.
    save("ui_open.ogg", mix(
        tone(880.0, 0.55, attack=0.012, decay=0.20, level=0.75),
        tone(1318.5, 0.60, start=0.07, attack=0.012, decay=0.24, level=0.6),
        tone(440.0, 0.45, attack=0.02, decay=0.14, level=0.25),
    ), 0.55)
    # Close: the same notes falling, shorter and quieter.
    save("ui_close.ogg", mix(
        tone(1318.5, 0.40, attack=0.01, decay=0.13, level=0.55),
        tone(880.0, 0.45, start=0.06, attack=0.01, decay=0.16, level=0.7),
    ), 0.42)
    # Click: a short soft "tock" that slides slightly down in pitch.
    save("ui_click.ogg", mix(
        tone(1046.5, 0.12, attack=0.002, decay=0.028, level=1.0, glide=0.82),
        tone(2093.0, 0.08, attack=0.002, decay=0.012, level=0.18),
    ), 0.5)
    # Check, one minute left: two gentle notes falling a third, a little louder than the UI sounds.
    save("check_minute.ogg", mix(
        tone(1318.5, 0.45, attack=0.01, decay=0.18, level=0.8),
        tone(1046.5, 0.60, start=0.16, attack=0.01, decay=0.24, level=0.8),
    ), 0.6)
    # Check, time is up: three soft pulses on one note.
    save("check_timeup.ogg", mix(
        tone(987.8, 0.30, attack=0.008, decay=0.09, level=0.9),
        tone(987.8, 0.30, start=0.22, attack=0.008, decay=0.09, level=0.9),
        tone(987.8, 0.50, start=0.44, attack=0.008, decay=0.20, level=0.9),
        tone(493.9, 0.70, start=0.44, attack=0.02, decay=0.25, level=0.3),
    ), 0.65)


if __name__ == "__main__":
    main()
