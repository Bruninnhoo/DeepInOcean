"""The tools for cutting the creatures in Blender. Every creature has its own file next to this one; tools/blender/build.py runs them all.

What comes out: `src/main/resources/assets/ships/models/entity/<name>.obj`, which the mod reads with ObjModel, and `tools/blender/blends/<name>.blend`,
which is what to open to change the model by hand. The .blend stays out of the mod, so that it is not carried into the jar.

How it is laid out:

- One object per bone. Its name is the bone, and the creature's class in Java moves it by that name.
- In Blender the model stands Z up and looks at you in the front view (towards -Y), as anything else would. On the way out it is turned a quarter
  so that in the game it stands Y up and looks along +Z, with no side swapped.
- One unit is one block.
- Materials: `skin` for the common sort, `glow` for what shines by itself, and any name starting with `sheet` for what is seen from both sides.
- The picture of a creature is painted by tools/<Name>Texture.java, in rectangles. Give the same rectangles here, as Region, and say where in each
  rectangle every corner falls.
"""

import math
import os
import sys

import bpy
import bmesh
from mathutils import Vector, Matrix

OUT = "src/main/resources/assets/ships/models/entity"
# The .blend files stay out of the mod: they are for working on, not for the game
WORK = "tools/blender/blends"


class Region:
    """A rectangle of the picture, in parts of it, from its top left corner."""

    def __init__(self, x, y, w, h):
        self.x, self.y, self.w, self.h = x, y, w, h

    def at(self, u, v):
        """A spot in it: u from left to right, v from top to bottom, with a hair of room at the edges."""
        e = 0.06 if self.w < 0.1 else 0.004
        u = min(max(u, e), 1 - e)
        v = min(max(v, e / 2), 1 - e / 2)
        # The .obj hangs its pictures the other way up
        return (self.x + self.w * u, 1 - (self.y + self.h * v))


def lerp(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def curve(points, t):
    """A soft way through those points, as Catmull and Rom have it."""
    x = t * (len(points) - 1)
    i = min(int(x), len(points) - 2)
    f = x - i
    a = Vector(points[max(i - 1, 0)])
    b = Vector(points[i])
    c = Vector(points[i + 1])
    d = Vector(points[min(i + 2, len(points) - 1)])
    return (b * 2 + (c - a) * f + (a * 2 - b * 5 + c * 4 - d) * f * f + (b * 3 - a - c * 3 + d) * f * f * f) * 0.5


def boxy(s, hard=0.72):
    """A circle pressed towards a box: what gives these creatures their hard edges."""
    return math.copysign(abs(s) ** hard, s)


class Bone:
    """One piece of a creature, which moves as one. Faces are given counterclockwise seen from outside."""

    def __init__(self, name):
        self.name = name
        self.verts = []
        self.faces = []        # (indices, uvs, material)

    def _add(self, p):
        self.verts.append(tuple(float(c) for c in p))
        return len(self.verts) - 1

    def face(self, points, uvs, mat="skin", inside=None):
        """One face. inside: a point it must look away from."""
        pts = [Vector(p) for p in points]
        if len(pts) > 2 and inside is not None:
            n = (pts[2] - pts[0]).cross(pts[-1] - pts[1])
            out = sum(pts, Vector()) / len(pts) - Vector(inside)
            if n.dot(out) < 0:
                pts = list(reversed(pts))
                uvs = list(reversed(uvs))
        if len(pts) == 4 and (pts[0] - pts[3]).length < 1e-7:
            pts, uvs = pts[:3], uvs[:3]
        if len(pts) < 3:
            return
        self.faces.append(([self._add(p) for p in pts], list(uvs), mat))

    def quad(self, a, b, c, d, region, uv=((0, 0), (1, 0), (1, 1), (0, 1)), mat="skin", inside=None):
        self.face([a, b, c, d], [region.at(*w) for w in uv], mat, inside)

    def sheet(self, points, region, uv=((0, 0), (1, 0), (1, 1), (0, 1)), mat="sheet"):
        """Thin, and seen from both sides."""
        self.face(points, [region.at(*w) for w in uv], mat)

    def box(self, center, half, region, yaw=0.0, front=None, mat="skin"):
        """A box turned around its up axis; front: another rectangle for the side that looks at -Y."""
        cx, cy, cz = center
        hx, hy, hz = half
        c, s = math.cos(yaw), math.sin(yaw)

        def p(sx, sy, sz):
            x, y = hx * sx, hy * sy
            return (cx + x * c - y * s, cy + x * s + y * c, cz + hz * sz)

        sides = [
            ([p(-1, -1, 1), p(1, -1, 1), p(1, -1, -1), p(-1, -1, -1)], front or region),   # front, towards the eye
            ([p(1, 1, 1), p(-1, 1, 1), p(-1, 1, -1), p(1, 1, -1)], region),
            ([p(-1, 1, 1), p(-1, -1, 1), p(-1, -1, -1), p(-1, 1, -1)], region),
            ([p(1, -1, 1), p(1, 1, 1), p(1, 1, -1), p(1, -1, -1)], region),
            ([p(-1, 1, 1), p(1, 1, 1), p(1, -1, 1), p(-1, -1, 1)], region),                 # top
            ([p(-1, -1, -1), p(1, -1, -1), p(1, 1, -1), p(-1, 1, -1)], region),
        ]
        for pts, reg in sides:
            self.quad(*pts, reg, mat=mat, inside=center)

    def loft(self, rings, region, mat="skin", close=True, cap_low=False, cap_high=False, v0=0.0, v1=1.0):
        """Skin over rings of points, each ring with the same number of them, from the foot up."""
        n = len(rings[0])
        for j in range(len(rings) - 1):
            a, b = rings[j], rings[j + 1]
            va = v0 + (v1 - v0) * j / (len(rings) - 1)
            vb = v0 + (v1 - v0) * (j + 1) / (len(rings) - 1)
            mid = sum((Vector(p) for p in a + b), Vector()) / (2 * n)
            for i in range(n if close else n - 1):
                k = (i + 1) % n
                self.quad(a[i], a[k], b[k], b[i], region, ((i / n, va), ((i + 1) / n, va), ((i + 1) / n, vb), (i / n, vb)), mat, mid)
        for ring, do, v in ((rings[0], cap_low, v0), (rings[-1], cap_high, v1)):
            if not do:
                continue
            mid = sum((Vector(p) for p in ring), Vector()) / n
            for i in range(n):
                k = (i + 1) % n
                self.face([ring[i], ring[k], tuple(mid)], [region.at(i / n, v), region.at((i + 1) / n, v), region.at(0.5, v)], mat)

    def tube(self, way, thick, region, steps=8, sides=6, mat="skin", caps=True, flat=None):
        """A thing of so many sides along a way; four sides lie flat like a beam. way, thick: of t from 0 to 1."""
        rings = []
        side = Vector(flat) if flat else None
        for i in range(steps + 1):
            t = i / steps
            mid = Vector(way(t))
            along = (Vector(way(min(1, t + 0.01))) - Vector(way(max(0, t - 0.01))))
            along = along.normalized() if along.length > 1e-9 else Vector((0, 0, 1))
            if side is None:
                side = Vector((1, 0, 0)) if abs(along.x) < 0.7 else Vector((0, 0, 1))
            side = (side - along * side.dot(along)).normalized()
            up = along.cross(side)
            r = thick(t)
            ring = []
            for k in range(sides):
                a = 2 * math.pi * (k + (0.5 if sides == 4 else 0)) / sides
                q = r * (1.2 if sides == 4 else 1)
                ring.append(tuple(mid + side * (q * math.cos(a)) + up * (q * math.sin(a))))
            rings.append(ring)
        self.loft(rings, region, mat, True, caps, caps)

    def ball(self, center, radii, region, rows=6, cols=8, mat="skin", hard=1.0):
        """A ball, or an egg; hard under 1 presses it towards a box."""
        cx, cy, cz = center
        rx, ry, rz = radii
        rings = []
        for j in range(rows + 1):
            t = math.pi * j / rows
            ring = []
            for i in range(cols):
                a = 2 * math.pi * i / cols
                sx = boxy(math.sin(t) * math.sin(a), hard) if hard < 1 else math.sin(t) * math.sin(a)
                sy = boxy(math.sin(t) * math.cos(a), hard) if hard < 1 else math.sin(t) * math.cos(a)
                sz = boxy(math.cos(t), hard) if hard < 1 else math.cos(t)
                ring.append((cx + rx * sx, cy + ry * sy, cz - rz * sz))
            rings.append(ring)
        self.loft(rings, region, mat, True)


# ---- what comes out ----


def material(name):
    mat = bpy.data.materials.get(name)
    if mat is None:
        mat = bpy.data.materials.new(name)
    return mat


def clear():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def make(bone, texture=None):
    """One Blender object out of a bone."""
    mesh = bpy.data.meshes.new(bone.name)
    mats = []
    for _, _, mat in bone.faces:
        if mat not in mats:
            mats.append(mat)
    for mat in mats:
        mesh.materials.append(material(mat))
    mesh.from_pydata(bone.verts, [], [f[0] for f in bone.faces])
    mesh.validate()
    uv = mesh.uv_layers.new(name="UVMap")
    for i, poly in enumerate(mesh.polygons):
        poly.material_index = mats.index(bone.faces[i][2])
        poly.use_smooth = False
        for k, loop in enumerate(poly.loop_indices):
            uv.data[loop].uv = bone.faces[i][1][k]
    obj = bpy.data.objects.new(bone.name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def weld(obj, far=1e-4):
    """Corners that sit on top of each other become one, so that the model is one piece and not a heap of faces."""
    mesh = obj.data
    bm = bmesh.new()
    bm.from_mesh(mesh)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=far)
    bm.to_mesh(mesh)
    bm.free()


def write(name, bones, folder="."):
    """Saves the .blend to open by hand and the .obj the mod reads."""
    clear()
    objects = []
    for bone in bones:
        if bone.faces:
            objects.append(make(bone))
    for obj in objects:
        weld(obj)
    blend = os.path.join(folder, WORK, name + ".blend")
    os.makedirs(os.path.dirname(blend), exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(blend))
    # Standing as the game wants it: a quarter turn, which swaps no side
    for obj in objects:
        obj.matrix_world = Matrix.Rotation(-math.pi / 2, 4, "X") @ obj.matrix_world
    bpy.ops.object.select_all(action="SELECT")
    path = os.path.join(folder, OUT, name + ".obj")
    bpy.ops.wm.obj_export(
        filepath=os.path.abspath(path),
        forward_axis="Y",
        up_axis="Z",
        export_selected_objects=True,
        export_uv=True,
        export_normals=False,
        export_materials=True,
        export_material_groups=False,
        export_triangulated_mesh=False,
        apply_modifiers=True,
        export_object_groups=False,
        path_mode="STRIP",
    )
    mtl = os.path.abspath(os.path.join(folder, OUT, name + ".mtl"))
    if os.path.exists(mtl):
        os.remove(mtl)
    faces = sum(len(obj.data.polygons) for obj in objects)
    print(f"{name}: {faces} faces, {len(objects)} bones")
    return faces


def folder_from_args():
    """The root of the project, given after -- on the command line."""
    args = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    return args[0] if args else "."
