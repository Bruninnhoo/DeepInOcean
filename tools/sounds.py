"""The sounds of the ship, made from nothing: no recordings, no licenses. Needs Blender, for its numpy and its OGG writer:

    blender -b --factory-startup --python tools/sounds.py -- src/main/resources/assets/ships/sounds

Loops are built on a circle, so that they have no seam. Everything is mono: only then the game can place it on the ship.
"""
import os
import sys

import aud
import numpy as np

RATE = 44100
OUT = sys.argv[sys.argv.index('--') + 1]
random = np.random.default_rng(26)


def noise(n, low, high, tilt=0.0):
    """Noise between two frequencies that goes round without a seam. tilt: how much it falls per octave, as a power."""
    f = np.fft.rfftfreq(n, 1 / RATE)
    g = 1 / (1 + (np.maximum(f, 1) / high) ** 6) / (1 + (low / np.maximum(f, 1)) ** 6)
    s = np.fft.irfft(g * np.maximum(f, 20) ** -tilt * np.exp(2j * np.pi * random.random(len(f))), n)
    return s / np.sqrt(np.mean(s ** 2))


def ring(n, freqs, decays, gains):
    t = np.arange(n) / RATE
    return np.minimum(1, t / 0.0015) * sum(g * np.sin(2 * np.pi * f * t + random.random() * 0.5) * np.exp(-t / d) for f, d, g in zip(freqs, decays, gains))


def add(track, at, what, gain=1.0):
    """Into a loop: what runs over its end comes in again at the start."""
    np.add.at(track, (int(at * RATE) + np.arange(len(what))) % len(track), what * gain)


def resonate(s, freqs, width, gains):
    """As if it sounded through a body of steel or wood."""
    n = len(s)
    f = np.fft.rfftfreq(n, 1 / RATE)
    g = sum(a / (1 + ((f - c) / (c * width)) ** 2) for c, a in zip(freqs, gains))
    return np.fft.irfft(np.fft.rfft(s) * g, n)


def ramp(n, points):
    """points: (seconds, value)"""
    return np.interp(np.arange(n) / RATE, [p[0] for p in points], [p[1] for p in points])


def save(name, s, peak, loop=False):
    s = s - np.mean(s)
    if not loop:
        edge = int(0.004 * RATE)
        s[:edge] *= np.linspace(0, 1, edge)
        s[-edge * 5:] *= np.linspace(1, 0, edge * 5)
    s = np.tanh(s / np.max(np.abs(s)) * 1.2)
    s = (s / np.max(np.abs(s)) * peak).astype(np.float32)
    path = os.path.join(OUT, name + '.ogg')
    aud.Sound.buffer(s.reshape(-1, 1), RATE).write(path, RATE, 1, aud.FORMAT_S16, aud.CONTAINER_OGG, aud.CODEC_VORBIS, 112000)
    print('SOUND %-14s %5.2f s' % (name, len(s) / RATE))


def stroke(hard=1.0):
    """One cylinder of an old, slow diesel: the thump, the breath and the tappet."""
    n = int(0.3 * RATE)
    t = np.arange(n) / RATE
    thump = ring(n, [47, 71, 112, 188], [0.09, 0.07, 0.045, 0.025], [1, 0.9, 0.6, 0.35])
    breath = noise(n, 90, 700, 0.6) * np.exp(-t / 0.035) * 0.35
    tappet = np.roll(np.minimum(1, t / 0.0008) * ring(n, [1450, 2300, 3700], [0.006, 0.004, 0.003], [0.1, 0.07, 0.04]), int(0.045 * RATE))
    tappet[:int(0.045 * RATE)] = 0
    return (thump + breath * np.minimum(1, t / 0.008)) * np.minimum(1, t / 0.003) * hard + tappet


BEAT = 1 / 7


def engine():
    n = 4 * RATE
    s = noise(n, 35, 260, 0.8) * 0.12 + noise(n, 900, 3000, 0.5) * 0.012
    for i in range(28):
        add(s, i * BEAT + random.normal(0, 0.0015), stroke([1, 0.82, 0.93, 0.74][i % 4]))
    save('engine', s, 0.7, True)


def engine_worn():
    """The same engine before it gives up: it skips, coughs and something is loose inside."""
    n = 4 * RATE
    s = noise(n, 35, 260, 0.8) * 0.14 + noise(n, 1200, 4500, 0.3) * 0.02
    for i in range(28):
        if i in (5, 6, 14, 21, 23):
            continue
        add(s, i * BEAT + random.normal(0, 0.009), stroke([1, 0.55, 0.95, 0.7][i % 4]))
    for at in (0.93, 2.15, 3.42):
        add(s, at, noise(int(0.2 * RATE), 150, 1800, 0.7) * np.minimum(1, np.arange(int(0.2 * RATE)) / RATE / 0.006) * np.exp(-np.arange(int(0.2 * RATE)) / RATE / 0.05), 1.1)
    for i in range(9):
        add(s, i * 4 / 9 + 0.05, ring(int(0.25 * RATE), [620, 987, 1630, 2710], [0.05, 0.04, 0.03, 0.015], [0.22, 0.2, 0.14, 0.08]), random.uniform(0.5, 1))
    save('engine_worn', s, 0.7, True)


def engine_start():
    n = int(2.6 * RATE)
    s = np.zeros(n + RATE)
    air = noise(n, 300, 5000, 0.4) * ramp(n, [(0, 0), (0.05, 1), (0.7, 0.5), (1.1, 0)]) * 0.18
    s[:n] += air
    at, gap = 0.12, 0.33
    while at < 2.2:
        add(s, at, stroke(random.uniform(0.7, 1.1)), 1 if at < 1.8 else (2.4 - at) / 0.6)
        at += gap
        gap = max(BEAT, gap * 0.86)
    save('engine_start', s[:n], 0.7)


def engine_stop():
    n = int(3 * RATE)
    s = np.zeros(n + RATE)
    at, gap = 0.0, BEAT
    while at < 2.0:
        add(s, at, stroke(random.uniform(0.6, 1.1)), 1 - at / 3)
        at += gap
        gap *= 1.2
    add(s, 0.05, ring(RATE, [310, 505, 830, 1370], [0.3, 0.22, 0.14, 0.08], [0.5, 0.45, 0.3, 0.2]))
    s[:n] += noise(n, 400, 6000, 0.3) * ramp(n, [(0, 0), (1.3, 0), (1.5, 0.22), (2.3, 0.08), (3, 0)])
    save('engine_stop', s[:n], 0.75)


def alarm():
    """An old klaxon: a buzzer behind a plate, twice."""
    n = int(1.15 * RATE)
    t = np.arange(n) / RATE
    s = np.zeros(n)
    for start, pitch in ((0.0, 415), (0.55, 330)):
        on = ramp(n, [(0, 0), (start, 0), (start + 0.03, 1), (start + 0.42, 1), (start + 0.5, 0)]) if start else ramp(n, [(0, 0), (0.03, 1), (0.42, 1), (0.5, 0)])
        phase = 2 * np.pi * np.cumsum(pitch * (1 + 0.012 * np.sin(2 * np.pi * 31 * t))) / RATE
        s += np.tanh(3 * np.sin(phase) + np.sin(phase * 0.5)) * on
    save('alarm', resonate(s, [420, 830, 1650, 2500], 0.35, [1, 0.8, 0.7, 0.3]), 0.6)


def creak(name, seconds, start, end, body, dark):
    """Steel or wood that sticks and slips: a train of small clicks, faster and slower, through the body of the ship."""
    n = int(seconds * RATE)
    s = np.zeros(n)
    speed = ramp(n, [(0, start), (seconds * 0.35, end), (seconds * 0.7, start * 1.2), (seconds, end * 0.7)])
    phase = np.cumsum(speed * (1 + 0.05 * noise(n, 1, 9))) / RATE
    slips = np.flatnonzero(np.diff(np.floor(phase)) > 0)
    s[slips] = random.uniform(0.5, 1, len(slips))
    s = resonate(s, body, 0.03, [1, 0.8, 0.6, 0.4][:len(body)]) + resonate(s, body, 0.25, [0.25] * len(body))
    f = np.fft.rfftfreq(n, 1 / RATE)
    s = np.fft.irfft(np.fft.rfft(s) / (1 + (f / dark) ** 2), n)
    save(name, s * ramp(n, [(0, 0), (seconds * 0.2, 1), (seconds * 0.6, 0.7), (seconds, 0)]), 0.6)


def slap(name, seconds, boom):
    """Water against the plates."""
    n = int(seconds * RATE)
    t = np.arange(n) / RATE
    low = ring(n, [boom, boom * 1.62, boom * 2.4], [0.16, 0.1, 0.06], [1, 0.6, 0.35])
    wash = noise(n, 250, 5000, 0.7) * ramp(n, [(0, 0), (0.02, 1), (0.15, 0.6), (seconds, 0)]) ** 1.5
    save(name, low + wash * 0.45 + noise(n, 60, 300, 0.5) * np.exp(-t / 0.2) * 0.4, 0.65)


def sea():
    """Out in the open: waves that come and go, and foam."""
    n = 12 * RATE
    t = np.arange(n) / n * 2 * np.pi
    s = noise(n, 60, 500, 0.8) * (0.55 + 0.2 * np.sin(2 * t) + 0.15 * np.sin(5 * t + 1))
    s += noise(n, 500, 6500, 0.75) * np.maximum(0, 0.3 + 0.2 * np.sin(2 * t - 0.5) + 0.18 * np.sin(3 * t + 2) + 0.12 * np.sin(7 * t)) ** 1.3 * 0.8
    save('sea', s, 0.55, True)


def sea_below():
    """The same through the plates: dull, with gurgles along the hull."""
    n = 10 * RATE
    t = np.arange(n) / n * 2 * np.pi
    s = noise(n, 30, 170, 0.7) * (0.7 + 0.25 * np.sin(2 * t) + 0.15 * np.sin(3 * t + 1))
    for _ in range(26):
        m = int(random.uniform(0.08, 0.2) * RATE)
        f = np.linspace(random.uniform(150, 320), random.uniform(330, 560), m)
        add(s, random.uniform(0, 10), np.sin(2 * np.pi * np.cumsum(f) / RATE) * np.hanning(m), random.uniform(0.15, 0.5))
    save('sea_below', s, 0.55, True)


def wave_coming():
    """The 3.5 seconds to grab hold of something: a roar that grows, and the ship that moans before it."""
    n = int(3.7 * RATE)
    t = np.arange(n) / RATE
    grow = ramp(n, [(0, 0), (0.4, 0.12), (2, 0.35), (3.4, 1), (3.7, 0)])
    s = noise(n, 35, 200, 0.6) * grow + noise(n, 200, 4000, 0.7) * grow ** 2 * 0.8
    moan = sum(np.sin(2 * np.pi * np.cumsum(f * ramp(n, [(0, 0.86), (0.6, 1), (2, 0.97), (3.7, 0.8)])) / RATE + k) / (k + 1) for k, f in enumerate((98, 147.5, 197, 296)))
    s += moan * ramp(n, [(0, 0), (0.25, 0.9), (1.4, 0.8), (2.6, 0)]) * (1 + 0.25 * np.sin(2 * np.pi * 5.3 * t))
    save('wave_coming', s, 0.8)


def wave_hit():
    n = int(3.6 * RATE)
    t = np.arange(n) / RATE
    s = ring(n, [34, 52, 83, 131], [0.55, 0.4, 0.25, 0.12], [1.3, 1, 0.8, 0.5])
    s += noise(n, 40, 350, 0.6) * np.exp(-t / 0.5) * 0.8
    s += noise(n, 350, 8000, 0.65) * ramp(n, [(0, 0), (0.04, 1), (0.5, 0.75), (1.5, 0.32), (3.6, 0)]) * 0.9
    add(s, 0.06, ring(int(1.5 * RATE), [173, 271, 433, 702], [0.5, 0.4, 0.25, 0.15], [0.3, 0.25, 0.2, 0.1]))
    save('wave_hit', s, 0.9)


def throat(n, pitch, formants, width, rough=0.3):
    """A voice: a buzz at that pitch (an array), through a mouth."""
    phase = np.cumsum(pitch * (1 + rough * 0.12 * noise(n, 8, 45))) / RATE
    buzz = 2 * (phase % 1) - 1 + rough * noise(n, 300, 5000, 0.3)
    return resonate(buzz, formants, width, [1, 0.7, 0.45, 0.3][:len(formants)])


def gurgle():
    """Somebody breathes with water in the lungs."""
    n = int(1.7 * RATE)
    s = throat(n, ramp(n, [(0, 78), (0.6, 92), (1.7, 58)]), [330, 720, 1900], 0.25, 0.8) * ramp(n, [(0, 0), (0.25, 1), (1.1, 0.7), (1.7, 0)])
    for _ in range(38):
        m = int(random.uniform(0.02, 0.07) * RATE)
        f = np.linspace(random.uniform(180, 420), random.uniform(500, 1100), m)
        add(s, random.uniform(0.05, 1.5), np.sin(2 * np.pi * np.cumsum(f) / RATE) * np.hanning(m), random.uniform(0.2, 0.7) * np.max(np.abs(s)))
    save('gurgle', s, 0.7)


def shriek():
    n = int(1.9 * RATE)
    up = ramp(n, [(0, 240), (0.12, 620), (0.7, 700), (1.4, 430), (1.9, 190)])
    s = throat(n, up, [900, 1700, 2900, 4100], 0.22, 1.2) + 0.6 * throat(n, up * 1.06, [1100, 2300], 0.2, 1.2)
    s *= ramp(n, [(0, 0), (0.06, 1), (0.9, 0.85), (1.9, 0)]) * (1 + 0.35 * noise(n, 18, 60))
    save('shriek', s, 0.85)


def scratch():
    """Claws over steel."""
    n = int(1.6 * RATE)
    s = np.zeros(n)
    for at in (0.05, 0.42, 0.7, 1.12):
        m = int(random.uniform(0.2, 0.32) * RATE)
        grains = (noise(m, 60, 220) > 0.6) * 0.8 + 0.2
        add(s, at, resonate(noise(m, 700, 9000, 0.2) * grains, [1250, 2380, 3900], 0.05, [1, 0.8, 0.6]) * np.hanning(m), random.uniform(0.6, 1))
    add(s, 0.05, ring(int(1.2 * RATE), [141, 233, 371], [0.3, 0.2, 0.12], [0.02, 0.02, 0.01]))
    save('scratch', s, 0.7)


def hiss():
    n = int(1.1 * RATE)
    s = noise(n, 1800, 9000, 0.3) * ramp(n, [(0, 0), (0.05, 1), (0.5, 0.6), (1.1, 0)]) * (1 + 0.5 * noise(n, 20, 70))
    s += 0.6 * throat(n, ramp(n, [(0, 130), (0.2, 180), (1.1, 70)]), [600, 1400, 2600], 0.3, 1.4) * ramp(n, [(0, 0), (0.04, 1), (1.1, 0)])
    save('hiss', s, 0.75)


def call():
    """Something very big, far below: more felt than heard."""
    n = int(6 * RATE)
    slide = ramp(n, [(0, 0.8), (1.2, 1), (3, 1.12), (4.4, 0.82), (6, 0.6)])
    s = sum(np.sin(2 * np.pi * np.cumsum(f * slide * (1 + 0.004 * noise(n, 1, 6))) / RATE) * g for f, g in ((41, 1), (82.6, 0.9), (124, 0.5), (167, 0.35), (251, 0.18)))
    s *= ramp(n, [(0, 0), (0.9, 1), (3.4, 0.9), (6, 0)]) * (1 + 0.2 * noise(n, 5, 13))
    s += noise(n, 35, 260, 0.5) * ramp(n, [(0, 0), (1.5, 0.35), (6, 0)])
    # The deep sends it back
    late = np.roll(s, int(0.7 * RATE)) * 0.4
    late[:int(0.7 * RATE)] = 0
    save('call', s + late, 0.9)


def knock():
    """Somebody knocks on a pipe, somewhere in the ship: three times, and not quite like a pipe would by itself."""
    n = int(2.4 * RATE)
    s = np.zeros(n)
    for at, hard in ((0.05, 1), (0.5, 0.8), (0.82, 1)):
        add(s, at, ring(int(1.2 * RATE), [196, 417, 823, 1370, 2210], [0.4, 0.3, 0.16, 0.08, 0.04], [1, 0.8, 0.5, 0.3, 0.15]), hard)
        m = int(0.03 * RATE)
        add(s, at, noise(m, 300, 3000, 0.4) * np.exp(-np.arange(m) / RATE / 0.006), 0.5 * hard)
    late = np.roll(s, int(0.16 * RATE)) * 0.3
    save('knock', (s + late) * ramp(n, [(0, 1), (1.6, 1), (2.4, 0)]), 0.8)


def clicks():
    """A dry throat, wide open, that taps out where everybody is."""
    n = int(1.5 * RATE)
    s = np.zeros(n)
    at = 0.03
    while at < 1.3:
        m = int(0.045 * RATE)
        burst = resonate(noise(m, 250, 6000, 0.3) * np.exp(-np.arange(m) / RATE / 0.007), [510, 1240, 2650], 0.2, [1, 0.8, 0.5])
        add(s, at, burst / np.max(np.abs(burst)), random.uniform(0.6, 1))
        at += 0.03 + 0.05 * abs(np.sin(at * 3.1)) + random.uniform(0, 0.012)
    breath = noise(n, 200, 1800, 0.6) * ramp(n, [(0, 0), (0.5, 0.05), (1.5, 0)])
    save('clicks', s + breath, 0.8)


def whisper(name, long, syllables):
    """Somebody close to the ear, without a voice; and somebody else says the same a little later. No words that one knows."""
    n = int(long * RATE)
    s = np.zeros(n)
    vowels = ([730, 1090, 2440], [530, 1840, 2480], [300, 870, 2240], [570, 840, 2410], [270, 2290, 3010])
    for who, late, gain in ((1.0, 0.0, 1.0), (1.17, 0.13, 0.55), (0.86, 0.31, 0.45)):
        at = 0.06 + late
        for k in range(syllables):
            m = int(random.uniform(0.13, 0.27) * RATE)
            if at + m / RATE > long - 0.05:
                break
            v = [f * who for f in vowels[(k * 3 + syllables) % 5]]
            breath = resonate(noise(m, 250, 7000, 0.2), v, 0.13, [1, 0.8, 0.55]) * np.sin(np.pi * np.arange(m) / m) ** 1.4
            add(s, at, breath / np.max(np.abs(breath)), gain * random.uniform(0.6, 1))
            if k % 2:
                h = int(0.09 * RATE)
                add(s, at + m / RATE * 0.8, noise(h, 4200, 9500) * np.hanning(h), 0.13 * gain)
            at += m / RATE * 0.85 + (0.12 if k % 4 == 3 else 0.01)
    save(name, s, 0.75)


def zap():
    """A shock: a hard crack, and then the hum of the mains, torn to pieces."""
    n = int(0.75 * RATE)
    t = np.arange(n) / RATE
    hum = np.sign(np.sin(2 * np.pi * 120 * t)) * 0.4 + np.sin(2 * np.pi * 60 * t) * 0.4
    torn = np.repeat((np.random.default_rng(5).random(n // 220 + 1) > 0.35).astype(float), 220)[:n]
    s = (hum + noise(n, 1500, 9000) * 1.2) * torn * ramp(n, [(0, 0.9), (0.4, 0.5), (0.75, 0)])
    m = int(0.05 * RATE)
    add(s, 0, noise(m, 200, 11000, 0.2) * np.exp(-np.arange(m) / RATE / 0.012), 2)
    save('zap', s, 0.8)


def whistle():
    """The lookout's whistle: two short blasts, with a pea that rattles in it."""
    n = int(0.85 * RATE)
    t = np.arange(n) / RATE
    pea = np.sin(2 * np.pi * 38 * t)
    s = np.sin(2 * np.pi * np.cumsum(2350 + 130 * pea) / RATE) + 0.3 * np.sin(2 * np.pi * np.cumsum(4700 + 260 * pea) / RATE) + noise(n, 1800, 7000) * 0.25
    save('whistle', s * (0.7 + 0.3 * pea) * ramp(n, [(0, 0), (0.02, 1), (0.2, 0.9), (0.24, 0), (0.32, 0), (0.34, 1), (0.72, 0.9), (0.85, 0)]), 0.7)


def breath():
    """In through an old valve that sticks, and out again under water."""
    n = int(3.1 * RATE)
    s = resonate(noise(n, 250, 5000, 0.4), [410, 980, 2250], 0.16, [1, 0.8, 0.4]) * ramp(n, [(0, 0), (0.12, 0.5), (0.9, 1), (1.15, 0.15), (1.2, 0), (3.1, 0)]) * (1 + 0.45 * noise(n, 22, 60))
    add(s, 1.17, ring(int(0.25 * RATE), [870, 1730, 2610], [0.03, 0.02, 0.015], [1, 0.6, 0.4]), 0.8 * np.max(np.abs(s)))
    s += 0.7 * resonate(noise(n, 120, 1200, 0.6), [210, 520], 0.3, [1, 0.6]) * ramp(n, [(0, 0), (1.4, 0), (1.6, 1), (2.6, 0.5), (3.1, 0)])
    top = np.max(np.abs(s))
    for _ in range(46):
        m = int(random.uniform(0.02, 0.08) * RATE)
        f = np.linspace(random.uniform(120, 300), random.uniform(380, 800), m)
        add(s, random.uniform(1.45, 2.85), np.sin(2 * np.pi * np.cumsum(f) / RATE) * np.hanning(m), random.uniform(0.2, 0.6) * top)
    save('breath', s, 0.75)


os.makedirs(OUT, exist_ok=True)
engine()
engine_worn()
engine_start()
engine_stop()
alarm()
creak('creak1', 1.1, 28, 55, [390, 720, 1180], 1500)
creak('creak2', 0.8, 45, 85, [520, 910, 1490], 1800)
creak('creak3', 1.5, 22, 38, [310, 560, 1020], 1200)
creak('groan1', 2.6, 13, 21, [92, 171, 264, 415], 420)
creak('groan2', 3.2, 17, 11, [74, 139, 221, 350], 380)
slap('slap1', 0.9, 74)
slap('slap2', 1.2, 61)
slap('slap3', 1.0, 88)
sea()
sea_below()
wave_coming()
wave_hit()
gurgle()
shriek()
scratch()
hiss()
call()
knock()
clicks()
whisper('whisper1', 2.4, 10)
whisper('whisper2', 3.0, 13)
zap()
whistle()
breath()
