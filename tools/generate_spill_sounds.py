"""Synthesize original seamless water loops for overflow, impact and outlets.

Usage: python3 -B tools/generate_spill_sounds.py
Requires NumPy, SciPy and libsndfile with Vorbis and MP3 support.
No recordings or existing sound files are used as input.
"""


import numpy as np

from generate_flow_sounds import TARGET_RMS, rms, RATE, ROOT, make_loop, preview_clip, verify, write_mp3, write_ogg


PREVIEW = ROOT.parents[5] / "docs/audio/spills.mp3"

# Same profile format as generate_flow_sounds: duration, turbulence bands,
# spray grains, and entrained bubbles (frequencies in Hz, durations in seconds).
PROFILES = {
    # A thin sheet sliding over the rim: soft, fine rippling with few bubbles.
    "overflow": (
        11.3,
        [(150, 850, -0.3, 0.38), (700, 4100, -0.35, 0.46), (3500, 9800, -0.4, 0.16)],
        (85, 0.012, 0.085, 800, 9200, 0.48),
        (22, 520, 2500, 0.004, 0.014, 0.45),
    ),
    # Water striking the floor or pool: fuller splash and scattered droplets.
    "spill_impact": (
        10.8,
        [(100, 720, -0.05, 0.45), (550, 3300, 0.0, 0.39), (2400, 12500, -0.1, 0.40)],
        (128, 0.025, 0.145, 500, 12500, 0.82),
        (86, 240, 1900, 0.005, 0.027, 0.63),
    ),
    # A concentrated stream from a bath spout: clear, steady, watery burbling.
    "outlet": (
        11.7,
        [(180, 1000, -0.1, 0.37), (650, 3200, -0.25, 0.48), (2800, 9200, -0.35, 0.20)],
        (105, 0.009, 0.063, 950, 9000, 0.49),
        (110, 350, 2300, 0.004, 0.024, 0.76),
    ),
    # A drain alternately swallowing water and pockets of air.
    "bath_drain": (
        12.1,
        [(80, 510, -0.45, 0.38), (320, 1600, -0.5, 0.25), (1400, 5000, -0.4, 0.08)],
        (36, 0.018, 0.098, 260, 4200, 0.36),
        (62, 140, 860, 0.009, 0.036, 0.92),
    ),
}


def main():
    ROOT.mkdir(parents=True, exist_ok=True)
    clips = []
    for seed, (name, profile) in enumerate(PROFILES.items(), 7421):
        samples = make_loop(np.random.default_rng(seed), profile)
        if name == "bath_drain":
            # Irregular intake surges modulate the low hollow bubbles with a cyclic envelope.
            phase = np.arange(len(samples)) * (2 * np.pi / len(samples))
            samples *= .78 + .14 * np.sin(7*phase + np.sin(11*phase)) + .11 * np.sin(17*phase)
            samples *= TARGET_RMS / rms(samples)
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
