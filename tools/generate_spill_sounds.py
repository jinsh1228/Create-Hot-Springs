"""Generate seamless spill and drain loops from kurt's Stream Sounds (CC BY 3.0).

Usage: python3 -B tools/generate_spill_sounds.py [path/to/stream-waterfall.zip]
Requires NumPy, SciPy and libsndfile with Vorbis and MP3 support.
Recordings: https://opengameart.org/content/stream-sounds
License: https://creativecommons.org/licenses/by/3.0/
"""

import argparse
import zipfile
from pathlib import Path

import numpy as np
from scipy import signal

from generate_flow_sounds import TARGET_RMS, rms, RATE, ROOT, field, preview_clip, verify, write_mp3, write_ogg


PREVIEW = ROOT.parents[5] / "docs/audio/spills.mp3"

# Recording, start (s), loop duration (s), and filter passband (Hz).
# These four takes are independent of the other continuous water sounds.
PROFILES = {
    "overflow": ("stream2", 0.4, 7.5, 100, 4500),
    "spill_impact": ("waterfall1", 8.0, 10.8, 200, 14000),
    "outlet": ("stream3", 0.2, 8.8, 100, 12000),
    "bath_drain": ("stream4", 0.2, 8.8, 50, 1800),
}


def recorded_loop(archive, profile):
    take, start, duration, low, high = profile
    source = field(archive, take)
    source = signal.sosfiltfilt(
        signal.butter(3, [low, high], "bandpass", fs=RATE, output="sos"), source
    )
    start = round(start * RATE)
    length = round(duration * RATE)
    overlap = RATE
    assert start + length + overlap <= len(source)
    samples = source[start:start + length].copy()

    # Blend the continuation of the excerpt into its beginning. At the wrap,
    # the following sample comes from immediately after the last loop sample.
    angle = np.linspace(0, np.pi / 2, overlap)
    samples[:overlap] = (
        samples[:overlap] * np.sin(angle)
        + source[start + length:start + length + overlap] * np.cos(angle)
    )

    # Keep the level consistent with the other water assets and limit peaks.
    samples = 0.8 * np.tanh(samples * TARGET_RMS / (0.8 * rms(samples)))
    return samples * TARGET_RMS / rms(samples)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", nargs="?", type=Path, default=Path("/tmp/stream-waterfall.zip"))
    args = parser.parse_args()

    ROOT.mkdir(parents=True, exist_ok=True)
    clips = []
    with zipfile.ZipFile(args.archive) as archive:
        for name, profile in PROFILES.items():
            samples = recorded_loop(archive, profile)
            path = ROOT / f"{name}.ogg"
            write_ogg(path, samples)
            decoded = verify(path, len(samples), loop=True)
            clips.append(preview_clip(decoded[:6 * RATE], 0.15))

    # Six seconds of each decoded asset, separated by one second of silence.
    gap = np.zeros(RATE, dtype=np.float32)
    preview = np.concatenate([clips[0], gap, clips[1], gap, clips[2], gap, clips[3]])
    write_mp3(PREVIEW, np.ascontiguousarray(preview, dtype=np.float32))
    print(f"Preview: {PREVIEW}")


if __name__ == "__main__":
    main()
