package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * The {@link Mergulhador}: a suit of canvas that has stood in the water for too long, a corselet and a helmet of copper, boots and weights of lead. Behind the glass of the helmet
 * there is water, and a face pressed against it. Feet at the origin, he looks along +z. Few faces, hard edges. Painted by tools/MergulhadorTexture. Plain Java.
 */
public final class MergulhadorBody {
    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] CANVAS = {0, 0, 0.5f, 0.5f}, COPPER = {0.5f, 0, 0.5f, 0.5f}, LEAD = {0, 0.5f, 0.25f, 0.5f}, DARK = {0.25f, 0.5f, 0.25f, 0.5f}, FLESH = {0.5f, 0.5f, 0.25f, 0.5f}, FACE = {0.75f, 0.5f, 0.25f, 0.5f};

    /** @param time in ticks @param walks 0 or 1 @param holds 1: he has somebody by the shoulders @param breathes 1: at rest, on the valve @param air what he has left, 0 to 1 */
    public record Look(double time, double walks, double holds, double breathes, double air) {}

    /** Ticks from one footfall to the next. */
    static final int STRIDE = 18;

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

    private void bone(P a, P b, double ra, double rb, int sides, float[] in, double from, double to) {
        P along = b.sub(a).unit(), side = along.cross(Math.abs(along.y()) < 0.9 ? new P(0, 1, 0) : new P(1, 0, 0)).unit(), up = side.cross(along), mid = a.to(b, 0.5);
        for (int k = 0; k < sides; k++) {
            double s = 2 * Math.PI * (k + 0.5) / sides, t = 2 * Math.PI * (k + 1.5) / sides, u = k / (double) sides, w = (k + 1) / (double) sides;
            P p = side.mul(Math.cos(s)).add(up.mul(Math.sin(s))), q = side.mul(Math.cos(t)).add(up.mul(Math.sin(t)));
            face(mid, a.add(p.mul(ra)), a.add(q.mul(ra)), b.add(q.mul(rb)), b.add(p.mul(rb)), in, u, from, w, from, w, to, u, to);
        }
    }

    /** A flat end for one of those, seen from outside. */
    private void cap(P at, P out, double r, int sides, float[] in, double u, double v, double size) {
        P side = out.cross(Math.abs(out.y()) < 0.9 ? new P(0, 1, 0) : new P(1, 0, 0)).unit(), up = side.cross(out.unit());
        for (int k = 0; k < sides; k++) {
            double s = 2 * Math.PI * (k + 0.5) / sides, t = 2 * Math.PI * (k + 1.5) / sides;
            P a = at.add(side.mul(Math.cos(s) * r)).add(up.mul(Math.sin(s) * r)), b = at.add(side.mul(Math.cos(t) * r)).add(up.mul(Math.sin(t) * r));
            face(at.sub(out), at, a, b, b, in, u, v, u - Math.cos(s) * size, v - Math.sin(s) * size, u - Math.cos(t) * size, v - Math.sin(t) * size, u - Math.cos(t) * size, v - Math.sin(t) * size);
        }
    }

    /** Corners around that point; uneven. */
    private static P[] ring(P at, double wide, double deep, int n, double rough, int seed) {
        P[] p = new P[n];
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * (i + 0.5) / n, r = 1 + rough * Math.sin(i * 2.7 + seed * 1.9);
            p[i] = at.add(new P(Math.sin(a) * wide * r, rough * 0.35 * Math.sin(i * 1.7 + seed), Math.cos(a) * deep * r));
        }
        return p;
    }

    private void loft(P[] a, P[] b, float[] in, double from, double to) {
        P mid = new P(0, 0, 0);
        int n = a.length;
        for (P p : a) mid = mid.add(p.mul(0.5 / n));
        for (P p : b) mid = mid.add(p.mul(0.5 / n));
        for (int i = 0; i < n; i++) {
            int k = (i + 1) % n;
            face(mid, a[i], a[k], b[k], b[i], in, i / (double) n, from, (i + 1) / (double) n, from, (i + 1) / (double) n, to, i / (double) n, to);
        }
    }

    /** A box between two of its corners, narrower on top. */
    private void block(P lo, P hi, double taper, float[] in) {
        P mid = lo.to(hi, 0.5);
        P[] c = new P[8];
        for (int i = 0; i < 8; i++) {
            P p = new P((i & 1) == 0 ? lo.x() : hi.x(), (i & 2) == 0 ? lo.y() : hi.y(), (i & 4) == 0 ? lo.z() : hi.z());
            c[i] = (i & 2) == 0 ? p : new P(mid.x() + (p.x() - mid.x()) * taper, p.y(), mid.z() + (p.z() - mid.z()) * taper);
        }
        int[][] sides = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 5, 7, 3}, {2, 3, 7, 6}, {0, 1, 5, 4}};
        for (int[] s : sides) face(mid, c[s[0]], c[s[1]], c[s[2]], c[s[3]], in, 0.05, 0.95, 0.95, 0.95, 0.95, 0.05, 0.05, 0.05);
    }

    /** Heavy: the whole of him leans over the foot that stands. */
    private static double sway(Look l) {
        return l.walks * 0.075 * Math.cos(l.time * Math.PI / STRIDE);
    }

    /** The middle of his helmet. */
    private static P head(Look l) {
        double gasp = l.breathes == 1 ? 0.02 * Math.sin(l.time * 0.08) : (0.02 + 0.03 * (1 - l.air)) * Math.sin(l.time * 0.16);
        return new P(sway(l) * 1.2, 1.74 + gasp - 0.08 * l.breathes, 0.13 + 0.12 * l.holds + 0.05 * l.breathes);
    }

    public ShipModel.Mesh pose(Look l) {
        mesh = new ShipModel.Mesh();
        double sway = sway(l), step = l.time * Math.PI / STRIDE;
        P hip = new P(sway, 0.93, -0.02), belly = new P(sway, 1.12, 0.03), chest = new P(sway * 1.1, 1.36, 0.05), head = head(l);
        // Boots of lead, one after the other
        for (int s = -1; s <= 1; s += 2) {
            double phase = Math.sin(step + (s > 0 ? 0 : Math.PI)), lift = l.walks * 0.13 * Math.max(0, Math.cos(step + (s > 0 ? 0 : Math.PI))), ahead = l.walks * 0.2 * phase;
            P foot = new P(s * 0.19, lift, ahead), ankle = foot.add(new P(0, 0.24, -0.04)), knee = new P(s * 0.2 + sway * 0.5, 0.56 + lift * 0.6, ahead * 0.6 + 0.09);
            block(foot.add(new P(-0.12, 0, -0.17)), foot.add(new P(0.12, 0.09, 0.23)), 1, LEAD);
            block(foot.add(new P(-0.105, 0.09, -0.15)), foot.add(new P(0.105, 0.25, 0.16)), 0.72, LEAD);
            bone(ankle, knee, 0.105, 0.135, 6, CANVAS, 0.98, 0.7);
            bone(knee.add(new P(0, -0.03, 0)), new P(s * 0.14 + sway, 0.96, -0.01), 0.13, 0.17, 6, CANVAS, 0.7, 0.45);
            bone(ankle.add(new P(0, 0.03, 0)), ankle.add(new P(0, 0.075, 0.005)), 0.122, 0.122, 6, DARK, 0.1, 0.3);
        }
        // The suit, sagging over the belt as if there were nobody in it
        P[] a = ring(hip.add(new P(0, -0.12, 0)), 0.25, 0.2, 7, 0.07, 1), b = ring(hip.add(new P(0, 0.03, 0.02)), 0.31, 0.27, 7, 0.09, 2), c = ring(belly.add(new P(0, 0.02, 0)), 0.27, 0.215, 7, 0.06, 3), d = ring(chest, 0.31, 0.22, 7, 0.05, 4);
        loft(a, b, CANVAS, 0.9, 0.7);
        loft(b, c, CANVAS, 0.7, 0.45);
        loft(c, d, CANVAS, 0.45, 0.15);
        loft(ring(belly.add(new P(0, -0.05, 0)), 0.3, 0.245, 7, 0.06, 3), ring(belly.add(new P(0, 0.02, 0)), 0.285, 0.23, 7, 0.06, 3), DARK, 0.1, 0.4);
        // Weights before and behind, on their straps
        block(new P(sway - 0.13, 1.1, 0.24), new P(sway + 0.13, 1.33, 0.33), 0.85, LEAD);
        block(new P(sway - 0.14, 1.08, -0.31), new P(sway + 0.14, 1.36, -0.2), 0.85, LEAD);
        // The corselet: a plate like a yoke, and the bolts that hold it
        P[] e = ring(chest.add(new P(0, 0.0, 0.01)), 0.38, 0.29, 8, 0.03, 5), f = ring(chest.add(new P(0, 0.1, 0.01)), 0.34, 0.26, 8, 0.03, 5), g = ring(chest.add(new P(0, 0.17, 0.02)), 0.19, 0.19, 8, 0, 6);
        loft(e, f, COPPER, 0.95, 0.8);
        loft(f, g, COPPER, 0.8, 0.62);
        for (int i = 0; i < 8; i += 2) block(e[i].add(new P(-0.022, 0.02, -0.022)), e[i].add(new P(0.022, 0.075, 0.022)), 0.8, LEAD);
        // The helmet: dented, with a collar, wider than high
        P[][] h = {ring(head.add(new P(0, -0.25, -0.02)), 0.2, 0.2, 8, 0, 1), ring(head.add(new P(0, -0.17, -0.01)), 0.255, 0.255, 8, 0.02, 2), ring(head.add(new P(0, 0.02, 0)), 0.285, 0.275, 8, 0.035, 3), ring(head.add(new P(0, 0.18, -0.01)), 0.225, 0.22, 8, 0.05, 4), ring(head.add(new P(0.01, 0.26, -0.02)), 0.09, 0.09, 8, 0.05, 5)};
        double[] v = {0.6, 0.48, 0.3, 0.12, 0.02};
        for (int i = 0; i + 1 < h.length; i++) loft(h[i], h[i + 1], COPPER, v[i], v[i + 1]);
        cap(head.add(new P(0.01, 0.262, -0.02)), new P(0, 1, 0), 0.09, 8, COPPER, 0.5, 0.1, 0.08);
        loft(ring(head.add(new P(0, -0.27, -0.02)), 0.235, 0.235, 8, 0, 1), ring(head.add(new P(0, -0.21, -0.02)), 0.235, 0.235, 8, 0, 1), COPPER, 0.99, 0.9);
        // Windows: one before, one on each side, one above it, each with bars
        P front = head.add(new P(0, -0.005, 0.245)), out = new P(0, 0, 1);
        if (l.holds == 0) {
            bone(front, front.add(new P(0, 0, 0.075)), 0.165, 0.155, 8, COPPER, 0.95, 0.75);
            rim(front.add(new P(0, 0, 0.075)), 0.155, 0.118, 8);
            for (double x : new double[] {-0.045, 0.045}) bone(front.add(new P(x, -0.12, 0.075)), front.add(new P(x, 0.12, 0.075)), 0.011, 0.011, 3, DARK, 0.1, 0.9);
        } else {
            // It stands open, on its hinge
            bone(front, front.add(new P(0, 0, 0.045)), 0.165, 0.158, 8, COPPER, 0.95, 0.75);
            rim(front.add(new P(0, 0, 0.045)), 0.158, 0.118, 8);
            P hinge = front.add(new P(-0.17, 0, 0.05)), lid = hinge.add(new P(-0.07, 0, 0.15));
            bone(lid.add(new P(-0.02, 0, -0.01)), lid.add(new P(0.02, 0, 0.01)), 0.155, 0.155, 8, COPPER, 0.95, 0.8);
            cap(lid.add(new P(-0.021, 0, -0.01)), new P(-0.9, 0, -0.42), 0.155, 8, COPPER, 0.5, 0.5, 0.2);
            cap(lid.add(new P(0.021, 0, 0.01)), new P(0.9, 0, 0.42), 0.155, 8, DARK, 0.5, 0.5, 0.3);
        }
        for (int s = -1; s <= 1; s += 2) {
            P w = head.add(new P(s * 0.25, 0.0, 0.02));
            bone(w, w.add(new P(s * 0.055, 0, 0)), 0.115, 0.105, 7, COPPER, 0.95, 0.75);
            cap(w.add(new P(s * 0.055, 0, 0)), new P(s, 0, 0), 0.085, 7, DARK, 0.5, 0.5, 0.3);
            rim(w.add(new P(s * 0.056, 0, 0)), new P(s, 0, 0), 0.105, 0.08, 7);
        }
        // Where the hose comes in, and a valve that nobody turns any more
        bone(head.add(new P(0, -0.08, -0.22)), head.add(new P(0, -0.12, -0.44)), 0.06, 0.045, 6, COPPER, 0.95, 0.7);
        bone(head.add(new P(0.17, -0.12, -0.17)), head.add(new P(0.23, -0.14, -0.28)), 0.035, 0.05, 5, LEAD, 0.1, 0.6);
        arms(l, chest, sway);
        // Weed, that grows on all of it
        for (int i = 0; i < 9; i++) {
            P at = i < 4 ? h[1][i * 2].add(new P(0, 0.01, 0)) : i < 7 ? e[(i * 3) % 8] : b[(i * 5) % 7];
            double len = 0.16 + 0.05 * (i * 7 % 4), sw = 0.03 * Math.sin(l.time * 0.07 + i * 2);
            P mid = new P(sway, at.y(), 0), away = at.sub(mid).unit(), side = away.cross(new P(0, 1, 0)).unit().mul(0.028), tip = at.add(away.mul(0.035)).add(new P(sw, -len, sw * 0.5));
            face(mid, at.add(side).add(away.mul(0.015)), at.sub(side).add(away.mul(0.015)), tip, tip, DARK, 0.1, 0.55, 0.4, 0.55, 0.25, 0.98, 0.25, 0.98);
        }
        return mesh;
    }

    private void rim(P at, double outer, double inner, int sides) {
        rim(at, new P(0, 0, 1), outer, inner, sides);
    }

    private void rim(P at, P out, double outer, double inner, int sides) {
        P side = out.cross(new P(0, 1, 0)).unit(), up = side.cross(out);
        for (int k = 0; k < sides; k++) {
            double s = 2 * Math.PI * (k + 0.5) / sides, t = 2 * Math.PI * (k + 1.5) / sides;
            P a = side.mul(Math.cos(s)).add(up.mul(Math.sin(s))), b = side.mul(Math.cos(t)).add(up.mul(Math.sin(t)));
            face(at.sub(out), at.add(a.mul(outer)), at.add(b.mul(outer)), at.add(b.mul(inner)), at.add(a.mul(inner)), COPPER, k / 8.0, 0.75, (k + 1) / 8.0, 0.75, (k + 1) / 8.0, 0.68, k / 8.0, 0.68);
        }
    }

    private void arms(Look l, P chest, double sway) {
        for (int s = -1; s <= 1; s += 2) {
            P shoulder = chest.add(new P(s * 0.31, 0.02, 0)), elbow, hand;
            double swing = 0.05 * Math.sin(l.time * 0.09 + s);
            if (l.holds == 1) {
                elbow = shoulder.add(new P(s * 0.13, -0.12, 0.27));
                hand = new P(s * 0.17, 1.5 + 0.01 * Math.sin(l.time * 0.7), 0.7);
            } else if (l.breathes == 1) {
                elbow = shoulder.add(new P(s * 0.05, -0.33, 0.02));
                hand = elbow.add(new P(-s * 0.02, -0.34, 0.06));
            } else {
                // One held out before him, as one feels for a wall; the other hangs
                elbow = s > 0 ? shoulder.add(new P(0.08, -0.2, 0.2)) : shoulder.add(new P(-0.09, -0.32, -0.02 + swing));
                hand = s > 0 ? elbow.add(new P(-0.06, 0.05 + swing, 0.36)) : elbow.add(new P(0.01, -0.33, 0.1 + swing));
            }
            bone(shoulder.add(new P(-s * 0.05, 0.02, 0)), elbow, 0.13, 0.095, 6, CANVAS, 0.15, 0.5);
            bone(elbow, hand, 0.105, 0.08, 6, CANVAS, 0.5, 0.8);
            P along = hand.sub(elbow).unit(), across = along.cross(new P(s, 0, 0.2)).unit();
            bone(hand.sub(along.mul(0.03)), hand.add(along.mul(0.02)), 0.095, 0.095, 6, DARK, 0.1, 0.4);
            // The gloves have burst: fingers too long, and too white
            P palm = hand.add(along.mul(0.1));
            bone(hand, palm, 0.055, 0.065, 4, FLESH, 0.05, 0.3);
            for (int i = 0; i < 4; i++) {
                P root = palm.add(across.mul((i - 1.5) * 0.034)), bend = root.add(along.mul(0.09)).add(new P(-s * 0.025, 0, 0)), tip = bend.add(along.mul(0.075)).add(new P(-s * 0.05, -0.03 - 0.01 * i, 0));
                bone(root, bend, 0.02, 0.016, 3, FLESH, 0.3, 0.6);
                bone(bend, tip, 0.016, 0.004, 3, FLESH, 0.6, 0.95);
            }
        }
    }

    /** What one sees even in the dark: the face behind the glass; and what comes out of there when he drinks somebody's breath. */
    public ShipModel.Mesh glow(Look l) {
        mesh = new ShipModel.Mesh();
        P head = head(l), front = head.add(new P(0, -0.005, 0.245));
        if (l.holds == 0) {
            // It rises to the glass and sinks away from it, with every breath
            P at = front.add(new P(0, 0, 0.055));
            double near = 0.42 + 0.05 * Math.sin(l.time * 0.08), drift = 0.05 * Math.sin(l.time * 0.031);
            cap(at, new P(0, 0, 1), 0.12, 8, FACE, 0.5 + drift, 0.5, near);
        } else {
            cap(front.add(new P(0, 0, 0.02)), new P(0, 0, 1), 0.12, 8, DARK, 0.5, 0.5, 0.3);
            // A throat with nothing around it
            double suck = 0.012 * Math.sin(l.time * 0.8);
            P[] at = {front.add(new P(0, 0, 0.02)), front.add(new P(0.01, -0.035, 0.09)), front.add(new P(0, -0.02, 0.17))};
            bone(at[0], at[1], 0.07, 0.05 + suck, 6, FLESH, 0.9, 0.5);
            bone(at[1], at[2], 0.05 + suck, 0.095 - suck, 6, FLESH, 0.5, 0.1);
            cap(at[2].add(new P(0, 0, -0.012)), new P(0, 0, 1), 0.09 - suck, 6, DARK, 0.5, 0.2, 0.15);
            for (int i = 0; i < 6; i++) {
                double a = Math.PI * i / 3 + 0.3;
                P root = at[2].add(new P(Math.cos(a) * 0.085, Math.sin(a) * 0.085, 0));
                bone(root, root.add(new P(-Math.cos(a) * 0.03, -Math.sin(a) * 0.03, 0.05)), 0.014, 0.002, 3, FACE, 0.0, 0.05);
            }
        }
        return mesh;
    }

    /** The loose end of his hose, upwards from the origin along the hose. */
    public ShipModel.Mesh coupling() {
        mesh = new ShipModel.Mesh();
        bone(new P(0, -0.02, 0), new P(0, 0.09, 0), 0.075, 0.075, 6, COPPER, 0.95, 0.7);
        bone(new P(0, 0.09, 0), new P(0, 0.17, 0), 0.06, 0.045, 6, COPPER, 0.7, 0.5);
        cap(new P(0, -0.02, 0), new P(0, -1, 0), 0.075, 6, DARK, 0.5, 0.3, 0.2);
        return mesh;
    }
}
