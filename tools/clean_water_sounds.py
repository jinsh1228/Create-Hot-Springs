"""Remove phase-locked tones from the original water recordings, then rebuild the roar.

Run with the sounds directory from 890d2546 as the argument. Without an argument
only inspect the shipped loops. Requires NumPy, SciPy and libsndfile (on Windows
set SNDFILE_LIBRARY to the full path of the DLL).
"""

import argparse
from pathlib import Path

import numpy as np
from scipy.fft import irfft, rfft
from scipy.ndimage import gaussian_filter1d

import generate_roar_sound
from generate_flow_sounds import RATE, read_ogg, rms, verify, write_ogg


SOUNDS = generate_roar_sound.SOUNDS
LOOPS = ("falling_water", "trickle", "running_water", "torrent", "overflow", "outlet", "shower_jet", "spill_impact", "vibra")
PERIOD = RATE // 10
FREQUENCIES = np.arange(80, 18001, 10)


def tones(samples):
    """Compare each harmonic of the repeating 100 ms pattern to nearby off-grid energy."""
    assert len(samples) % PERIOD == 0
    count = len(samples) // PERIOD
    spectrum = rfft(samples.astype(np.float64))
    bins = FREQUENCIES // 10 * count
    offsets = np.arange(2, min(64, count // 2))
    neighbours = bins[:, None] + np.r_[-offsets, offsets]
    floor = np.median(np.abs(spectrum[neighbours]), axis=1)
    ratio = np.abs(spectrum[bins]) / np.maximum(floor, 1e-10)
    return spectrum, bins, ratio


def clean(samples, loop):
    spectrum, bins, ratio = tones(samples)
    selected = ratio > 10 ** (10 / 20)
    if loop:
        # Change only the excess at the exact bin, with no filter transient across the wrap.
        spectrum[bins[selected]] /= ratio[selected]
        filtered = irfft(spectrum, n=len(samples))
    else:
        # The faucet builds up gradually. Follow the phase and level instead of subtracting
        # the loud part from the quiet onset.
        frames = samples.astype(np.float64).reshape(-1, PERIOD)
        partials = rfft(frames, axis=1)
        lines = bins[selected] // len(frames)
        noise = np.zeros_like(partials)
        noise[:, lines] = gaussian_filter1d(partials[:, lines], 3, axis=0) * (1 - 1 / ratio[selected])
        templates = irfft(noise, axis=1)
        edge = np.pad(templates, ((1, 1), (0, 0)), mode="edge")
        t = np.arange(PERIOD) / PERIOD - .5
        estimate = templates * (1 - np.abs(t)) + edge[:-2] * np.maximum(-t, 0) + edge[2:] * np.maximum(t, 0)
        fade = np.linspace(0, 1, PERIOD)
        estimate[0] *= fade
        estimate[-1] *= fade[::-1]
        filtered = samples - estimate.ravel()
    target = .12 if loop else rms(samples)
    return filtered * (target / rms(filtered))


def check():
    roar = np.abs(rfft(read_ogg(SOUNDS / "waterfall_roar.ogg")))
    sources = {name for name, *_ in generate_roar_sound.PARTS}
    for name in (*LOOPS, "tap_run"):
        samples = read_ogg(SOUNDS / f"{name}.ogg")
        _, bins, ratio = tones(samples)
        db = 20 * np.log10(np.maximum(ratio, 1e-10))
        worst = db[FREQUENCIES <= 2000].argmax()
        harmonics = np.isin(FREQUENCIES, [320, 640, 960])
        print(f"{name:14s} 320 / 640 / 960 Hz above neighbouring bins: {db[harmonics].round(1)} dB")
        assert db[worst] < 13, (name, FREQUENCIES[worst], db[worst])
        if name in sources:
            # Resampling the whole loop preserves the bin numbers in the slowed roar.
            for k in bins[harmonics]:
                excess = 20 * np.log10(roar[k] / np.median(roar[k - 40:k + 41]))
                assert excess < 13, ("waterfall_roar", name, k, excess)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("originals", type=Path, nargs="?")
    args = parser.parse_args()
    if args.originals:
        if args.originals.resolve() == SOUNDS.resolve():
            parser.error("Use the original recordings in a separate directory.")
        for name in (*LOOPS, "tap_run"):
            path = SOUNDS / f"{name}.ogg"
            source = read_ogg(args.originals / path.name)
            loop = name in LOOPS
            write_ogg(path, clean(source, loop), quality=.8)
            decoded = verify(path, len(source), loop)
            assert abs(20 * np.log10(rms(decoded) / rms(source))) < .25
        generate_roar_sound.main()
    check()


if __name__ == "__main__":
    main()
