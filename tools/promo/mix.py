import json, numpy as np, soundfile as sf
from math import gcd
from scipy.signal import resample_poly, butter, lfilter
SR = 48000; DUR = 29.2; N = int(SR * DUR)
rng = np.random.default_rng(7)
tl = json.load(open("timeline.json")); cues = tl["cues"]; cuts = tl["cuts"]; lines = json.load(open("lines.json"))
BPM = 96; beat = 60 / BPM; s16 = beat / 4

def env(n, a, d):
    t = np.arange(n) / SR; e = np.exp(-t / d); k = int(a * SR)
    if k: e[:k] *= np.linspace(0, 1, k)
    return e
def add(buf, sig, t):
    i = int(t * SR)
    if i >= len(buf): return
    j = min(len(buf), i + len(sig)); buf[i:j] += sig[: j - i]
def hp(x, f): b, a = butter(2, f / (SR / 2), "high"); return lfilter(b, a, x)
def lp(x, f): b, a = butter(2, f / (SR / 2), "low"); return lfilter(b, a, x)

def kick():
    n = int(.35 * SR); t = np.arange(n) / SR
    f = 45 + 90 * np.exp(-t / .045); ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * env(n, .002, .12) * 0.9
def clap():
    n = int(.25 * SR); x = hp(rng.standard_normal(n), 900) * env(n, .001, .06)
    return lp(x, 6000) * 0.35
def hat(o=False):
    n = int((.12 if o else .05) * SR); return hp(rng.standard_normal(n), 7000) * env(n, .001, .03 if o else .012) * 0.18
def pluck(freq, dur=.5, amp=.22):
    n = int(dur * SR); p = int(SR / freq); buf = rng.uniform(-1, 1, p); out = np.zeros(n)
    for i in range(n):
        out[i] = buf[i % p]; buf[i % p] = 0.5 * (buf[i % p] + buf[(i + 1) % p]) * 0.996
    return out * amp
def bass(freq, dur):
    n = int(dur * SR); t = np.arange(n) / SR
    s = np.sin(2 * np.pi * freq * t) + 0.3 * np.sin(4 * np.pi * freq * t)
    return lp(s, 700) * env(n, .005, dur * .6) * 0.32
def dhak():
    n = int(.4 * SR); t = np.arange(n) / SR
    f = 95 + 60 * np.exp(-t / .03); s = np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, .001, .14)
    s += lp(rng.standard_normal(n), 2500) * env(n, .001, .03) * .5
    return s * .55
def pop(f0=600):
    n = int(.09 * SR); t = np.arange(n) / SR
    return np.sin(2 * np.pi * np.cumsum(f0 + 1400 * t / .09) / SR) * env(n, .002, .025) * .25
def whoosh():
    n = int(.35 * SR); x = rng.standard_normal(n); e = np.sin(np.linspace(0, np.pi, n)) ** 2
    out = np.zeros(n); seg = n // 8
    for k in range(8):
        f = 600 + k * 700; out[k*seg:(k+1)*seg] = lp(hp(x, 300), f)[k*seg:(k+1)*seg]
    return out * e * .22
def chime():
    n = int(1.2 * SR); t = np.arange(n) / SR
    return sum(np.sin(2*np.pi*f*t) * a for f, a in [(1046.5, .5), (1568, .3), (2093, .2)]) * env(n, .005, .35) * .25


def knock():
    n = int(.3 * SR); t = np.arange(n) / SR
    s = np.sin(2*np.pi*np.cumsum(180 + 120*np.exp(-t/.01))/SR) * env(n, .001, .05)
    s += lp(rng.standard_normal(n), 1800) * env(n, .001, .02) * .8
    return s * .9
music = np.zeros(N)
# Am - F - C - G, hip-hop swing
chords = [(220.0, [220.0, 261.63, 329.63]), (174.61, [174.61, 220.0, 261.63]), (261.63, [261.63, 329.63, 392.0]), (196.0, [196.0, 246.94, 293.66])]
t = 0.0; bar = 0; end_music = 28.6
while t < end_music:
    root, tri = chords[bar % 4]
    for b in range(4):
        tb = t + b * beat
        if tb >= end_music: break
        quiet = tb < 0.0
        add(music, kick(), tb)
        if b == 2: add(music, kick()*.7, tb + s16*2)
        if b in (1, 3): add(music, clap(), tb)
        for e in range(2):
            add(music, hat(e == 1), tb + e * beat / 2 + (0.03 if e else 0))
        add(music, bass(root / 2, beat * .9), tb)
        if b % 2 == 0: add(music, pluck(tri[(b//2 + bar) % 3] * 2, .6, .18), tb)
    t += 4 * beat; bar += 1
fi = int(.1 * SR); music[:fi] *= np.linspace(0, 1, fi)
fo0 = int(27.8 * SR); fo1 = int(29.1 * SR); music[fo0:fo1] *= np.linspace(1, 0, fo1 - fo0); music[fo1:] = 0

voice = np.zeros(N)
for k, t0 in cues.items():
    y, sr = sf.read(f"line_{k}.wav")
    g = gcd(SR, sr); y = resample_poly(y, SR // g, sr // g)
    add(voice, y / (np.max(np.abs(y)) + 1e-9) * 0.85, t0)

sfx = np.zeros(N)
for c in cuts: add(sfx, whoosh(), c - 0.05)
for th in (0.75, 1.25, cues["verdict"] + 3.3): add(sfx, knock(), th)
for tp in [0.1, 0.19, 0.28, cues["priya"] - 0.3, cues["rahul"] - 0.3, 20.95, 21.2, 21.45, 25.4]: add(sfx, pop(), tp)
for i in range(4): add(sfx, pop(500 + i*120)*.6, 16.0 + 0.35*i)
for i in range(12): add(sfx, pop(700 + i * 60) * .5, 23.55 + i * 0.06)
add(sfx, chime(), cues["verdict"] + 3.3); add(sfx, chime(), 25.95)

act = np.convolve(np.abs(voice), np.ones(2400) / 2400, "same")
duck = np.where(act > 0.01, 0.35, 1.0); k = int(.08 * SR); duck = np.convolve(duck, np.ones(k) / k, "same")
mixd = music * 0.5 * duck + voice + sfx * 0.8
mixd = mixd / np.max(np.abs(mixd)) * 0.95
sf.write("mix.wav", np.stack([mixd, mixd], 1).astype(np.float32), SR)
print("ok")
