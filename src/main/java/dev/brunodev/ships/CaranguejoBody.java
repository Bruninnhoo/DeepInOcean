package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * What one of the {@link Caranguejos} looks like: a flat shell with thorns around it and somebody's face on its back, six thin legs, and one claw much bigger than the other.
 * Few faces, hard edges. Feet at the origin, looks along +z. Bent anew for every picture. Its shell is painted by tools/CaranguejoTexture. Plain Java.
 */
public final class CaranguejoBody {
    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] FACE = {0, 0, 0.5f, 0.5f}, SHELL = {0.5f, 0, 0.5f, 0.5f}, BELLY = {0, 0.5f, 0.5f, 0.5f}, CLAW = {0.5f, 0.5f, 0.5f, 0.5f};
    /** The edge of the shell, from the middle of the front to that of the back: x, z. */
    private static final double[][] EDGE = {{0, 0.2}, {0.13, 0.225}, {0.27, 0.15}, {0.36, 0.02}, {0.25, -0.15}, {0.1, -0.21}, {0, -0.2}};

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

    /** With four edges, or three; v runs along it. */
    private void bone(P a, P b, double ra, double rb, int sides, float[] in, double from, double to) {
        P along = b.sub(a).unit(), side = along.cross(Math.abs(along.y()) < 0.9 ? new P(0, 1, 0) : new P(1, 0, 0)).unit(), up = side.cross(along), mid = a.to(b, 0.5);
        for (int k = 0; k < sides; k++) {
            double s = 2 * Math.PI * k / sides, t = 2 * Math.PI * (k + 1) / sides, u = k / (double) sides, w = (k + 1) / (double) sides;
            P p = side.mul(Math.cos(s)).add(up.mul(Math.sin(s))), q = side.mul(Math.cos(t)).add(up.mul(Math.sin(t)));
            face(mid, a.add(p.mul(ra)), a.add(q.mul(ra)), b.add(q.mul(rb)), b.add(p.mul(rb)), in, u, from, w, from, w, to, u, to);
        }
    }

    /** A point of the shell: around it, twice EDGE less the ends; how much of its width; how high. */
    private static P edge(int i, double part, double y) {
        int n = EDGE.length - 1, k = Math.floorMod(i, 2 * n);
        double[] e = EDGE[k <= n ? k : 2 * n - k];
        return new P((k <= n ? 1 : -1) * e[0] * part, y, e[1] * part);
    }

    private void shell(double high) {
        int n = 2 * (EDGE.length - 1);
        P mid = new P(0, high, 0), top = new P(0, high + 0.15, -0.01), under = new P(0, high - 0.09, 0);
        for (int i = 0; i < n; i++) {
            P a = edge(i, 1, high), b = edge(i + 1, 1, high), c = edge(i + 1, 0.66, high + 0.115), d = edge(i, 0.66, high + 0.115), e = edge(i, 0.6, high - 0.08), f = edge(i + 1, 0.6, high - 0.08);
            face(mid, a, b, c, d, FACE, over(a, b, c, d));
            face(mid, d, c, top, top, FACE, over(d, c, top, top));
            face(mid, a, b, f, e, BELLY, 0, 0, 0.3, 0, 0.3, 0.3, 0, 0.3);
            face(mid, e, f, under, under, BELLY, 0.3, 0.4, 0.7, 0.4, 0.5, 0.9, 0.5, 0.9);
            // Thorns, not all of them whole
            if (i == 0 || i == n / 2 || i == n / 2 - 1 || i == n / 2 + 1) continue;
            P out = new P(a.x(), 0.03, a.z()).unit();
            bone(a.sub(out.mul(0.03)), a.add(out.mul(i % 3 == 0 ? 0.05 : 0.1)).add(new P(0, 0.025, 0.02)), 0.03, 0.003, 3, CLAW, 0.2, 0.9);
        }
        // The nose of the face, and what were its brows
        P nose = new P(0, high + 0.175, 0.045);
        for (int s = -1; s <= 1; s += 2) {
            face(mid, new P(0, high + 0.135, -0.05), new P(s * 0.035, high + 0.125, 0.06), nose, nose, SHELL, 0.2, 0.2, 0.4, 0.2, 0.3, 0.4, 0.3, 0.4);
            face(mid, new P(s * 0.035, high + 0.125, 0.06), new P(0, high + 0.11, 0.075), nose, nose, SHELL, 0.2, 0.5, 0.4, 0.5, 0.3, 0.7, 0.3, 0.7);
            bone(new P(s * 0.03, high + 0.14, -0.055), new P(s * 0.17, high + 0.125, -0.075), 0.02, 0.012, 4, SHELL, 0.1, 0.5);
        }
    }

    /** From above, the picture lies on it as it is: the chin of the face to the front. */
    private static double[] over(P... p) {
        double[] at = new double[8];
        for (int i = 0; i < 4; i++) {
            at[i * 2] = 0.5 + p[i].x() / 0.74;
            at[i * 2 + 1] = 0.48 + p[i].z() / 0.46;
        }
        return at;
    }

    private void leg(int s, int i, double high, double time, double walks, double kicks) {
        double phase = time * 0.9 + i * 2.1 + (s > 0 ? 0 : Math.PI), lift = walks * Math.max(0, Math.sin(phase)) * 0.07, go = walks * Math.cos(phase) * 0.07;
        double z = 0.06 - i * 0.11, out = 0.6 - 0.04 * Math.abs(i - 1);
        P hip = new P(s * (0.25 - 0.03 * i), high - 0.02, z), foot = new P(s * (out + go), lift, z * 2.3 - 0.02), knee = new P(s * (out * 0.72 + go * 0.5), high + 0.13 + lift * 0.6, z * 1.8);
        if (kicks > 0) {
            // On its back they go every way
            foot = knee.add(new P(s * 0.07 * Math.sin(phase * 1.3), -0.2 * Math.abs(Math.cos(phase)) + 0.02, 0.1 * Math.sin(phase)));
        }
        bone(hip, knee, 0.04, 0.03, 4, CLAW, 0, 0.4);
        bone(knee, foot, 0.028, 0.005, 4, CLAW, 0.4, 0.98);
    }

    private void claw(int s, double high, double up, double snaps, double time) {
        double size = s > 0 ? 1.45 : 0.85, sway = 0.02 * Math.sin(time * 0.17 + s);
        P root = new P(s * 0.2, high - 0.01, 0.14), elbow = new P(s * 0.4, high + 0.05 + 0.12 * up, 0.27), wrist = new P(s * (0.27 + 0.1 * up), high + 0.02 + (0.32 + sway) * up, 0.4 - 0.02 * up);
        bone(root, elbow, 0.04, 0.045, 4, CLAW, 0, 0.3);
        bone(elbow, wrist, 0.05, 0.035 * size, 4, CLAW, 0.1, 0.4);
        P way = new P(-s * (0.55 - 0.4 * up), 0.05 + 1.1 * up, 0.8 - 0.4 * up).unit(), side = new P(0, 1, 0).cross(way).unit().mul(s), thick = way.cross(side).unit();
        P palm = wrist.add(way.mul(0.13 * size)), open = side.mul((0.045 + 0.045 * snaps) * size);
        // The hand: a wedge
        P[] back = {wrist.add(side.mul(0.03 * size)), wrist.add(thick.mul(0.035 * size)), wrist.sub(side.mul(0.03 * size)), wrist.sub(thick.mul(0.035 * size))};
        P[] front = {palm.add(side.mul(0.085 * size)), palm.add(thick.mul(0.045 * size)), palm.sub(side.mul(0.075 * size)), palm.sub(thick.mul(0.045 * size))};
        P mid = wrist.to(palm, 0.5);
        for (int k = 0; k < 4; k++) {
            int l = (k + 1) % 4;
            face(mid, back[k], back[l], front[l], front[k], CLAW, k / 4.0, 0.1, (k + 1) / 4.0, 0.1, (k + 1) / 4.0, 0.55, k / 4.0, 0.55);
        }
        face(mid, front[0], front[1], front[2], front[3], CLAW, 0, 0.5, 0.3, 0.5, 0.3, 0.6, 0, 0.6);
        // Two fingers, bent towards each other
        for (int f = -1; f <= 1; f += 2) {
            P from = palm.add(side.mul(f * 0.045 * size)).sub(way.mul(0.015)), knuckle = palm.add(way.mul(0.085 * size)).add(open.mul(f * 1.25)), tip = palm.add(way.mul(0.17 * size)).add(open.mul(f * 0.35));
            bone(from, knuckle, 0.034 * size, 0.026 * size, 4, CLAW, 0.5, 0.75);
            bone(knuckle, tip, 0.026 * size, 0.003, 4, CLAW, 0.75, 0.98);
        }
    }

    /** @param walks 0 to 1, how much its legs go @param up 0 to 1, how far its claws are raised @param lying on its back; it still looks up here, whoever draws it turns it over */
    public ShipModel.Mesh pose(double time, double walks, double up, boolean lying) {
        mesh = new ShipModel.Mesh();
        double high = 0.2 + walks * 0.012 * Math.sin(time * 1.8) + 0.04 * up;
        shell(high);
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 3; i++) leg(s, i, high, time, walks, lying ? 1 : 0);
            claw(s, high, up, 0.5 + 0.5 * Math.sin(time * (0.15 + 0.5 * up) + s), time);
            P eye = new P(s * 0.075, high + 0.03, 0.2), end = eye.add(new P(s * 0.025, 0.1 + 0.01 * Math.sin(time * 0.2 + s), 0.035));
            bone(eye, end, 0.014, 0.011, 3, SHELL, 0.1, 0.4);
            bone(end, end.add(new P(s * 0.004, 0.04, 0.008)), 0.022, 0.012, 4, BELLY, 0.9, 0.98);
        }
        return mesh;
    }
}
