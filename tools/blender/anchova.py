"""Seu Anchova: a fish on two boots, bent by the years, in a jersey and an apron, with a lamp of his own over his forehead.

Cut here, moved by AnchovaBody.java. His skin is painted by tools/AnchovaTexture.java, which gives the rectangles below.

In this file everything is in the measures of the game, as AnchovaBody has them: feet at 0, y up, looking along +z. The call g() turns that into what
Blender shows, which is the same man standing up and looking at you.
"""

import math

from shapes import Bone, Region, boxy, curve, write
from mathutils import Vector

# Where things are in the picture
SHIRT = Region(0, 0, 1, 0.4)
FACE = Region(0, 0.4, 1, 0.4)
IRIS = Region(0, 0.8, 0.2, 0.2)


def swatch(i):
    return Region(0.2 + i * 0.08, 0.8, 0.08, 0.2)


SKIN, SLEEVE, WHISKER, LIP, THROAT, TOOTH, HAT, RUBBER, GLOW, WEB = (swatch(i) for i in range(10))
CUFF = Region(0.28, 0.8, 0.08, 0.0667)

# What he is built around
NECK = (0, 1.3, 0)
SKULL = Vector((0, 1.76, 0.1))
WIDE, HIGH, LOW, FRONT, BACK = 0.4, 0.33, 0.3, 0.88, 0.44
CORNER = math.pi / 2
SHOULDER = 0.5, 1.12, 0.03
UPPER_ARM, FOREARM = 0.42, 0.4
EYE = 0.125


def g(x, y, z):
    """From the measures of the game to what Blender holds."""
    return (x, -z, y)


def box(bone, at, half, region, mat="skin"):
    """A box given in the measures of the game: where its middle is, and half of it across, up and ahead."""
    bone.box(g(*at), (half[0], half[2], half[1]), region, mat=mat)


# ---- his head ----


def socket(a, t):
    """How deep the skin goes in around an eye, and how far the brow stands out over it."""
    deep = 0
    for s in (-1, 1):
        near = ((abs(a) - 0.86) / 0.34) ** 2 + ((t - 0.5) / 0.4) ** 2
        deep = max(deep, math.exp(-near))
    brow = math.exp(-(((abs(a) - 0.9) / 0.4) ** 2 + ((t - 1.0) / 0.26) ** 2))
    gill = math.exp(-(((abs(a) - 2.25) / 0.2) ** 2 + (t / 1.1) ** 2))
    return 1 - 0.17 * deep + 0.1 * brow + 0.05 * gill


def skull(a, t):
    """A point of his head. a: 0 is straight ahead, around him; t: up from the middle, to pi/2 at the crown.

    A long snout that falls away in front, a flat forehead, a heavy brow over each eye and the gill plates swelling at the back.
    """
    c = max(0, math.cos(t)) ** 0.8
    z = math.cos(a)
    ahead = max(0, z)
    # The snout is narrow and low; the back of the head is tall and wide
    narrow = 1 - 0.38 * ahead * ahead
    tall = HIGH * (1 - 0.5 * ahead * ahead) if t > 0 else LOW * (1 - 0.22 * ahead)
    y = boxy(math.sin(t)) * tall - 0.1 * ahead * ahead * ahead
    r = socket(a, t)
    long = FRONT if z > 0 else BACK
    return SKULL + Vector((WIDE * c * boxy(math.sin(a)) * narrow * r, y * r, boxy(z) * c * long * (1 if z > 0 else r)))


def lip(a):
    """Where his mouth is: he cannot help smiling."""
    s = min(1, abs(a) / CORNER)
    return -0.22 + 0.3 * s * s


def face_uv(a, t):
    return (a / (2 * math.pi) + 0.5, 0.5 - t / math.pi)


def head_shell(head, jaw):
    """The skin of the head, over the mouth and under it, up to the lips."""
    across, up, down = 16, 4, 3
    for low in (False, True):
        bone = jaw if low else head
        rows = down if low else up
        for j in range(rows):
            for i in range(across):
                corners, uvs = [], []
                for k in range(4):
                    a = 2 * math.pi * (i + (1 if k in (1, 2) else 0)) / across - math.pi
                    s = (j + (1 if k > 1 else 0)) / rows
                    start = lip(a)
                    t = start + s * ((-1 if low else 1) * math.pi / 2 - start)
                    corners.append(g(*skull(a, t)))
                    uvs.append(FACE.at(*face_uv(a, t)))
                bone.face(corners, uvs, "skin", g(*SKULL))
        # The lips, and the dark behind them
        back = SKULL + Vector((0, -0.17 if low else 0, 0.05))
        for i in range(6):
            a = CORNER * (i / 3 - 1)
            b = CORNER * ((i + 1) / 3 - 1)
            corners, uvs = [], []
            for k in range(4):
                c = b if k in (1, 2) else a
                at = skull(c, lip(c))
                corners.append(g(*(at.lerp(back, 0.92) if k > 1 else at.lerp(SKULL, 0.02))))
                uvs.append(THROAT.at(1 if k in (1, 2) else 0, 1 if k > 1 else 0))
            bone.face(corners, uvs, "skin", g(*(SKULL + Vector((0, -3 if low else 3, 0)))))
            off = -0.04 if low else 0.04
            p, q = skull(a, lip(a) + off), skull(b, lip(b) + off)
            bone.tube(lambda s, p=p, q=q: g(*p.lerp(q, s)),
                      lambda s, a=a, b=b: 0.026 * (0.35 + 0.65 * math.sqrt(max(0, 1 - ((a + (b - a) * s) / CORNER) ** 2))),
                      LIP, steps=1, sides=4)
    # The teeth he is a little ashamed of, each one in the lower jaw
    for a in (-1.05, -0.55, 0.2, 0.84):
        foot = skull(a, lip(a) - 0.03).lerp(SKULL, 0.03)
        tip = skull(a, lip(a) + 0.13 + 0.05 * math.sin(a * 9)).lerp(SKULL, 0.07)
        jaw.tube(lambda s, foot=foot, tip=tip: g(*foot.lerp(tip, s)), lambda s: 0.03 * (1.04 - s), TOOTH, steps=1, sides=4)
    # His tongue
    box(jaw, SKULL + Vector((0, -0.14, 0.28)), (0.12, 0.03, 0.17), LIP)
    # Down there it is dark
    head.ball(g(*(SKULL + Vector((0, 0, -0.06)))), (0.3, 0.2, 0.22), THROAT, 6, 8, hard=0.8)
    # Holes for a nose
    for s in (-1, 1):
        box(head, skull(s * 0.12, 0.3), (0.024, 0.02, 0.018), THROAT)
    # An old sailor's moustache, two strands to a side
    for s in (-1, 1):
        for i in range(2):
            start = skull(s * (0.2 + i * 0.16), 0.02).lerp(SKULL, 0.03)
            way = [start,
                   start + Vector((s * 0.15, -i * 0.03, 0.05)),
                   start + Vector((s * (0.27 - i * 0.06), -0.13 - i * 0.05, 0.03)),
                   start + Vector((s * (0.31 - i * 0.1), -0.26 - i * 0.03, 0.01))]
            head.tube(lambda t, way=way: g(*curve(way, t)), lambda t: 0.032 - 0.017 * t, WHISKER, steps=4, sides=4)


def eye_at(s):
    """Where the middle of an eye is: in its hollow, high on the side of his head."""
    return skull(s * 0.88, 0.52) + Vector((-s * 0.055, 0.015, -0.02))


def eye(head, lid, s):
    """An eyeball that sits in the hollow, with the look painted on the front of it, and a lid of skin that comes down over it."""
    c = eye_at(s)
    ahead = Vector((s * 0.52, 0.25, 0.82)).normalized()
    right = Vector((0, 1, 0)).cross(ahead).normalized()
    up = ahead.cross(right)
    rows, cols = 4, 10
    for j in range(rows):
        for i in range(cols):
            corners, uvs = [], []
            for k in range(4):
                t = 1.45 * (j + (1 if k > 1 else 0)) / rows
                a = 2 * math.pi * (i + (1 if k in (1, 2) else 0)) / cols
                corners.append(g(*(c + ahead * (math.cos(t) * EYE) + right * (math.sin(t) * math.cos(a) * EYE) + up * (math.sin(t) * math.sin(a) * EYE))))
                k2 = t / 1.45
                uvs.append(IRIS.at(0.5 + 0.49 * k2 * math.cos(a), 0.5 - 0.49 * k2 * math.sin(a)))
            head.face(corners, uvs, "skin", g(*c))
    # What is left of the ball, behind what can be seen of it
    head.ball(g(*c), (EYE * 0.9, EYE * 0.9, EYE * 0.9), SKIN, 4, 8)
    # The lid: a shell a little wider than the ball, over its top half
    r = EYE + 0.022
    for j in range(3):
        for i in range(cols):
            corners, uvs = [], []
            for k in range(4):
                t = 1.62 * (j + (1 if k > 1 else 0)) / 3
                a = math.pi * (i + (1 if k in (1, 2) else 0)) / cols
                corners.append(g(*(c + ahead * (math.cos(t) * r) + right * (math.sin(t) * math.cos(a) * r) + up * (math.sin(t) * math.sin(a) * r))))
                uvs.append(SKIN.at(i / cols, t / 1.62))
            lid.face(corners, uvs, "skin", g(*c))


def ear(bone, s):
    """A fin at the side of his head, held up by its spines."""
    n = 6
    root = skull(s * 1.76, -0.02).lerp(SKULL, 0.06)
    base, tips = [], []
    for i in range(n + 1):
        a = math.radians(72 - i * 22)
        l = 0.3 + 0.12 * math.sin(math.pi * (i + 0.6) / (n + 0.8)) - (0.1 if i % 2 else 0)
        at = root + Vector((0, 0.13 - i * 0.043, 0))
        base.append(at)
        tips.append(at + Vector((s * l * math.cos(a) * 0.86, l * math.sin(a), -l * 0.42)))
    for i in range(n):
        bone.sheet([g(*base[i]), g(*tips[i]), g(*tips[i + 1]), g(*base[i + 1])], WEB,
                   ((i / n, 0), (i / n, 1), ((i + 1) / n, 1), ((i + 1) / n, 0)))
    for i in range(0, n + 1, 2):
        bone.tube(lambda t, a=base[i], b=tips[i]: g(*a.lerp(b, t)), lambda t: 0.017 * (1 - 0.7 * t), SKIN, steps=2, sides=3)


# ---- the rest of him ----


def body(bone):
    """Him under the jersey: narrow at the hips, heavy at the belly, and bent forward at the chest."""
    cuts = [(0.2, 0.3, 0.24, 0.0), (0.32, 0.45, 0.35, 0.01), (0.6, 0.52, 0.42, 0.02), (0.88, 0.5, 0.4, 0.0),
            (1.1, 0.47, 0.35, -0.02), (1.28, 0.4, 0.3, -0.04), (1.42, 0.3, 0.26, -0.04), (1.52, 0.22, 0.22, -0.02)]
    n = 10
    rings = []
    for high, wx, wz, off in cuts:
        ring = []
        for i in range(n):
            a = 2 * math.pi * i / n - math.pi
            ring.append(g(wx * boxy(math.sin(a)), high, off + wz * boxy(math.cos(a))))
        rings.append(ring)
    for j in range(len(cuts) - 1):
        v0 = (1.45 - cuts[j][0]) / 1.25
        v1 = (1.45 - cuts[j + 1][0]) / 1.25
        bone.loft([rings[j], rings[j + 1]], SHIRT, v0=v0, v1=v1)
    # The crown of his shoulders, so that there is no hole where the neck goes in
    top = rings[-1]
    mid = g(0, 1.56, -0.02)
    for i in range(n):
        bone.face([top[i], top[(i + 1) % n], mid], [SHIRT.at(i / n, 0.02), SHIRT.at((i + 1) / n, 0.02), SHIRT.at(0.5, 0)], "skin", g(0, 1.2, 0))


def arm(upper, fore, hand, s):
    """Hanging straight down from the shoulder, which is where AnchovaBody picks it up. Only the sleeve, the cuff and the hand."""
    sx, sy, sz = SHOULDER
    sx *= s
    # The shoulder, round over the joint
    upper.ball(g(sx, sy + 0.02, sz), (0.16, 0.14, 0.15), SLEEVE, 4, 8, hard=0.75)
    upper.tube(lambda t: g(sx, sy + 0.06 - t * (UPPER_ARM + 0.06), sz), lambda t: 0.13 - 0.025 * t, SLEEVE, steps=2, sides=5)
    ey = sy - UPPER_ARM
    fore.tube(lambda t: g(sx, ey + 0.08 - t * 0.22, sz), lambda t: 0.112, CUFF, steps=1, sides=5)
    fore.tube(lambda t: g(sx, ey - 0.1 - t * (FOREARM - 0.08), sz), lambda t: 0.075 - 0.016 * t, SKIN, steps=2, sides=5)
    hy = ey - FOREARM
    # The hand: a palm, four fingers and the web between them
    box(hand, (sx, hy - 0.07, sz), (0.085, 0.085, 0.04), SKIN)
    tips = []
    for f in range(4):
        a = math.radians(-36 + f * 24 + (-14 if f == 0 else 0))
        l = 0.19 if f == 0 else 0.26
        start = Vector((sx + math.sin(a) * 0.06 * s, hy - 0.09 - math.cos(a) * 0.04, sz))
        to = start + Vector((math.sin(a) * l * s, -math.cos(a) * l, 0.02))
        tips.append(to)
        hand.tube(lambda t, a=start, b=to: g(*a.lerp(b, t)), lambda t: 0.027 - 0.008 * t, SKIN, steps=2, sides=4)
        if f:
            root = Vector((sx, hy - 0.1, sz + 0.005))
            hand.sheet([g(*root), g(*tips[f - 1].lerp(root, 0.32)), g(*to.lerp(root, 0.32)), g(*root)], WEB,
                       ((0, 0), (0.3, 0.8), (0.8, 0.8), (1, 0)))


def boots(bone):
    for s in (-1, 1):
        bone.tube(lambda t, s=s: g(s * 0.25, 0.42 - t * 0.34, 0), lambda t: 0.15 - 0.014 * t, RUBBER, steps=2, sides=6)
        box(bone, (s * 0.26, 0.09, 0.1), (0.15, 0.09, 0.25), RUBBER)


def hat(bone):
    """An oilskin hat, low over his brow, with the brim long down his neck."""
    middle = SKULL + Vector((0, 0.2, -0.12))

    def on(p):
        """Turned back a little, as he wears it."""
        x, y, z = p
        a = -0.17
        return middle + Vector((x, y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)))

    n = 10
    for j in range(2):
        for i in range(n):
            corners, uvs = [], []
            for k in range(4):
                a = 2 * math.pi * (i + (1 if k in (1, 2) else 0)) / n
                t = math.pi / 2 * (j + (1 if k > 1 else 0)) / 2
                corners.append(g(*on((0.42 * math.sin(t) * math.sin(a), 0.28 * math.cos(t), 0.42 * math.sin(t) * math.cos(a)))))
                uvs.append(HAT.at(i / n, t / 3))
            bone.face(corners, uvs, "skin", g(*on((0, 0, 0))))
    # Short in front, long down his neck
    for i in range(n):
        corners, uvs = [], []
        for k in range(4):
            a = 2 * math.pi * (i + (1 if k in (1, 2) else 0)) / n
            out = k > 1
            wide = 0.52 + 0.12 * (1 - math.cos(a)) if out else 0.4
            high = -0.05 - 0.06 * (1 - math.cos(a)) + 0.03 * math.cos(2 * a) if out else 0.02
            corners.append(g(*on((wide * math.sin(a), high, wide * math.cos(a)))))
            uvs.append(HAT.at(i / n, 1 if out else 0.6))
        bone.sheet(corners, HAT, ((i / n, 0.6), ((i + 1) / n, 0.6), ((i + 1) / n, 1), (i / n, 1)))


STALK = [Vector((0, 0.3, 0.28)), Vector((0, 0.56, 0.4)), Vector((0, 0.8, 0.6)), Vector((0, 0.83, 0.9)), Vector((0, 0.69, 1.0))]


def lure(bone):
    bone.tube(lambda t: g(*(SKULL + curve(STALK, t))), lambda t: 0.027 - 0.012 * t, SKIN, steps=8, sides=4)
    end = SKULL + STALK[4]
    box(bone, end + Vector((0, -0.08, 0)), (0.06, 0.085, 0.06), GLOW, mat="glow")
    box(bone, end + Vector((0, 0.02, 0)), (0.045, 0.025, 0.045), SKIN)


def tail(bone):
    way = [Vector((0, 0.5, -0.32)), Vector((0, 0.42, -0.62)), Vector((0, 0.5, -0.84))]
    bone.tube(lambda t: g(*curve(way, t)), lambda t: 0.19 - 0.14 * t, SKIN, steps=4, sides=5)
    root = way[2] + Vector((0, 0, 0.06))
    tips = [Vector((0, 0.98, -1.16)), Vector((0, 0.8, -1.12)), Vector((0, 0.62, -1.0)), Vector((0, 0.44, -1.08)), Vector((0, 0.26, -1.08))]
    for i in range(4):
        bone.sheet([g(*root), g(*tips[i]), g(*tips[i + 1]), g(*root)], WEB, ((i / 4, 0), (i / 4, 1), ((i + 1) / 4, 1), ((i + 1) / 4, 0)))


def build():
    bones = {name: Bone(name) for name in
             ("body", "head", "jaw", "lid_l", "lid_r", "lure", "ear_l", "ear_r", "tail", "upper_l", "upper_r", "fore_l", "fore_r", "hand_l", "hand_r", "boot")}
    body(bones["body"])
    head_shell(bones["head"], bones["jaw"])
    hat(bones["head"])
    lure(bones["lure"])
    tail(bones["tail"])
    boots(bones["boot"])
    for s, side in ((-1, "r"), (1, "l")):
        eye(bones["head"], bones["lid_" + side], s)
        ear(bones["ear_" + side], s)
        arm(bones["upper_" + side], bones["fore_" + side], bones["hand_" + side], s)
    return list(bones.values())


if __name__ == "__main__":
    from shapes import folder_from_args

    write("anchova", build(), folder_from_args())
