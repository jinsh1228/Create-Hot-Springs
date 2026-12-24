"""Three taps of a drop on a wet floor, made from scratch: a short slap of water, the dull knock of the floor and a few flying droplets.

Usage: python3 -B tools/generate_drip_sounds.py
Requires NumPy, SciPy and libsndfile with Vorbis and MP3 support. The result contains no recording and is released under CC0.
"""
import numpy as np
from scipy import signal

from generate_flow_sounds import RATE, ROOT, verify, write_mp3, write_ogg

PREVIEW = ROOT.parent / "drip-floor.mp3"


def tap(seed, knock, length=.17):
    rng = np.random.default_rng(seed)
    count = round(length * RATE)
    t = np.arange(count) / RATE

    def slap(start, decay, low, high, gain):
        noise = signal.sosfilt(signal.butter(2, [low, high], "bandpass", fs=RATE, output="sos"), rng.standard_normal(count))
        after = np.clip(t - start, 0, None)
        return gain * noise * np.exp(-after / decay) * np.clip((t - start) / .0006, 0, 1)

    out = slap(.004, .0075, 1400, 7800, 1)
    out += slap(.007, .021, 700, 3200, .34)
    after = np.clip(t - .004, 0, None)
    out += .32 * np.sin(2 * np.pi * knock * after) * np.exp(-after / .011) * (t > .004)
    out += .12 * np.sin(2 * np.pi * knock * 2.36 * after) * np.exp(-after / .006) * (t > .004)
    for _ in range(4):
        out += slap(.024 + .075 * rng.random(), .0028, 2600, 9500, .09 + .1 * rng.random())
    out[-1200:] *= np.linspace(1, 0, 1200) ** 2
    return .62 * out / np.max(np.abs(out))


def main():
    ROOT.mkdir(parents=True, exist_ok=True)
    drops = []
    for number, (seed, knock) in enumerate(((21, 540), (22, 470), (23, 610)), 1):
        samples = tap(seed, knock)
        path = ROOT / f"drip_floor_{number}.ogg"
        write_ogg(path, samples)
        verify(path, len(samples), False)
        drops += [samples, np.zeros(RATE // 2)]
    write_mp3(PREVIEW, np.concatenate(drops))


if __name__ == "__main__":
    main()
