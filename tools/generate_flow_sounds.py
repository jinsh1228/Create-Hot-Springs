"""Synthesize two original mono water textures, filtered turbulence plus damped air bubbles."""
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
        t = n / rate
        wash = 1 + .08 * math.sin(13*t) + .06 * math.sin(22*t)
        data[n] = wash * ((mid - low) * .46 + (high - mid) * (.18 if fall else .09) + low * (1.6 if fall else .25))
    for _ in range(1100 if fall else 560):
        start = rng.randrange(count)
        hz = math.exp(rng.uniform(math.log(350), math.log(4300)))
        decay = rng.uniform(.003, .019)
        amp = rng.uniform(.04, .24) * (.57 if fall else 1)
        for k in range(min(count - start, int(5*decay*rate))):
            t = k / rate
            data[start+k] += amp * math.sin(2*math.pi*hz*t*(1+2*t)) * math.exp(-t/decay)
    peak = max(map(abs, data))
    buf = (c.c_float*count)(*(v * .82 / peak * min(1,n/4800,(count-n)/11000) for n,v in enumerate(data)))
    info = Info(0, rate, 1, 0x200060, 0, 0)
    handle = c.c_void_p(lib.sf_open(str(root / (name + '.ogg')).encode(), 0x20, c.byref(info)))
    assert handle and lib.sf_writef_float(handle, buf, count) == count
    assert lib.sf_close(handle) == 0

make('running_water', False)
make('falling_water', True)
