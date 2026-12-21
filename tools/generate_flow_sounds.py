"""Synthesize two original mono water textures, filtered turbulence plus short broadband splashes."""
import ctypes as c
import math
from pathlib import Path
import random

root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/create_hot_springs/sounds'
root.mkdir(exist_ok=True)
lib = c.CDLL('libsndfile.so.1')
lib.sf_open.restype = c.c_void_p
lib.sf_writef_float.restype = c.c_longlong
rate = 32000
count = rate * 3

class Info(c.Structure):
    _fields_ = [('frames', c.c_longlong)] + [(k, c.c_int) for k in ('samplerate','channels','format','sections','seekable')]

def make(name, fall):
    rng = random.Random(835 + int(fall))
    data = [0.] * count
    low = mid = high = 0
    for n in range(count):
        v = rng.gauss(0, 1)
        low += .035 * (v - low)
        mid += .18 * (v - mid)
        high += .64 * (v - high)
        # No common amplitude oscillator or pitch sweeps. Independent, band-limited
        # eddies keep the stream moving without periodic beating between voices.
        data[n] = (mid - low) * .46 + (high - mid) * (.19 if fall else .12) + low * (.95 if fall else .20)
    for _ in range(720 if fall else 480):
        start = rng.randrange(count)
        duration = rng.randrange(110, 910)
        amp = rng.uniform(.06, .29) * (.58 if fall else 1)
        fast = slow = 0.
        cutoff = rng.uniform(.32, .85)
        for k in range(min(count - start, duration)):
            noise = rng.gauss(0, 1)
            fast += cutoff * (noise - fast)
            slow += .14 * (noise - slow)
            data[start+k] += amp * (fast - slow) * math.sin(math.pi * k / duration) ** 2
    peak = max(map(abs, data))
    buf = (c.c_float*count)(*(v * .82 / peak * min(1,n/4800,(count-n)/11000) for n,v in enumerate(data)))
    info = Info(0, rate, 1, 0x200060, 0, 0)
    handle = c.c_void_p(lib.sf_open(str(root / (name + '.ogg')).encode(), 0x20, c.byref(info)))
    assert handle and lib.sf_writef_float(handle, buf, count) == count
    assert lib.sf_close(handle) == 0

make('running_water', False)
make('falling_water', True)
