"""The rocks of the fog, see Nevoeiro.java: three of them, cut here and set about by PedraBody.java, which turns and sizes each one by its number.

The water is at y = 0. Every rock goes down to 7 blocks under it, where it ends in the shelf a ship runs into, and stands 8 to 13 blocks over it. Broken
slabs that lean together, with ledges where the sea has eaten them and a top that is split, not pointed.

Its skin is painted by tools/PedraTexture.java, which wants: across, a strip of the picture as wide as the face is; down, the height of the corner, one
band under the water and another over it.
"""

import math

from shapes import Bone, write
from mathutils import Vector

DEEP = 7.0


def g(x, y, z):
    return (x, -z, y)


def hash(seed, n):
    h = (seed * 374761393 + n * 668265263) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def band(y):
    """Where that height falls in the picture: one band for what the sea has worn, another for the dry rock."""
    v = 0.995 - 0.3 * (y + DEEP) / (DEEP + 2.5) if y < 2.5 else 0.695 - 0.69 * (y - 2.5) / 12
    return min(0.995, max(0.005, v))


def rock_face(bone, points, seed, flat=False):
    """One face of stone: as wide a strip of the picture as the face is wide, and the height of each corner down it."""
    pts = [Vector(p) for p in points]
    wide = min(0.98, max((pts[0] - pts[1]).length, (pts[2] - pts[-1]).length) / 8)
    u = 0.01 + (0.98 - wide) * hash(seed, 40)
    uvs = []
    mid = sum((p.z for p in pts), 0.0) / len(pts)
    for i, p in enumerate(pts):
        v = band(p.z)
        if flat:
            v = min(0.995, max(0.005, v + (p.y - sum((q.y for q in pts), 0.0) / len(pts)) / 16))
        uvs.append((u + (wide if i in (1, 2) else 0), 1 - v))
    bone.face([g(p.x, p.z, p.y) for p in pts], uvs, "skin")


def slab(bone, seed, at, wide, high, over, lean, sides=6):
    """One broken slab: from under the water up to there, thinner in steps, each break aslant. over: how far its top leans, and which way."""
    turn = hash(seed, 11) * 6.28
    flat = 0.62 + 0.3 * hash(seed, 12)
    step = 0.2 + 0.14 * hash(seed, 13)
    second = 0.52 + 0.14 * hash(seed, 14)
    # Wide for most of its height, with two ledges where it broke, and a top that is still wide
    cuts = [(-0.12, 1.12), (step, 1.04), (step + 0.03, 0.88), (second, 0.82), (second + 0.035, 0.64), (0.86, 0.58), (1.0, 0.4)]
    rings = []
    for k, (t, w) in enumerate(cuts):
        ring = []
        for i in range(sides):
            a = 2 * math.pi * i / sides
            r = wide * w * (0.8 + 0.4 * hash(seed + 7 * i, 20))
            y = high * t + (0 if t < 0 else wide * w * 0.7 * math.cos(a + turn + k * 2.1) * (0.6 if k else 0))
            u, v = math.cos(a) * r, math.sin(a) * r * flat
            bend = max(0, t) ** 2 * over
            ring.append((at[0] + u * math.cos(turn) - v * math.sin(turn) + math.cos(lean) * bend, at[1] + u * math.sin(turn) + v * math.cos(turn) + math.sin(lean) * bend, y))
        rings.append(ring)
    for k in range(len(cuts) - 1):
        for i in range(sides):
            j = (i + 1) % sides
            rock_face(bone, [rings[k][i], rings[k][j], rings[k + 1][j], rings[k + 1][i]], seed + i * 5 + k)
    # A top that is split and aslant, not a point: a flat cap tipped over, with a shoulder lower than the rest
    top = rings[-1]
    mid = Vector((sum(p[0] for p in top) / sides, sum(p[1] for p in top) / sides, sum(p[2] for p in top) / sides))
    tilt = hash(seed, 15) * 6.28
    cap = []
    for i, p in enumerate(top):
        drop = (math.cos(math.atan2(p[1] - mid[1], p[0] - mid[0]) - tilt) * 0.5 - 0.15) * wide * 0.9
        cap.append((p[0], p[1], p[2] + drop))
    for i in range(sides):
        j = (i + 1) % sides
        rock_face(bone, [top[i], top[j], cap[j], cap[i]], seed + i * 3 + 9)
    inner = Vector((mid[0], mid[1], sum(p[2] for p in cap) / sides))
    for i in range(sides):
        j = (i + 1) % sides
        rock_face(bone, [cap[i], cap[j], tuple(inner)], seed + i, flat=True)


def shelf(bone, seed, radius):
    """What the rock stands on, under the water: the thing a ship runs into before it sees anything."""
    sides = 9
    rows = [(-DEEP, 1.2), (-3.5, 1.14), (-1.2, 1.06), (-0.2, 1.02), (0.9, 0.9)]
    rings = []
    for k, (y, w) in enumerate(rows):
        ring = []
        for i in range(sides):
            a = 2 * math.pi * i / sides
            r = edge_of(seed, a, radius) * w * (0.88 + 0.24 * hash(seed + i * 13, 30 + k))
            ring.append((math.cos(a) * r, math.sin(a) * r, y + (0.9 * hash(seed + i, 30) if y > 0 else 0.5 * (hash(seed + i, 31 + k) - 0.5))))
        rings.append(ring)
    for k in range(len(rows) - 1):
        for i in range(sides):
            j = (i + 1) % sides
            rock_face(bone, [rings[k][i], rings[k][j], rings[k + 1][j], rings[k + 1][i]], seed + i * 3 + k)
    top = (0, 0, 1.8)
    for i in range(sides):
        j = (i + 1) % sides
        rock_face(bone, [rings[-1][i], rings[-1][j], top], seed + i)


def edge_of(seed, a, radius):
    s = hash(seed, 3) * 6.28
    return radius * (1 + 0.15 * math.sin(2 * a + s) + 0.09 * math.sin(5 * a + s * 2.3))


def one(seed, radius, high, more):
    """A whole rock: its shelf, its tall slab and the smaller ones leaning on it."""
    bone = Bone("rock")
    shelf(bone, seed, radius)
    lean = hash(seed, 4) * 6.28
    slab(bone, seed * 31 + 1, (0, 0), radius * 0.72, high, high * 0.22, lean, 7)
    for i in range(more):
        a = lean + 1.1 + i * 5.0 / more + hash(seed, 50 + i) * 0.7
        far = radius * (0.42 + 0.14 * hash(seed, 60 + i))
        tall = high * (0.38 + 0.44 * hash(seed, 70 + i))
        slab(bone, seed * 31 + 2 + i, (math.cos(a) * far, math.sin(a) * far), radius * (0.34 + 0.16 * hash(seed, 80 + i)), tall, tall * 0.26,
             lean + 0.5 * (hash(seed, 90 + i) - 0.5), 5 + i % 2)
    return [bone]


# The three of them: a needle, a broad one broken in two, and a low one with a wide shelf
KINDS = {"pedra_1": (7, 2.8, 11.0, 3), "pedra_2": (19, 3.7, 9.0, 4), "pedra_3": (43, 4.3, 7.8, 5)}


def build(name="pedra_1"):
    return one(*KINDS[name])


if __name__ == "__main__":
    from shapes import folder_from_args

    folder = folder_from_args()
    for name in KINDS:
        write(name, build(name), folder)
