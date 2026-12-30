"""The Eye in the sea: a thing the size of a house that comes up to look at the ship, see Olho.java.

A ball of an eye of radius 1, looking along +z, in a hide of plates with thorns of bone for lashes and a few smaller eyes in the folds. Nothing round about
it but the ball itself. Moved by OlhoBody.java: the hide is in two lids that turn about the middle of the ball, and the ball turns to look.

Its skin is painted by tools/OlhoTexture.java.
"""

import math

from shapes import Bone, Region, write
from mathutils import Vector

EYE = Region(0, 0, 0.5, 0.5)
SKIN = Region(0.5, 0, 0.5, 1)
FEELER = Region(0, 0.5, 0.25, 0.5)
RAW = Region(0.25, 0.5, 0.25, 0.5)

# How far the lids stand open where they are cut, over the eye and under it
OPEN_UP, OPEN_LOW = 0.42, 0.56
# The smaller ones: how far to the side and up, and how big
MORE = [(-0.62, 1.06, 0.14), (0.7, 1.24, 0.19), (0.2, 1.66, 0.1), (-0.75, -1.04, 0.11)]


def g(x, y, z):
    return (x, -z, y)


def hash(a, b):
    n = (a * 374761393 + b * 668265263) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def lid(side, up):
    """A point of the hide. side: from corner to corner, -pi/2 to pi/2; up: from the lash line over the top (or under) and round to the back.

    Drawn out at the corners, with a heavy brow over the eye, a bag of flesh under it, and folds that run from corner to corner.
    """
    far = abs(up)
    if up > 0:
        swell = 0.34 * math.exp(-((far - 0.92) / 0.26) ** 2)
    else:
        swell = 0.26 * math.exp(-((far - 1.05) / 0.38) ** 2)
    behind = max(0, -math.cos(up))
    fold = 0.035 * math.cos(far * 7.5) * (0.4 + 0.6 * math.cos(side) ** 2) * min(1, far * 1.6)
    plate = 0.14 * min(1, far * 1.4) * (hash(round(side * 34), round(far * 5)) - 0.4)
    r = 1.1 + (swell + fold + plate) * math.cos(side * 0.8)
    wide = 1 + 0.22 * behind
    return Vector((math.sin(side) * 1.42 * (1 + 0.1 * behind),
                   math.cos(side) * math.sin(up) * r * 1.02,
                   math.cos(side) * math.cos(up) * r * (1 + 0.5 * behind) - 0.3 * abs(math.sin(side)) ** 3)) * Vector((1, wide, 1))


def ball(bone, at, r, ahead, rows, cols, region=EYE):
    """An eyeball that looks that way; what is painted on the front of it is the look itself."""
    ahead = Vector(ahead).normalized()
    right = Vector((0, 1, 0)).cross(ahead).normalized()
    up = ahead.cross(right)
    for j in range(rows):
        for i in range(cols):
            corners, uvs = [], []
            for k in range(4):
                t = 1.75 * ((j + (1 if k > 1 else 0)) / rows) ** 1.3
                a = 2 * math.pi * (i + (1 if k in (1, 2) else 0)) / cols
                p = Vector(at) + ahead * (math.cos(t) * r) + right * (math.sin(t) * math.cos(a) * r) + up * (math.sin(t) * math.sin(a) * r)
                corners.append(g(*p))
                uvs.append(region.at(0.5 + 0.49 * t / 1.75 * math.cos(a), 0.5 - 0.49 * t / 1.75 * math.sin(a)))
            bone.face(corners, uvs, "skin", g(*at))


def thorn(bone, at, out, length, up):
    """Bone, with four edges and a crook in it."""
    at, out = Vector(at), Vector(out).normalized()
    knee = at + out * (length * 0.55)
    tip = knee + (out + Vector((0, -0.35 * up, 0.2))).normalized() * (length * 0.6)
    side = out.cross(Vector((0.3, 0.2, 1))).normalized()
    top = side.cross(out)
    r = 0.03 + 0.07 * length
    q = r * 0.62
    for i in range(4):
        a = math.pi / 2 * i
        b = a + math.pi / 2
        p = side * math.cos(a) + top * math.sin(a)
        e = side * math.cos(b) + top * math.sin(b)
        bone.face([g(*(at + p * r)), g(*(at + e * r)), g(*(knee + e * q)), g(*(knee + p * q))],
                  [FEELER.at(i / 4, 0), FEELER.at((i + 1) / 4, 0), FEELER.at((i + 1) / 4, 0.5), FEELER.at(i / 4, 0.5)], "skin", g(*at.lerp(knee, 0.5)))
        bone.face([g(*(knee + p * q)), g(*(knee + e * q)), g(*tip)],
                  [FEELER.at(i / 4, 0.5), FEELER.at((i + 1) / 4, 0.5), FEELER.at(i / 4 + 0.125, 1)], "skin", g(*knee))


def hide(bone, s, edge):
    """One lid, from the lash line back and round, with its thorns and its own small eyes. s: 1 over the eye, -1 under it."""
    across, over = 14, 9
    for i in range(across):
        a = math.pi * i / across - math.pi / 2
        b = math.pi * (i + 1) / across - math.pi / 2
        u, w = i / across, (i + 1) / across
        for j in range(over):
            t = edge + (math.pi - edge) * j / over
            y = edge + (math.pi - edge) * (j + 1) / over
            bone.face([g(*lid(a, s * t)), g(*lid(b, s * t)), g(*lid(b, s * y)), g(*lid(a, s * y))],
                      [SKIN.at(u, t / math.pi), SKIN.at(w, t / math.pi), SKIN.at(w, y / math.pi), SKIN.at(u, y / math.pi)], "skin", (0, 0, 0))
        # The rim, down to the ball; at the corners there is a lot of it
        p, q = lid(a, s * edge), lid(b, s * edge)
        bone.face([g(*p), g(*q), g(*(q * (0.9 / q.length))), g(*(p * (0.9 / p.length)))],
                  [RAW.at(u, 0.1), RAW.at(w, 0.1), RAW.at(w, 0.9), RAW.at(u, 0.9)], "skin", g(0, s * 2, 0))
    # Lashes of bone, longer over the eye than under it
    count = 7 if s > 0 else 5
    for i in range(count):
        side = (i + 0.5) / count * 2.4 - 1.2 + 0.12 * (hash(i, s) - 0.5)
        at = lid(side, s * (edge + 0.1))
        out = Vector((at.x * 0.5, s * 0.75, 0.5)).normalized()
        thorn(bone, at - out * 0.08, out, (0.3 + 0.34 * hash(i * 3, s + 5)) * (1 if s > 0 else 0.72), s)
    # Along the brow, as on the back of the other one
    if s > 0:
        for i in range(6):
            side = (i - 2.5) * 0.36
            at = lid(side, 1.2)
            thorn(bone, at * 0.94, (at.x * 0.4, 1, -0.55), 0.36 + 0.3 * hash(i, 77), -1)
    # The small ones, awake in the folds
    for side, up, size in MORE:
        if (up > 0) != (s > 0):
            continue
        at = lid(side, up)
        n = at.normalized()
        ball(bone, at - n * (size * 0.45), size, (n.x * 0.7, n.y * 0.7, n.z * 0.5 + 0.7), 3, 6)


def build():
    bones = {name: Bone(name) for name in ("ball", "lid_up", "lid_low")}
    ball(bones["ball"], (0, 0, 0), 1, (0, 0, 1), 9, 16)
    hide(bones["lid_up"], 1, OPEN_UP)
    hide(bones["lid_low"], -1, OPEN_LOW)
    return list(bones.values())


if __name__ == "__main__":
    from shapes import folder_from_args

    write("olho", build(), folder_from_args())
