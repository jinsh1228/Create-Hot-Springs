"""Generate the deep roar of a great waterfall from the mod's own falling water and torrent loops.

Both are slowed to three quarters of their pitch and stripped of their hiss, which is what is left of a fall heard from afar.
All of it is done on the circular loop, so the result joins up with itself as its sources do.

Usage: python3 -B tools/generate_roar_sound.py
Requires NumPy, SciPy and libsndfile with Ogg Vorbis support.
"""

from pathlib import Path

import numpy as np
from scipy import signal
from scipy.fft import irfft, rfft, rfftfreq

from generate_flow_sounds import RATE, read_ogg, rms, verify, write_ogg


SOUNDS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/japanese_hot_springs/sounds"
SECONDS = 20.6
# Recording, its share, and the frequencies (Hz) between which it is kept.
PARTS = (("falling_water", 1.0, 50, 750), ("torrent", 0.6, 70, 1100))
LEVEL = 0.12


def band(samples, low, high):
    """A soft band pass without a seam: the loop is filtered as the circle that it is."""
    frequencies = np.maximum(rfftfreq(len(samples), 1 / RATE), 0.01)
    response = (1 + (low / frequencies) ** 6) ** -0.5 * (1 + (frequencies / high) ** 4) ** -0.5
    return irfft(rfft(samples) * response, n=len(samples))


def main():
    length = round(SECONDS * RATE)
    mix = np.zeros(length)
    for name, share, low, high in PARTS:
        slowed = signal.resample(read_ogg(SOUNDS / f"{name}.ogg").astype(np.float64), length)
        part = band(slowed, low, high)
        mix += share * part / rms(part)
    mix = 0.8 * np.tanh(mix * LEVEL / (0.8 * rms(mix)))
    path = SOUNDS / "waterfall_roar.ogg"
    write_ogg(path, mix * LEVEL / rms(mix))
    verify(path, length, loop=True)


if __name__ == "__main__":
    main()
