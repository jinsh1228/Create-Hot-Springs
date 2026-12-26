"""Generate field-recording-based seamless water ambience and individual water drops.

Usage: python3 tools/generate_flow_sounds.py /path/to/stream-waterfall.zip /path/to/atmosbasement.mp3_.flac
Requires NumPy, SciPy and libsndfile with Ogg Vorbis and MP3 support.
All stochastic sources are seeded. Loop textures are synthesized on a circular
timeline, including transients that cross the boundary.
"""

import ctypes as c
import os
import sys
import hashlib
import tempfile
import zipfile
from pathlib import Path

import numpy as np
from scipy import signal
from scipy.fft import rfft, irfft, rfftfreq


RATE = 44100
ROOT = Path(__file__).resolve().parents[1] / "build/legacy-audio/sounds"
PREVIEW = ROOT.parent / "water.mp3"
TARGET_RMS = 0.12


class Info(c.Structure):
    _fields_ = [
        ("frames", c.c_longlong),
        ("samplerate", c.c_int),
        ("channels", c.c_int),
        ("format", c.c_int),
        ("sections", c.c_int),
        ("seekable", c.c_int),
    ]


lib = c.CDLL(os.environ.get("SNDFILE_LIBRARY", "libsndfile.so.1"))
lib.sf_open.argtypes = [c.c_char_p, c.c_int, c.POINTER(Info)]
lib.sf_open.restype = c.c_void_p
lib.sf_close.argtypes = [c.c_void_p]
lib.sf_close.restype = c.c_int
lib.sf_command.argtypes = [c.c_void_p, c.c_int, c.c_void_p, c.c_int]
lib.sf_command.restype = c.c_int
for function in (lib.sf_readf_float, lib.sf_writef_float):
    function.argtypes = [c.c_void_p, c.POINTER(c.c_float), c.c_longlong]
    function.restype = c.c_longlong


def write_ogg(path, samples, quality=0.65):
    data = np.ascontiguousarray(samples, dtype=np.float32)
    info = Info(0, RATE, 1, 0x200060, 0, 0)  # Ogg container, Vorbis codec
    handle = lib.sf_open(str(path).encode(), 0x20, c.byref(info))
    if not handle:
        raise OSError(f"Cannot open {path}")
    try:
        quality = c.c_double(quality)
        lib.sf_command(handle, 0x1300, c.byref(quality), c.sizeof(quality))
        for offset in range(0, data.size, 65536):
            chunk = data[offset:offset + 65536]
            written = lib.sf_writef_float(handle, chunk.ctypes.data_as(c.POINTER(c.c_float)), chunk.size)
            if written != chunk.size:
                raise OSError(f"Short write to {path}: {written}")
    finally:
        if lib.sf_close(handle) != 0:
            raise OSError(f"Cannot finalize {path}")


def read_ogg(path):
    info = Info()
    handle = lib.sf_open(str(path).encode(), 0x10, c.byref(info))
    if not handle:
        raise OSError(f"Cannot decode {path}")
    try:
        assert info.channels == 1 and info.samplerate == RATE
        assert info.format == 0x200060
        data = np.empty(info.frames, dtype=np.float32)
        for offset in range(0, data.size, 65536):
            chunk = data[offset:offset + 65536]
            assert lib.sf_readf_float(handle, chunk.ctypes.data_as(c.POINTER(c.c_float)), chunk.size) == chunk.size
        return data
    finally:
        lib.sf_close(handle)


def rms(samples):
    return float(np.sqrt(np.mean(np.square(samples, dtype=np.float64))))


def circular_noise(rng, length, low, high, tilt=0.0):
    """Band-limited turbulence with no filter start-up or end discontinuity."""
    frequencies = rfftfreq(length, 1 / RATE)
    safe = np.maximum(frequencies, 0.01)
    response = (1 + (low / safe) ** 6) ** -0.5
    response *= (1 + (safe / high) ** 6) ** -0.5
    response *= (safe / np.sqrt(low * high)) ** tilt
    response[0] = 0.0
    noise = irfft(rfft(rng.standard_normal(length)) * response, n=length)
    return noise / rms(noise)


def spray(rng, duration, low, high, attack=0.0015):
    """A fast impact followed by irregular, broadband spray."""
    length = max(32, round(duration * RATE))
    t = np.arange(length) / RATE
    sos = signal.butter(2, (low, high), btype="bandpass", fs=RATE, output="sos")
    noise = signal.sosfilt(sos, rng.standard_normal(length))
    envelope = (1 - np.exp(-t / attack)) * np.exp(-t / (duration * 0.22))
    envelope *= np.minimum(1, (duration - t) / (duration * 0.14))
    return noise * envelope / max(rms(noise), 1e-12)


def bubble(rng, frequency, decay, bend):
    """Damped resonance of a newly entrained air bubble, with slight pitch motion."""
    duration = decay * 8
    t = np.arange(round(duration * RATE)) / RATE
    # The initial pressure disturbance relaxes quickly as the bubble oscillates.
    phase = 2 * np.pi * frequency * (t + bend * decay * (1 - np.exp(-t / decay)))
    envelope = (1 - np.exp(-t / 0.00035)) * np.exp(-t / decay)
    envelope *= np.minimum(1, (duration - t) / (duration * 0.12))
    return envelope * (np.sin(phase) + rng.uniform(0.02, 0.12) * np.sin(phase * 2.01))


def add_circular(samples, start, grain, amplitude):
    """Place an event; its tail continues at the beginning of the next loop."""
    end = min(len(grain), len(samples) - start)
    samples[start:start + end] += amplitude * grain[:end]
    samples[:len(grain) - end] += amplitude * grain[end:]


# Each bed band describes (low Hz, high Hz, spectral tilt, level).
# Sprays specify (events/s, low/high duration, low/high Hz, level).
# Bubbles specify (events/s, low/high frequency, low/high decay, level).
# Independent beds keep the flow present even between larger impacts.
PROFILES = {
    "trickle": (
        11.1, [(210, 1250, -0.1, 0.22), (1000, 6200, -0.35, 0.34), (4400, 12500, -0.2, 0.13)],
        (52, 0.008, 0.065, 1200, 11000, 0.64),
        (33, 540, 3100, 0.004, 0.018, 0.93),
    ),
    "running_water": (
        10.7, [(140, 1050, -0.2, 0.38), (650, 4800, -0.25, 0.45), (2800, 11500, -0.3, 0.24)],
        (145, 0.012, 0.080, 850, 9500, 0.50),
        (72, 300, 2200, 0.004, 0.019, 0.51),
    ),
    "torrent": (
        10.4, [(65, 480, -0.25, 0.61), (290, 2400, -0.1, 0.48), (1600, 9800, -0.3, 0.30)],
        (240, 0.018, 0.110, 450, 8500, 0.41),
        (90, 150, 1350, 0.006, 0.022, 0.25),
    ),
    "falling_water": (
        11.5, [(95, 650, -0.15, 0.46), (470, 3600, 0.0, 0.47), (2500, 12600, -0.2, 0.40)],
        (175, 0.016, 0.135, 600, 12000, 0.61),
        (76, 240, 2000, 0.005, 0.024, 0.44),
    ),
    "shower_jet": (
        9.8, [(240, 2100, 0.25, 0.25), (1300, 7400, 0.1, 0.55), (5500, 15500, -0.05, 0.49)],
        (310, 0.005, 0.040, 2000, 14500, 0.36),
        (35, 680, 3000, 0.003, 0.012, 0.14),
    ),
    "vibra": (
        10.9, [(95, 530, -0.05, 0.47), (400, 2800, -0.25, 0.40), (2100, 10000, -0.25, 0.18)],
        (100, 0.009, 0.058, 650, 8500, 0.37),
        (180, 180, 1550, 0.005, 0.028, 0.62),
    ),
}


def make_loop(rng, profile):
    seconds, bands, sprays, bubbles = profile
    length = round(seconds * RATE)
    samples = np.zeros(length)
    for low, high, tilt, level in bands:
        # Random eddy strengths on distinct time scales, with no shared oscillator.
        eddies = circular_noise(rng, length, 0.15, rng.uniform(3, 12))
        texture = circular_noise(rng, length, low, high, tilt)
        samples += level * texture * np.exp(0.19 * np.clip(eddies, -3, 3))

    rate, min_duration, max_duration, low, high, level = sprays
    for _ in range(rng.poisson(rate * seconds)):
        duration = rng.uniform(min_duration, max_duration)
        grain = spray(rng, duration, low * rng.uniform(0.75, 1.3), high * rng.uniform(0.8, 1.1))
        add_circular(samples, rng.integers(length), grain, level * rng.lognormal(-0.25, 0.4))

    rate, low, high, min_decay, max_decay, level = bubbles
    for _ in range(rng.poisson(rate * seconds)):
        frequency = np.exp(rng.uniform(np.log(low), np.log(high)))
        decay = rng.uniform(min_decay, max_decay)
        grain = bubble(rng, frequency, decay, rng.uniform(-0.12, 0.16))
        add_circular(samples, rng.integers(length), grain, level * rng.lognormal(-0.3, 0.45))

    samples -= samples.mean()
    # A smooth saturator catches coincident crests while retaining the small
    # fluctuations and matching the perceived playback level of all stems.
    samples = 0.76 * np.tanh(samples * TARGET_RMS / (0.76 * rms(samples)))
    return samples * TARGET_RMS / rms(samples)


def recorded_drips(path):
    """Independent.nu, Dripping Water Loop (CC0). See WATER-SOUNDS.txt."""
    assert hashlib.sha256(path.read_bytes()).hexdigest() == "247c0ef181c8ba8d190a6194f6ea02d9defb23b70194c52c7f9187b5b7b1cc61"
    info = Info()
    handle = lib.sf_open(str(path).encode(), 0x10, c.byref(info))
    assert handle and info.channels == 2 and info.samplerate == RATE
    try:
        raw = np.empty((info.frames, 2), np.float32)
        assert lib.sf_readf_float(handle, raw.ctypes.data_as(c.POINTER(c.c_float)), len(raw)) == len(raw)
    finally:
        lib.sf_close(handle)
    # Remove basement rumble; preserve the original pitch and splash transients.
    water = signal.sosfilt(signal.butter(2, 160, fs=RATE, btype="highpass", output="sos"), raw.mean(axis=1))
    for peak, duration, gain in [(5.56, .32, .61), (6.44, .26, .53), (9.56, .37, .64), (17.57, .31, .57)]:
        start = round((peak - .035) * RATE)
        drop = water[start:start + round(duration * RATE)].copy()
        drop[:882] *= np.linspace(0, 1, 882) ** 2
        drop[-4410:] *= np.linspace(1, 0, 4410) ** 2
        drop = np.tanh(drop * 2.8 / np.max(np.abs(drop)))
        yield drop * gain / np.max(np.abs(drop))


def preview_clip(samples, fade_seconds):
    clip = samples.copy()
    fade = round(fade_seconds * RATE)
    gain = np.sin(np.linspace(0, np.pi / 2, fade)) ** 2
    clip[:fade] *= gain
    clip[-fade:] *= gain[::-1]
    return clip


def verify(path, expected_length, loop):
    samples = read_ogg(path)
    assert len(samples) == expected_length and np.isfinite(samples).all()
    peak = float(np.max(np.abs(samples)))
    assert peak < 0.98, (path, peak)
    message = f"{path.stem:14s} {len(samples) / RATE:5.2f}s  RMS {rms(samples):.4f}  peak {peak:.4f}"
    if loop:
        windows = samples[:len(samples) // 4410 * 4410].reshape(-1, 4410)
        levels = np.sqrt(np.mean(windows ** 2, axis=1))
        assert 0.115 < rms(samples) < 0.125
        assert levels.min() > TARGET_RMS * 0.45
        # The decoded wrap must be no larger than an ordinary loud sample step.
        seam = abs(float(samples[0] - samples[-1]))
        step_limit = np.quantile(np.abs(np.diff(samples)), 0.995)
        assert seam < step_limit, (path, seam, step_limit)
        message += f"  quietest 100ms {levels.min():.4f}  seam {seam:.4f}"
    print(message)
    return samples


def field(archive,name):
    with tempfile.TemporaryDirectory() as d:
        path=Path(d)/'source.ogg'
        path.write_bytes(archive.read('stream-waterfall/'+name+'.ogg'))
        info=Info()
        handle=lib.sf_open(str(path).encode(),16,c.byref(info))
        assert handle and info.channels==2
        try:
            data=np.empty((info.frames,2),dtype=np.float32)
            assert lib.sf_readf_float(handle,data.ctypes.data_as(c.POINTER(c.c_float)),info.frames)==info.frames
        finally:
            lib.sf_close(handle)
    return signal.resample_poly(data.mean(axis=1), RATE, info.samplerate)


def mix_field(archive, name, synthetic):
    # Kurt's field recordings, see WATER-SOUNDS.txt. Use different takes
    # so the crossfade between two flows never comb-filters a shared bed.
    take, low, detail = {
        "trickle": ("stream1", 330, .38),
        "running_water": ("stream7", 110, .19),
        "torrent": ("loudstream", 60, .21),
        "falling_water": ("waterfall3", 55, .23),
        "shower_jet": ("waterfall2", 290, .48),
        "vibra": ("stream5", 120, .95),
    }[name]
    source = field(archive, take)
    source = signal.sosfilt(signal.butter(3, low, 'high', fs=RATE, output='sos'), source)
    n = len(synthetic)
    overlap = min(RATE, len(source) - n - RATE // 3)
    assert overlap > RATE // 8
    start = (len(source) - n - overlap) // 2
    bed = source[start:start + n].copy()
    angle = np.linspace(0, np.pi / 2, overlap)
    bed[:overlap] = bed[:overlap] * np.sin(angle) + source[start+n:start+n+overlap] * np.cos(angle)
    mix = bed / rms(bed) + detail * synthetic / rms(synthetic)
    mix = .8 * np.tanh(mix * TARGET_RMS / (.8 * rms(mix)))
    return mix * TARGET_RMS / rms(mix)


def demo(stems, drops):
    # Mirror the flume's equal-power mix at one location, then isolate each fixture.
    t = np.arange(10 * RATE) / RATE
    flow = np.interp(t, [0, 2, 4, 6, 8, 10], [.25, .25, 4, 4, 16, 16])
    power = np.sqrt(flow / 16)
    stream = np.zeros_like(t)
    for index, stem in enumerate(stems[:3]):
        stream += stem[:len(t)] * np.sqrt(np.maximum(0, 1 - abs(power * 2 - index)))
    stream *= (.054 + .36 * power) * 1.65
    parts = [preview_clip(stream, .15)]
    for stem in stems[3:]:
        parts.append(preview_clip(stem[:5*RATE] * .7, .15))
    for drop in drops:
        parts.extend([drop, np.zeros(RATE - len(drop))])
    samples = np.concatenate(parts).astype(np.float32)
    PREVIEW.parent.mkdir(exist_ok=True)
    write_mp3(PREVIEW, samples)
    write_mp3(PREVIEW.with_name("drips.mp3"), samples[25 * RATE:])


def write_mp3(path, samples):
    info = Info(0, RATE, 1, 0x230082, 0, 0)  # MPEG Layer III
    handle = lib.sf_open(str(path).encode(), 0x20, c.byref(info))
    assert handle
    try:
        assert lib.sf_writef_float(handle, samples.ctypes.data_as(c.POINTER(c.c_float)), len(samples)) == len(samples)
    finally:
        lib.sf_close(handle)


def main():
    ROOT.mkdir(parents=True, exist_ok=True)
    if sys.argv[1] == "--drips-only":
        stems = [read_ogg(ROOT / f"{name}.ogg") for name in PROFILES]
    else:
        path = Path(sys.argv[1])
        assert hashlib.sha256(path.read_bytes()).hexdigest() == "71d64573330b49de83e648ca86331d38f5b7147f75873708495e2fffb01f9ac3"
        archive = zipfile.ZipFile(path)
        stems = []
        for seed, (name, profile) in enumerate(PROFILES.items(), 3801):
            samples = mix_field(archive, name, make_loop(np.random.default_rng(seed), profile))
            path = ROOT / f"{name}.ogg"
            write_ogg(path, samples)
            decoded = verify(path, len(samples), loop=True)
            stems.append(decoded)
        archive.close()
    drips = []
    for number, samples in enumerate(recorded_drips(Path(sys.argv[2])), 1):
        path = ROOT / f"drip_{number}.ogg"
        write_ogg(path, samples)
        decoded = verify(path, len(samples), loop=False)
        drips.append(decoded)
    demo(stems, drips)


if __name__ == "__main__":
    main()
