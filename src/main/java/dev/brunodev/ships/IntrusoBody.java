package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * What {@link Intruso} looks like, all three of them: a puffer, an eel and an octopus. Belly at the origin, they look along +z; on a face, the origin is the
 * middle of the head. Few faces with hard edges, as if cut with a knife; hardly anything about them is round. Bent anew for every picture. Their skin is painted by tools/IntrusoTexture. Plain Java.
 */
public final class IntrusoBody {
    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] PUFFER = {0, 0, 0.5f, 0.5f}, EEL = {0.5f, 0, 0.5f, 0.25f}, FIN = {0.5f, 0.25f, 0.5f, 0.125f}, SPARK = {0.5f, 0.375f, 0.5f, 0.125f}, ARM = {0, 0.5f, 0.5f, 0.5f},
        SUCKERS = {0.5f, 0.5f, 0.25f, 0.5f}, EYE = {0.75f, 0.5f, 0.25f, 0.25f}, OLD_EYE = {0.75f, 0.75f, 0.25f, 0.25f};

    private ShipModel.Mesh mesh;

    private static float[] uv(float[] in, double... at) {
        float[] uv = new float[8];
        for (int i = 0; i < 8; i++) uv[i] = in[i % 2] + in[2 + i % 2] * (float) Math.clamp(at[i], 0.02, 0.98);
        return uv;
    }

    /** One face that looks away from there. */
    private void face(P inside, P a, P b, P c, P d, float[] uv, boolean glows) {
        P n = c.sub(a).cross(d.sub(b)), out = a.add(b).add(c).add(d).mul(0.25).sub(inside);
        if (n.length() < 1e-9) return;
        if (n.x() * out.x() + n.y() * out.y() + n.z() * out.z() > 0) mesh.quads.add(new ShipModel.Quad(a, b, c, d, uv, n.unit(), glows));
        else mesh.quads.add(new ShipModel.Quad(d, c, b, a, new float[] {uv[6], uv[7], uv[4], uv[5], uv[2], uv[3], uv[0], uv[1]}, n.mul(-1 / n.length()), glows));
    }

    /** Thin, seen from both sides. */
    private void sheet(P a, P b, P c, P d, float[] in, boolean glows) {
        P n = c.sub(a).cross(d.sub(b)), mid = a.add(b).add(c).add(d).mul(0.25);
        if (n.length() < 1e-9) return;
        for (int s = -1; s <= 1; s += 2) face(mid.add(n.unit().mul(s * 0.1)), a, b, c, d, uv(in, 0, 0, 1, 0, 1, 1, 0, 1), glows);
    }

    /** An eyeball that looks along that way. */
    private void eye(P at, double r, P ahead, float[] skin) {
        P right = new P(0, 1, 0).cross(ahead).unit(), up = ahead.cross(right);
        int rows = 3, cols = 7;
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            double[] uv = new double[8];
            P[] p = new P[4];
            for (int k = 0; k < 4; k++) {
                double t = 1.7 * (j + (k > 1 ? 1 : 0)) / rows, a = 2 * Math.PI * (i + (k == 1 || k == 2 ? 1 : 0)) / cols;
                p[k] = at.add(ahead.mul(Math.cos(t) * r)).add(right.mul(Math.sin(t) * Math.cos(a) * r)).add(up.mul(Math.sin(t) * Math.sin(a) * r));
                uv[k * 2] = 0.5 + 0.48 * t / 1.7 * Math.cos(a);
                uv[k * 2 + 1] = 0.5 - 0.48 * t / 1.7 * Math.sin(a);
            }
            face(at, p[0], p[1], p[2], p[3], uv(skin, uv), false);
        }
    }

    /** With as many edges as that. */
    private void spike(P at, P out, double long_, double thick, int edges) {
        P side = out.cross(new P(0.3, 0.2, 1)).unit(), up = side.cross(out), tip = at.add(out.mul(long_));
        for (int i = 0; i < edges; i++) {
            double a = 2 * Math.PI * i / edges, b = 2 * Math.PI * (i + 1) / edges;
            face(at, at.add(side.mul(Math.cos(a) * thick)).add(up.mul(Math.sin(a) * thick)), at.add(side.mul(Math.cos(b) * thick)).add(up.mul(Math.sin(b) * thick)), tip, tip, uv(PUFFER, 0.1, 0.94, 0.3, 0.94, 0.2, 0.98, 0.2, 0.98), false);
        }
    }

    /** A plate of bone or skin that sticks out over an eye: from its inner end to its outer one, and forward. */
    private void brow(P a, P b, P out, P up, double thick, float[] skin, double u, double v) {
        P c = b.add(out), d = a.add(out), h = up.mul(thick), mid = a.add(b).add(c).add(d).mul(0.25).add(h.mul(0.3));
        float[] uv = uv(skin, u, v, u + 0.12, v, u + 0.12, v + 0.05, u, v + 0.05);
        face(mid, a.add(h), b.add(h), c, d, uv, false);
        face(mid, a.sub(h), b.sub(h), c, d, uv, false);
        face(mid, a.add(h), a.sub(h), d, d, uv, false);
        face(mid, b.add(h), b.sub(h), c, c, uv, false);
    }

    // ---- the puffer ----

    private void puffer(double swell, double time) {
        double w = 0.15 + 0.43 * swell, h = 0.13 + 0.45 * swell, l = 0.27 + 0.33 * swell, shakes = swell > 0.97 ? 0 : swell * 0.02 * Math.sin(time * 2.3);
        P mid = new P(0, h * (1 + 0.16 * swell), 0);
        int rows = 8, cols = 10;
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            P[] p = new P[4];
            double[] uv = new double[8];
            for (int k = 0; k < 4; k++) {
                // From the mouth to the tail, and around
                double t = Math.PI * (j + (k > 1 ? 1 : 0)) / rows, a = 2 * Math.PI * (i + (k == 1 || k == 2 ? 1 : 0)) / cols;
                p[k] = hull(mid, t, a, w + shakes, h, l, swell);
                uv[k * 2] = t / Math.PI;
                uv[k * 2 + 1] = 0.45 - 0.45 * Math.cos(a);
            }
            face(mid, p[0], p[1], p[2], p[3], uv(PUFFER, uv), false);
        }
        for (int j = 1; j < 7; j++) for (int i = 0; i < 6; i++) {
            double t = Math.PI * (j + 0.6 + 0.3 * hash(i, j)) / 8, a = 2 * Math.PI * (i + j % 2 * 0.5 + 0.35 * (hash(j, i + 9) - 0.5)) / 6;
            if (Math.abs(Math.sin(a)) > 0.55 && t < 1.15) continue;   // not in its eyes
            P at = hull(mid, t, a, w, h, l, swell), out = new P((at.x() - mid.x()) / w, (at.y() - mid.y()) / h, (at.z() - mid.z()) / l).add(new P(0, 0, -0.9 * (1 - swell))).unit();
            spike(at.sub(out.mul(0.03)), out, 0.06 + (0.13 + 0.1 * hash(i + 3, j)) * swell, 0.014 + 0.02 * swell, 3);
        }
        // Small eyes, deep under a brow
        for (int s = -1; s <= 1; s += 2) {
            double r = 0.032 + 0.02 * swell;
            P at = hull(mid, 0.85, s * 1.05, w, h, l, swell), way = new P(s * 0.8, 0.1, 0.75).unit();
            eye(at.sub(way.mul(r * 0.75)), r, way, EYE);
            P in = hull(mid, 0.6, s * 0.75, w, h, l, swell), off = hull(mid, 1.15, s * 0.85, w, h, l, swell);
            brow(in, off, way.mul(r * 1.5).add(new P(0, r * 0.4, 0)), new P(0, 1, 0), r * 0.5, PUFFER, 0.35, 0.1);
            double flap = Math.sin(time * (0.5 + swell * 1.2)) * 0.05;
            P root = hull(mid, 1.7, s * 1.65, w * 0.97, h, l, swell);
            sheet(root.add(new P(0, 0.05, 0)), root.add(new P(s * 0.13, 0.08 + flap, -0.07)), root.add(new P(s * 0.13, -0.05 + flap, -0.08)), root.add(new P(0, -0.04, 0)), FIN, false);
        }
        // A beak: four teeth that have grown together, and it does not shut
        double bite = 0.035 + 0.02 * swell, gape = 0.012 + 0.03 * swell;
        P lips = new P(0, mid.y() - 0.01, l * 0.94), front = lips.add(new P(0, 0, 0.075));
        for (int s = -1; s <= 1; s += 2) for (int k = -1; k <= 1; k += 2) {
            P in = lips.add(new P(0, s * (gape + bite), 0)), side = lips.add(new P(k * bite * 1.5, s * (gape + bite * 0.8), -0.01)), tip = front.add(new P(k * 0.004, s * gape * 0.4, 0)), edge = lips.add(new P(k * bite * 1.4, s * gape * 0.6, 0.01));
            face(lips, in, side, edge, tip, uv(PUFFER, 0.1, 0.94, 0.3, 0.94, 0.3, 0.98, 0.1, 0.98), false);
        }
        P dark = lips.add(new P(0, 0, 0.012));
        face(lips, dark.add(new P(-bite * 1.3, gape, 0)), dark.add(new P(bite * 1.3, gape, 0)), dark.add(new P(bite * 1.3, -gape, 0)), dark.add(new P(-bite * 1.3, -gape, 0)), uv(PUFFER, 0.85, 0.95, 0.95, 0.95, 0.95, 0.97, 0.85, 0.97), false);
        double wag = Math.sin(time * (0.6 + swell)) * 0.06;
        P tail = new P(0, mid.y(), -l * 0.97), top = new P(0, mid.y() + h * 0.97, -l * 0.25);
        sheet(tail.add(new P(0, 0.035, 0)), tail.add(new P(wag, 0.085, -0.15)), tail.add(new P(wag, -0.085, -0.15)), tail.add(new P(0, -0.035, 0)), FIN, false);
        sheet(top.add(new P(0, -0.01, 0.06)), top.add(new P(wag * 0.4, 0.08, -0.02)), top.add(new P(wag * 0.4, 0.06, -0.09)), top.add(new P(0, -0.02, -0.07)), FIN, false);
    }

    /** How thick it is, from the mouth to the tail. */
    private static final double[] THIN = {0.2, 0.62, 0.95, 1, 0.84, 0.6, 0.38, 0.22, 0.12}, FULL = {0.16, 0.55, 0.92, 1.06, 1, 0.94, 0.7, 0.34, 0.1};

    private static double part(double[] of, double s) {
        int i = Math.clamp((int) s, 0, of.length - 2);
        return of[i] + (of[i + 1] - of[i]) * (s - i);
    }

    /** A point of its skin. t: from the mouth to the tail; a: from the back around. */
    private static P hull(P mid, double t, double a, double w, double h, double l, double swell) {
        // Cut out of a block: thin it is all head, and full of air a sack that hangs down, never a ball
        double s = t / Math.PI * 8, dent = 0.07 * Math.sin(a * 3 + Math.round(s) * 2.6) * Math.sin(t), r = (1 - swell) * part(THIN, s) + swell * part(FULL, s) + dent, x = Math.sin(a), y = Math.cos(a);
        double sag = y < 0 ? 1 + 0.16 * swell : 1 - 0.12 * swell;
        return mid.add(new P(Math.signum(x) * Math.pow(Math.abs(x), 0.8) * r * w, Math.signum(y) * Math.pow(Math.abs(y), 0.8) * r * h * sag, Math.cos(t) * l));
    }

    // ---- tubes ----

    /** Along those points, so thick at each; the picture runs along it, and under is what looks down. */
    private void tube(P[] way, double[] thick, double flat, float[] skin, float @org.jspecify.annotations.Nullable [] under, P down) {
        int sides = 6, n = way.length;
        P[][] rings = new P[n][sides];
        for (int k = 0; k < n; k++) {
            P along = way[Math.min(n - 1, k + 1)].sub(way[Math.max(0, k - 1)]).unit(), below = down(way[k], down), side = along.cross(below).unit(), low = side.cross(along).unit();
            for (int i = 0; i < sides; i++) {
                double a = 2 * Math.PI * (i + 0.5) / sides;
                rings[k][i] = way[k].add(side.mul(Math.sin(a) * thick[k] * flat)).add(low.mul(-Math.cos(a) * thick[k]));
            }
        }
        for (int k = 0; k < n - 1; k++) for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            boolean low = under != null && i == 2;
            double u = k / (n - 1.0), w = (k + 1) / (n - 1.0), a = i / (double) sides, b = (i + 1) / (double) sides;
            float[] uv = low ? uv(under, 0, u, 0, w, 1, w, 1, u) : uv(skin, u, a, w, a, w, b, u, b);
            face(way[k].to(way[k + 1], 0.5), rings[k][i], rings[k + 1][i], rings[k + 1][j], rings[k][j], uv, false);
        }
    }

    /** Down is one way; or, for what is wrapped around the origin, towards that. */
    private static P down(P at, P down) {
        return down.length() < 0.01 ? at.mul(-1).unit() : down;
    }

    // ---- the eel ----

    private void eel(double charge, double time) {
        int n = 12;
        P[] way = new P[n];
        double[] thick = new double[n];
        for (int k = 0; k < n; k++) {
            double t = k / (n - 1.0), sway = Math.sin(time * 0.35 - t * 6.5) * (0.05 + 0.13 * t);
            thick[k] = k == 0 ? 0.034 : k == 1 ? 0.088 : k == 2 ? 0.07 : 0.098 * (1 - 0.8 * Math.pow(t, 2.2));
            way[k] = new P(sway, 0.09 + (k < 4 ? 0.05 * (4 - k) / 4 : 0) + 0.012 * Math.sin(time * 0.5 + t * 9), 0.62 - 1.3 * t);
        }
        tube(way, thick, 0.68, EEL, null, new P(0, -1, 0));
        // The long fin, on the back and under the tail
        for (int k = 3; k < n - 1; k++) for (int s = -1; s <= 1; s += 2) {
            if (s < 0 && k < 6) continue;
            // Torn
            double a = 0.03 + 0.045 * (k % 2), b = 0.03 + 0.045 * ((k + 1) % 2);
            sheet(way[k].add(new P(0, s * thick[k] * 0.9, 0)), way[k].add(new P(0, s * (thick[k] + a), -0.05)), way[k + 1].add(new P(0, s * (thick[k + 1] + b), -0.05)), way[k + 1].add(new P(0, s * thick[k + 1] * 0.9, 0)), FIN, false);
        }
        // A long head like a wedge, with the jaw hanging open and needles in it
        P nose = way[0].add(new P(0, 0.012, 0.13)), hinge = way[1].add(new P(0, -0.035, 0)), chin = way[0].add(new P(0, -0.085 - 0.02 * charge, 0.1));
        for (int s = -1; s <= 1; s += 2) {
            P cheek = way[1].add(new P(s * 0.056, -0.01, 0.02)), top = way[1].add(new P(0, 0.085, 0)), lip = nose.add(new P(s * 0.018, -0.018, 0)), jowl = hinge.add(new P(s * 0.05, -0.02, 0)), under = chin.add(new P(s * 0.016, 0, 0));
            P in = way[1];
            face(in, top, cheek, lip, nose.add(new P(0, 0.012, 0)), uv(EEL, 0, 0.1, 0, 0.3, 0.14, 0.3, 0.14, 0.1), false);
            face(in.add(new P(0, 0.1, 0)), cheek, lip, nose.add(new P(0, -0.02, 0)), hinge, uv(PUFFER, 0.86, 0.95, 0.95, 0.95, 0.95, 0.97, 0.86, 0.97), false);
            face(hinge.add(new P(0, 0.05, 0.05)), jowl, under, chin.add(new P(0, -0.016, 0)), hinge.add(new P(0, -0.06, -0.02)), uv(EEL, 0, 0.45, 0.14, 0.45, 0.14, 0.55, 0, 0.55), false);
            face(hinge.add(new P(0, -0.1, 0.05)), jowl, under, chin, hinge, uv(PUFFER, 0.86, 0.95, 0.95, 0.95, 0.95, 0.97, 0.86, 0.97), false);
            for (int k = 0; k < 4; k++) {
                double t = 0.3 + 0.22 * k;
                spike(cheek.to(lip, t), new P(-s * 0.1, -1, 0.1).unit(), 0.032 + 0.014 * hash(k, s), 0.005, 3);
                spike(jowl.to(under, t + 0.05), new P(-s * 0.1, 1, 0.15).unit(), 0.03 + 0.016 * hash(k, s + 4), 0.005, 3);
            }
            eye(way[1].add(new P(s * 0.036, 0.034, 0.05)), 0.02, new P(s * 0.9, 0.3, 0.35).unit(), EYE);
            brow(way[1].add(new P(s * 0.012, 0.062, 0.075)), way[1].add(new P(s * 0.034, 0.068, 0)), new P(s * 0.03, -0.006, 0.01), new P(0, 1, 0), 0.01, EEL, 0.02, 0.05);
        }
        if (charge < 0.08) return;
        // Sparks that jump from one part of it to another
        int sparks = 3 + (int) (9 * charge);
        for (int i = 0; i < sparks; i++) {
            double r = hash(i, (int) (time / 2)), q = hash(i + 40, (int) (time / 2));
            P a = way[2 + (int) (r * (n - 5))], b = way[2 + (int) (q * (n - 5))], out = new P(hash(i, 7 + (int) (time / 2)) - 0.5, 0.35 + 0.4 * q, 0).mul(0.12 + 0.26 * charge);
            P from = a.add(new P(0, 0.06, 0));
            for (int k = 1; k <= 5; k++) {
                double t = k / 5.0, arc = Math.sin(Math.PI * t);
                P to = a.to(b, t).add(out.mul(arc)).add(new P((hash(i * 9 + k, (int) time) - 0.5) * 0.1, 0.05 + (hash(i * 5 + k, 3 + (int) time) - 0.5) * 0.1, 0));
                P wide = new P(0, 0.004 + 0.005 * charge, 0), deep = new P(0.004 + 0.005 * charge, 0, 0);
                sheet(from.sub(wide), to.sub(wide), to.add(wide), from.add(wide), SPARK, true);
                sheet(from.sub(deep), to.sub(deep), to.add(deep), from.add(deep), SPARK, true);
                from = to;
            }
        }
    }

    private static double hash(int a, int b) {
        int n = a * 374761393 + b * 668265263;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535.0;
    }

    // ---- the octopus ----

    /** A bag of a head, bent back, that breathes. */
    private void mantle(P at, P up, P ahead, double size, double time) {
        P side = up.cross(ahead).unit();
        double breath = 1 + 0.05 * Math.sin(time * 0.18);
        int rows = 6, cols = 7;
        P mid = at.add(up.mul(size * 0.8));
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            P[] p = new P[4];
            double[] uv = new double[8];
            for (int k = 0; k < 4; k++) {
                double t = Math.PI * (j + (k > 1 ? 1 : 0)) / rows, a = 2 * Math.PI * (i + (k == 1 || k == 2 ? 1 : 0)) / cols, y = 0.5 - 0.5 * Math.cos(t);
                double r = Math.pow(Math.sin(t), 0.75) * (0.66 + 0.3 * Math.sin(y * 3.4)) * breath * (1 + 0.13 * Math.sin(a * 3 + Math.round(t * 6 / Math.PI) * 1.9)), slant = 0.3 * y * y * y;
                p[k] = at.add(up.mul(y * size * 2.05)).add(side.mul(slant * size)).add(ahead.mul(-1.15 * y * y * size + Math.cos(a) * r * size)).add(side.mul(Math.sin(a) * r * size));
                uv[k * 2] = 0.5 - 0.48 * Math.cos(a / 2 * 2);
                uv[k * 2 + 1] = 0.98 - 0.96 * y;
            }
            face(mid, p[0], p[1], p[2], p[3], uv(ARM, uv), false);
        }
        for (int s = -1; s <= 1; s += 2) {
            P eye = at.add(up.mul(size * 0.5)).add(ahead.mul(size * 0.4)).add(side.mul(s * size * 0.46)), way = ahead.mul(0.75).add(side.mul(s * 0.6)).add(up.mul(0.1)).unit();
            eye(eye, size * 0.2, way, OLD_EYE);
            // Horns of skin over them
            P root = eye.add(up.mul(size * 0.2));
            brow(root.add(side.mul(-s * size * 0.22)).sub(way.mul(size * 0.1)), root.add(side.mul(s * size * 0.16)).add(up.mul(size * 0.12)).sub(way.mul(size * 0.25)), way.mul(size * 0.34), up, size * 0.09, ARM, 0.3, 0.3);
            spike(root.add(side.mul(s * size * 0.1)).sub(way.mul(size * 0.1)), up.add(side.mul(s * 0.5)).unit(), size * 0.5, size * 0.09, 4);
        }
    }

    private void octopus(double time) {
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * (i + 0.5), n = 7;
            P[] way = new P[(int) n];
            double[] thick = new double[(int) n];
            double turn = a, x = Math.sin(a) * 0.07, z = Math.cos(a) * 0.07;
            for (int k = 0; k < n; k++) {
                double t = k / (n - 1);
                way[k] = new P(x, 0.035 + 0.09 * Math.sin(Math.PI * Math.min(1, t * 1.5)) * (1 - t) + 0.09 * t * t * Math.max(0, Math.sin(time * 0.11 + i * 1.7)), z);
                thick[k] = 0.046 * (1 - 0.86 * t);
                turn += (i % 2 == 0 ? 1 : -1) * (0.09 + 0.34 * t * t) + 0.12 * Math.sin(time * 0.13 + i * 2.1 + k * 0.5);
                x += Math.sin(turn) * 0.088;
                z += Math.cos(turn) * 0.088;
            }
            tube(way, thick, 1.1, ARM, SUCKERS, new P(0, -1, 0));
        }
        mantle(new P(0, 0.05, 0), new P(0, 1, 0), new P(0, 0, 1), 0.17, time);
    }

    /** Around somebody's head: its body before the face, the arms all the way back. */
    private void mask(double time) {
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * (i + 0.5);
            int n = 8;
            P[] way = new P[n];
            double[] thick = new double[n];
            for (int k = 0; k < n; k++) {
                double t = k / (n - 1.0), far = 0.35 + t * (2.1 + 0.2 * Math.sin(i * 2.3)), b = a + 0.5 * t * Math.sin(i * 1.9 + time * 0.05) + 0.12 * Math.sin(time * 0.21 + i + k * 0.7) * t;
                // A head is a box, not a ball
                double sx = Math.sin(far) * Math.sin(b), sy = Math.sin(far) * Math.cos(b), sz = Math.cos(far), r = 0.29 / Math.pow(Math.pow(Math.abs(sx), 5) + Math.pow(Math.abs(sy), 5) + Math.pow(Math.abs(sz), 5), 0.2);
                way[k] = new P(sx, sy, sz).mul(r);
                thick[k] = 0.05 * (1 - 0.8 * t);
            }
            tube(way, thick, 1.1, ARM, SUCKERS, new P(0, 0, 0));
        }
        mantle(new P(0, -0.07, 0.3), new P(0, 0.75, 0.55).unit(), new P(0, -0.55, 0.75).unit(), 0.17, time);
    }

    /** @param swell of the puffer, or how charged the eel is @param worn on somebody's face */
    public ShipModel.Mesh pose(int kind, double swell, boolean worn, double time) {
        mesh = new ShipModel.Mesh();
        if (kind == Intruso.PUFFER) puffer(swell, time);
        else if (kind == Intruso.EEL) eel(swell, time);
        else if (worn) mask(time);
        else octopus(time);
        return mesh;
    }
}
