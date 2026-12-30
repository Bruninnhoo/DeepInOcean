package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * What is behind the {@link Imitador}: a gullet as high as a door, and the inner sides of its two leaves, which are jaws. Its outside is made of the same plates as the
 * real doors, see ShipModel. The middle of its foot at the origin, the wall at z 0, it looks along +z. Hard edges, few faces. Painted by tools/ImitadorTexture. Plain Java.
 */
public final class ImitadorBody {
    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] FLESH = {0, 0, 0.5f, 0.5f}, DEEP = {0.5f, 0, 0.5f, 0.5f}, TOOTH = {0, 0.5f, 0.25f, 0.5f}, TONGUE = {0.25f, 0.5f, 0.75f, 0.5f};
    /** Half as wide, and as high as the opening. */
    public static final double WIDE = 0.5, HIGH = 2.02;

    private ShipModel.Mesh mesh;

    /** One face that looks away from there. */
    private void face(P inside, P a, P b, P c, P d, float[] in, double... at) {
        P n = c.sub(a).cross(d.sub(b)), out = a.add(b).add(c).add(d).mul(0.25).sub(inside);
        if (n.length() < 1e-9) return;
        float[] uv = new float[8];
        for (int i = 0; i < 8; i++) uv[i] = in[i % 2] + in[2 + i % 2] * (float) Math.clamp(at[i], 0.02, 0.98);
        if (n.x() * out.x() + n.y() * out.y() + n.z() * out.z() > 0) mesh.quads.add(new ShipModel.Quad(a, b, c, d, uv, n.unit(), false));
        else mesh.quads.add(new ShipModel.Quad(d, c, b, a, new float[] {uv[6], uv[7], uv[4], uv[5], uv[2], uv[3], uv[0], uv[1]}, n.mul(-1 / n.length()), false));
    }

    /** A tooth: three sides, bent at the tip. */
    private void tooth(P root, P way, P side, double wide) {
        P tip = root.add(way), up = way.cross(side).unit().mul(wide * 0.7), s = side.unit().mul(wide), mid = root.add(way.mul(0.4));
        P[] foot = {root.add(s), root.add(up), root.sub(s), root.sub(up)};
        for (int i = 0; i < 4; i++) face(mid, foot[i], foot[(i + 1) % 4], tip, tip, TOOTH, i / 4.0, 0, (i + 1) / 4.0, 0, i / 4.0 + 0.125, 1, i / 4.0 + 0.125, 1);
    }

    /** Around a gullet, uneven: 12 points, from the lower corner to port upwards and around. */
    private static P ring(int i, double part, double z, double time) {
        double[][] edge = {{1, 0}, {1, 0.33}, {1, 0.67}, {1, 1}, {0.34, 1}, {-0.34, 1}, {-1, 1}, {-1, 0.67}, {-1, 0.33}, {-1, 0}, {-0.34, 0}, {0.34, 0}};
        double[] e = edge[Math.floorMod(i, 12)];
        double wob = part == 1 ? 1 : 1 + 0.16 * Math.sin(i * 2.4 + 1) + 0.06 * Math.sin(time * 0.35 + i * 1.3);
        return new P(e[0] * WIDE * part * wob, HIGH * (0.5 + (e[1] - 0.5) * (0.35 + 0.65 * part) * (part == 1 ? 1 : 0.5 + 0.5 * wob)), z);
    }

    /** @param open 0 to 1 @param sunk 0 to 1: with its mouth full */
    public ShipModel.Mesh gullet(double time, double open, double sunk) {
        mesh = new ShipModel.Mesh();
        P behind = new P(0, 1, -5);
        double[] part = {1, 0.74, 0.5, 0.3}, z = {0.02, 0.028, 0.022, 0.016};
        for (int k = 0; k < 3; k++) for (int i = 0; i < 12; i++) {
            float[] in = k == 0 ? FLESH : DEEP;
            double v = k == 0 ? 0 : (k - 1) * 0.35, w = k == 0 ? 1 : v + 0.35, u = i % 4 / 4.0;
            face(behind, ring(i, part[k], z[k], time), ring(i + 1, part[k], z[k], time), ring(i + 1, part[k + 1], z[k + 1], time), ring(i, part[k + 1], z[k + 1], time), in, u, v, u + 0.25, v, u + 0.25, w, u, w);
        }
        P mid = new P(0, HIGH / 2, z[3]);
        for (int i = 0; i < 12; i++) face(behind, ring(i, part[3], z[3], time), ring(i + 1, part[3], z[3], time), mid, mid, DEEP, 0.1, 0.75, 0.9, 0.75, 0.5, 0.97, 0.5, 0.97);
        // Two rows of teeth around it, pointing in and out of it
        for (int i = 0; i < 12; i++) for (int row = 0; row < 2; row++) {
            P a = ring(i, part[row] - 0.08, 0.02, time), b = ring(i + 1, part[row] - 0.08, 0.02, time), root = a.to(b, row == 0 ? 0.5 : 0.1);
            P in = new P(-root.x(), (HIGH / 2 - root.y()) * 0.5, 0).unit();
            tooth(root, in.mul(0.12 + 0.03 * (i * 7 % 3)).add(new P(0, 0, (0.13 - row * 0.05) * open)), b.sub(a), 0.034);
        }
        if (open > 0.3) {
            // The tongue, over whoever is there
            double far = open * (1 - 0.8 * sunk);
            P last = new P(0, 0.55, 0.02);
            double wide = 0.13;
            for (int i = 1; i <= 4; i++) {
                double t = i / 4.0;
                P next = new P(0.14 * Math.sin(time * 0.3 + i * 0.9) * t, 0.55 + 0.35 * Math.sin(t * 2.6) - 0.1 * t, 0.02 + 0.62 * far * t);
                double w = 0.13 * (1 - 0.75 * t);
                P in = last.to(next, 0.5);
                P[] p = {last.add(new P(wide, 0, 0)), last.add(new P(0, 0.05, 0)), last.sub(new P(wide, 0, 0)), last.sub(new P(0, 0.04, 0))}, q = {next.add(new P(w, 0, 0)), next.add(new P(0, 0.04, 0)), next.sub(new P(w, 0, 0)), next.sub(new P(0, 0.03, 0))};
                for (int k = 0; k < 4; k++) face(in, p[k], p[(k + 1) % 4], q[(k + 1) % 4], q[k], TONGUE, k / 4.0, t - 0.25, (k + 1) / 4.0, t - 0.25, (k + 1) / 4.0, t, k / 4.0, t);
                last = next;
                wide = w;
            }
        }
        return mesh;
    }

    /** The inner side of a leaf, from its hinge at the origin to x -side * WIDE; its outside is at z 0.05. */
    public ShipModel.Mesh jaw(int side) {
        mesh = new ShipModel.Mesh();
        double free = -side * WIDE;
        P front = new P(free / 2, 1, 1);
        for (int i = 0; i < 4; i++) {
            double y0 = 0.06 + i * 0.49, y1 = y0 + 0.49, in = 0.02 + 0.03 * (i % 2), out = 0.05 - 0.03 * (i % 2);
            face(front, new P(0.02 * -side, y0, in), new P(free * 0.97, y0, in), new P(free * 0.97, y1, out), new P(0.02 * -side, y1, out), FLESH, 0, i / 4.0, 1, i / 4.0, 1, (i + 1) / 4.0, 0, (i + 1) / 4.0);
        }
        for (int i = 0; i < 9; i++) tooth(new P(free * (0.93 - 0.05 * (i % 2)), 0.16 + i * 0.21, 0.03), new P(side * 0.05, 0.02 * (i % 3 - 1), -0.12 - 0.05 * (i * 5 % 3)), new P(0, 1, 0), 0.036);
        return mesh;
    }
}
