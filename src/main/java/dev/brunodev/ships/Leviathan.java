package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The body of the huge thing below the ship, see {@link Grande}: along z, its snout at +32. It has a skin of its own, painted by tools/LeviathanTexture.
 * The upper head and the jaw turn around a hinge, with cheeks of skin between them, and the rest of it bends as it swims.
 */
public final class Leviathan {
    /** How much bigger than here it is in the world, and how far its snout is from its middle there. */
    public static final double SIZE = 1.2, SNOUT = 32 * SIZE;
    /** How fast its tail swings, in radians per tick: whole rounds a day. */
    public static final double BEAT = 2 * Math.PI * 600 / 24000;
    private static final int BODY = 0, HEAD = 1, JAW = 2;
    private static final double HINGE_Y = 0.2, HINGE_Z = 9.5;
    /** How far they open, in degrees. */
    private static final double UP = 24, DOWN = 36;

    // z, half width, height over and below the middle, height of the middle
    private static final double[][] TRUNK = {{-32, 0.3, 0.7, 0.6, 0.3}, {-29, 0.65, 1.15, 0.95, 0.2}, {-24, 1.4, 1.9, 1.6, 0.1}, {-18, 2.6, 2.8, 2.4, 0}, {-12, 3.8, 3.8, 3.3, 0}, {-5, 5, 4.7, 4.3, 0}, {2, 5.7, 5.2, 4.9, 0}, {8, 5.6, 5.1, 4.8, 0}, {12, 5, 4.5, 4.3, 0}};
    // z, half width, height, height of the edge of the mouth
    private static final double[][] SKULL = {{8.5, 5.5, 5.1, 0.3}, {13, 5.4, 4.8, 0.2}, {18, 5, 4.1, 0.1}, {23, 4.2, 3, 0}, {27, 3.3, 2.2, 0.1}, {30, 2.2, 1.6, 0.25}, {32, 0.8, 0.8, 0.4}};
    private static final double[][] CHIN = {{8.5, 5.35, 4.8, 0.1}, {13, 5.1, 4, 0}, {18, 4.6, 3, 0}, {23, 3.8, 2.2, 0}, {27, 2.9, 1.6, 0.1}, {30, 1.8, 1.1, 0.25}, {31.4, 0.6, 0.5, 0.4}};

    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] SKIN = {0, 0, 1, 0.5f}, MOUTH = {0, 0.5f, 0.25f, 0.5f}, FIN = {0.25f, 0.5f, 0.5f, 0.5f}, EYE = {0.75f, 0.5f, 0.125f, 0.25f}, TOOTH = {0.875f, 0.5f, 0.0625f, 0.25f},
        SPARK = {0.9375f, 0.5f, 0.0625f, 0.125f}, SHELL = {0.9375f, 0.625f, 0.0625f, 0.125f};

    /** A corner: where, on which part, and where in the picture. */
    private record V(P at, int part, float u, float v) {}

    private final List<V[]> faces = new ArrayList<>();
    private final List<Boolean> glows = new ArrayList<>();
    private final Random random = new Random(41);

    public Leviathan() {
        trunk();
        head(SKULL, HEAD, 1);
        head(CHIN, JAW, -1);
        cheeks();
        teeth(SKULL, HEAD, -1);
        teeth(CHIN, JAW, 1);
        eyes();
        sail();
        for (int s = -1; s <= 1; s += 2) {
            fin(new P(s * 4.6, -2.4, 4), new P(s * 14, -5.6, -7), 6.4, 1.2, 0.5);
            fin(new P(s * 2.6, -2, -13), new P(s * 6.6, -4, -19), 3, 0.7, 0.3);
            fin(new P(s * 0.1, 0.35, -30), new P(s * 8, 0.9, -37), 4.6, 0.9, 0.35);
        }
        growths();
    }

    // ---- building it ----

    private static double[] at(double[][] cuts, double z) {
        int i = 0;
        while (i < cuts.length - 2 && z > cuts[i + 1][0]) i++;
        double t = Math.clamp((z - cuts[i][0]) / (cuts[i + 1][0] - cuts[i][0]), 0, 1);
        double[] out = new double[cuts[0].length];
        // Through the points without corners
        for (int k = 0; k < out.length; k++) {
            double a = cuts[Math.max(i - 1, 0)][k], b = cuts[i][k], c = cuts[i + 1][k], d = cuts[Math.min(i + 2, cuts.length - 1)][k];
            out[k] = 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
        }
        out[0] = z;
        return out;
    }

    private static V v(P at, int part, float[] in, double u, double v) {
        return new V(at, part, in[0] + in[2] * (float) Math.clamp(u, 0.004, 0.996), in[1] + in[3] * (float) Math.clamp(v, 0.004, 0.996));
    }

    private static V skin(P at, int part, double around) {
        return v(at, part, SKIN, (at.z() + 32) / 64, around);
    }

    /** One face, that looks away from there. */
    private void face(P inside, boolean glow, V a, V b, V c, V d) {
        P n = c.at.sub(a.at).cross(d.at.sub(b.at)), mid = a.at.add(b.at).add(c.at).add(d.at).mul(0.25);
        boolean out = dot(n, mid.sub(inside)) > 0;
        faces.add(out ? new V[] {a, b, c, d} : new V[] {d, c, b, a});
        glows.add(glow);
    }

    private static double dot(P a, P b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z();
    }

    /** Uneven, as skin over bones is. */
    private static double lumps(double z, double a) {
        return 1 + 0.022 * Math.sin(z * 1.7 + 3 * Math.sin(a * 2)) + 0.016 * Math.sin(z * 0.9 - a * 5) + 0.012 * Math.sin(z * 3.1 + a * 9);
    }

    /** On the trunk. a: 0 is the back, half a turn the belly */
    private static P trunk(double z, double a) {
        double[] c = at(TRUNK, z);
        double s = Math.sin(a), k = Math.cos(a), r = lumps(z, a);
        double spine = 0.35 * Math.pow(Math.max(0, k), 14) * (0.5 + 0.5 * Math.cos(z * 2.4)) * Math.min(1, c[1] / 3);
        return new P(Math.signum(s) * Math.pow(Math.abs(s), 0.88) * c[1] * r, c[4] + Math.signum(k) * Math.pow(Math.abs(k), 0.92) * (k > 0 ? c[2] : c[3]) * r + spine, z);
    }

    private void trunk() {
        int n = 30;
        for (double z = -32; z < 12; z++) for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n, b = (i + 1) * 2 * Math.PI / n;
            face(new P(0, at(TRUNK, z)[4], z + 0.5), false, skin(trunk(z, a), BODY, around(a)), skin(trunk(z + 1, a), BODY, around(a)), skin(trunk(z + 1, b), BODY, around(b)), skin(trunk(z, b), BODY, around(b)));
        }
        // The throat: from the lips of the trunk inwards, narrower and narrower
        for (int k = 0; k < 6; k++) for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n, b = (i + 1) * 2 * Math.PI / n, r = 1 - k / 6.0, q = 1 - (k + 1) / 6.0, z = 12 - k * 2, y = 12 - (k + 1) * 2;
            V p0 = gullet(a, r, z, k), p1 = gullet(b, r, z, k), p2 = gullet(b, q, y, k + 1), p3 = gullet(a, q, y, k + 1);
            // Seen from within
            P mid = p0.at.add(p2.at).mul(0.5);
            face(new P(mid.x() * 2, mid.y() * 2, mid.z() - 3), false, p0, p1, p2, p3);
        }
    }

    private static V gullet(double a, double r, double z, int k) {
        P at = trunk(12, a);
        return v(new P(at.x() * r * 0.99, at.y() * r * 0.99, z), BODY, MOUTH, a / 2 / Math.PI * 4 % 1, 0.45 + k * 0.09);
    }

    private static double around(double a) {
        double t = a / Math.PI;
        return t > 1 ? 2 - t : t;
    }

    /** On the skull (up: 1) or the chin (-1). t: -1 to 1, from one edge of the mouth over the top to the other */
    private static P bone(double[][] cuts, int up, double z, double t) {
        double[] c = at(cuts, z);
        double a = t * Math.PI / 2, k = Math.cos(a), r = lumps(z, a + up);
        double brow = up < 0 ? 0 : 0.75 * Math.exp(-Math.pow((z - 20.5) / 2.6, 2) - Math.pow((Math.abs(t) - 0.52) / 0.13, 2)), nose = up < 0 ? 0 : 0.35 * Math.exp(-t * t * 40) * Math.exp(-Math.pow((z - 25) / 5, 2));
        return new P(Math.signum(t) * Math.pow(Math.abs(Math.sin(a)), 0.8) * c[1] * r, c[3] + up * (Math.pow(k, 0.85) * c[2] * r + brow + nose), z);
    }

    private void head(double[][] cuts, int part, int up) {
        double from = cuts[0][0], to = cuts[cuts.length - 1][0];
        int m = 26, n = 20, w = 8;
        for (int j = 0; j < m; j++) {
            double z = from + (to - from) * j / m, y = from + (to - from) * (j + 1) / m, edge = at(cuts, z)[3];
            for (int i = 0; i < n; i++) {
                double t = -1 + 2.0 * i / n, s = -1 + 2.0 * (i + 1) / n;
                face(new P(0, edge, (z + y) / 2), false, hide(cuts, part, up, z, t), hide(cuts, part, up, y, t), hide(cuts, part, up, y, s), hide(cuts, part, up, z, s));
            }
            for (int i = 0; i < w; i++) {
                double t = -1 + 2.0 * i / w, s = -1 + 2.0 * (i + 1) / w;
                face(new P(0, edge + up * 20, (z + y) / 2), false, roof(cuts, part, up, z, t), roof(cuts, part, up, y, t), roof(cuts, part, up, y, s), roof(cuts, part, up, z, s));
            }
        }
        // The very tip
        for (int i = 0; i < n; i++) {
            double t = -1 + 2.0 * i / n, s = -1 + 2.0 * (i + 1) / n;
            V tip = skin(new P(0, at(cuts, to)[3] + up * 0.2, to + 0.25), part, up > 0 ? 0.3 : 0.8);
            face(new P(0, at(cuts, to)[3], to - 2), false, hide(cuts, part, up, to, t), tip, tip, hide(cuts, part, up, to, s));
        }
    }

    private static V hide(double[][] cuts, int part, int up, double z, double t) {
        return skin(bone(cuts, up, z, t), part, up > 0 ? Math.abs(t) * 0.5 : 1 - Math.abs(t) * 0.5);
    }

    /** The inside of the mouth, hollowed out. */
    private static V roof(double[][] cuts, int part, int up, double z, double t) {
        double[] c = at(cuts, z);
        double x = bone(cuts, up, z, 1).x() * t;
        return v(new P(x, c[3] + up * 0.55 * c[2] * (1 - t * t), z), part, MOUTH, 0.5 + t * 0.5, 0.42 * (31 - z) / 22);
    }

    /** Skin between the jaws, in the corners of the mouth: it stretches when they open. */
    private void cheeks() {
        for (int s = -1; s <= 1; s += 2) for (int j = 0; j < 7; j++) {
            double z = 8.5 + j, y = z + 1;
            // Cut in, the farther to the front the more
            for (int side = 0; side < 2; side++) {
                V a = v(bone(SKULL, 1, z, s), HEAD, MOUTH, j / 7.0, 0.1), b = v(bone(SKULL, 1, y, s), HEAD, MOUTH, (j + 1) / 7.0, 0.1), c = v(bone(CHIN, -1, y, s), JAW, MOUTH, (j + 1) / 7.0, 0.4), d = v(bone(CHIN, -1, z, s), JAW, MOUTH, j / 7.0, 0.4);
                if (j == 6) c = v(bone(CHIN, -1, z, s), JAW, MOUTH, (j + 1) / 7.0, 0.4);
                // The mouth is shut here, and the face has no height yet: it is turned by hand
                boolean flip = s > 0 == (side == 0);
                faces.add(flip ? new V[] {a, b, c, d} : new V[] {d, c, b, a});
                glows.add(false);
            }
        }
    }

    // ---- what is on it ----

    /** A spike of four sides, bent at half its length. */
    private void spike(P foot, P bend, P tip, double r, int part, float[] in) {
        P along = tip.sub(foot).unit(), x = along.cross(Math.abs(along.y()) > 0.8 ? new P(0, 0, 1) : new P(0, 1, 0)).unit(), y = along.cross(x).unit();
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2, b = a + Math.PI / 2;
            P p = x.mul(Math.cos(a)).add(y.mul(Math.sin(a))), q = x.mul(Math.cos(b)).add(y.mul(Math.sin(b)));
            face(foot.add(bend).mul(0.5), false, v(foot.add(p.mul(r)), part, in, 0, 0), v(foot.add(q.mul(r)), part, in, 1, 0), v(bend.add(q.mul(r * 0.7)), part, in, 1, 0.5), v(bend.add(p.mul(r * 0.7)), part, in, 0, 0.5));
            V end = v(tip, part, in, 0.5, 1);
            face(bend.sub(along.mul(0.3)), false, v(bend.add(p.mul(r * 0.7)), part, in, 0, 0.5), v(bend.add(q.mul(r * 0.7)), part, in, 1, 0.5), end, end);
        }
    }

    /** Long and short ones, none quite straight. up: which way they point */
    private void teeth(double[][] cuts, int part, int up) {
        double end = cuts[cuts.length - 1][0] - 0.6;
        for (int s = -1; s <= 1; s += 2) for (double z = up > 0 ? 13.2 : 12.6; z < end; z += 0.75 + random.nextDouble() * 0.45) {
            double[] c = at(cuts, z);
            double x = bone(cuts, -up, z, 1).x() - (up > 0 ? 0.55 : 0.2), l = 0.8 + 0.7 * random.nextDouble() + (random.nextInt(4) == 0 ? 1.5 : 0) + (z > 25 ? 0.5 : 0);
            // Those below must not come out of the snout
            if (up > 0) l = Math.min(l * 0.9, 0.62 * at(SKULL, Math.min(z, 32))[2]);
            P foot = new P(s * x, c[3] - up * 0.25, z), tip = new P(s * (x - 0.25 * l * random.nextDouble()), c[3] + up * l, z - 0.35 * l + 0.3 * random.nextDouble());
            spike(foot, new P(s * (x + 0.04), c[3] + up * l * 0.5, z - 0.1 * l + 0.1), tip, 0.13 + l * 0.085, part, TOOTH);
        }
    }

    private void eyes() {
        for (int s = -1; s <= 1; s += 2) {
            eye(19.6, s * 0.72, 0.95);
            eye(16.4, s * 0.62, 0.42);
        }
    }

    private void eye(double z, double t, double r) {
        P at = bone(SKULL, 1, z, t), in = new P(0, 0.5, z), out = at.sub(in).unit(), ahead = bone(SKULL, 1, z + 0.5, t).sub(bone(SKULL, 1, z - 0.5, t)).unit(), up = out.cross(ahead).unit();
        out = ahead.cross(up).unit();
        if (dot(out, at.sub(in)) < 0) out = out.mul(-1);
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n, b = (i + 1) * 2 * Math.PI / n;
            P p = ahead.mul(Math.cos(a)).add(up.mul(Math.sin(a))), q = ahead.mul(Math.cos(b)).add(up.mul(Math.sin(b)));
            // A rim of thick skin, and the ball in it
            P o = at.sub(out.mul(0.35)), h = at.add(out.mul(r * 0.32));
            face(o, false, skin(o.add(p.mul(r * 1.65)), HEAD, 0.03), skin(o.add(q.mul(r * 1.65)), HEAD, 0.03), skin(h.add(q.mul(r * 1.12)), HEAD, 0.1), skin(h.add(p.mul(r * 1.12)), HEAD, 0.1));
            double[] lift = {0.1, 0.42, 0.55}, wide = {1.14, 0.7, 0};
            for (int k = 0; k < 2; k++) {
                P low = at.add(out.mul(r * lift[k])), high = at.add(out.mul(r * lift[k + 1]));
                double w = wide[k], e = wide[k + 1];
                face(at.sub(out), true, v(low.add(p.mul(r * w)), HEAD, EYE, 0.5 + 0.43 * w * Math.cos(a), 0.5 + 0.43 * w * Math.sin(a)), v(low.add(q.mul(r * w)), HEAD, EYE, 0.5 + 0.43 * w * Math.cos(b), 0.5 + 0.43 * w * Math.sin(b)),
                    v(high.add(q.mul(r * e)), HEAD, EYE, 0.5 + 0.43 * e * Math.cos(b), 0.5 + 0.43 * e * Math.sin(b)), v(high.add(p.mul(r * e)), HEAD, EYE, 0.5 + 0.43 * e * Math.cos(a), 0.5 + 0.43 * e * Math.sin(a)));
            }
        }
    }

    private static double sail(double z) {
        double t = (z + 24) / 31;
        return 4.6 * Math.pow(Math.max(0, Math.sin(Math.PI * Math.pow(t, 1.25))), 0.7) * (0.85 + 0.15 * Math.sin(z * 5.3));
    }

    /** Spines along its back with torn skin between them. */
    private void sail() {
        double step = 1.55;
        for (double z = -23; z < 6; z += step) {
            P a = trunk(z, 0), b = trunk(z + step, 0);
            double h = sail(z), g = sail(z + step);
            double u = (z + 24) / 31, w = (z + step + 24) / 31;
            V p = v(a.sub(new P(0, 0.3, 0)), BODY, FIN, u, 0), q = v(b.sub(new P(0, 0.3, 0)), BODY, FIN, w, 0), r = v(b.add(new P(0, g, -g * 0.45)), BODY, FIN, w, 1), o = v(a.add(new P(0, h, -h * 0.45)), BODY, FIN, u, 1);
            face(new P(-9, a.y(), z), false, p, q, r, o);
            face(new P(9, a.y(), z), false, p, q, r, o);
            spike(a.sub(new P(0, 0.3, 0)), a.add(new P(0, h * 0.55, -h * 0.2)), a.add(new P(0, h * 1.12, -h * 0.55)), 0.2, BODY, TOOTH);
        }
    }

    /** A blade from there to there, thin at its edges, torn behind. */
    private void fin(P root, P tip, double wide, double narrow, double thick) {
        int n = 9;
        for (int i = 0; i < n; i++) {
            V[] a = rib(root, tip, wide, narrow, thick, i / (double) n), b = rib(root, tip, wide, narrow, thick, (i + 1) / (double) n);
            P mid = a[1].at.add(b[4].at).mul(0.5);
            for (int k = 0; k < 3; k++) if (k != 1) face(mid, false, a[k], a[k + 1], b[k + 1], b[k]);
            face(mid, false, a[0], a[3], b[3], b[0]);
            face(mid, false, a[3], a[4], b[4], b[3]);
            face(new P(mid.x(), mid.y() - 5, mid.z()), false, a[1], a[2], b[2], b[1]);
        }
    }

    /** Leading edge, upper side, trailing edge, then the leading edge below. */
    private static V[] rib(P root, P tip, double wide, double narrow, double thick, double t) {
        P c = root.to(tip, t).add(new P(0, 0.9 * Math.sin(Math.PI * t), 1.6 * Math.sin(Math.PI * t)));
        double w = wide + (narrow - wide) * Math.pow(t, 0.8), h = thick * (1 - 0.9 * t);
        V lead = v(c.add(new P(0, 0, w * 0.4)), BODY, FIN, t, 0), up = v(c.add(new P(0, h, w * 0.1)), BODY, FIN, t, 0.3), trail = v(c.add(new P(0, 0, -w * 0.6)), BODY, FIN, t, 1), low = v(c.add(new P(0, -h, w * 0.1)), BODY, FIN, t, 0.3);
        return new V[] {lead, up, trail, low, v(trail.at, BODY, FIN, t, 1)};
    }

    /** Barnacles on its back, and a row of cold lights along its side. */
    private void growths() {
        for (int i = 0; i < 90; i++) {
            boolean head = i % 3 == 0;
            double z = head ? 13 + 15 * random.nextDouble() : -20 + 30 * random.nextDouble(), t = (random.nextDouble() - 0.5) * 1.1;
            P at = head ? bone(SKULL, 1, z, t) : trunk(z, t * Math.PI * 0.6 + (t > 0 ? 0.12 : -0.12)), in = new P(0, 0, z), out = at.sub(in).unit();
            double r = 0.16 + 0.24 * random.nextDouble();
            P x = out.cross(new P(0, 0, 1)).unit(), y = out.cross(x).unit(), top = at.add(out.mul(r * 0.75)), foot = at.sub(out.mul(0.12));
            for (int k = 0; k < 6; k++) {
                double a = k * Math.PI / 3, b = a + Math.PI / 3;
                P p = x.mul(Math.cos(a)).add(y.mul(Math.sin(a))), q = x.mul(Math.cos(b)).add(y.mul(Math.sin(b)));
                int part = head ? HEAD : BODY;
                face(foot, false, v(foot.add(p.mul(r)), part, SHELL, k % 2, 1), v(foot.add(q.mul(r)), part, SHELL, 1 - k % 2, 1), v(top.add(q.mul(r * 0.5)), part, SHELL, 1 - k % 2, 0.4), v(top.add(p.mul(r * 0.5)), part, SHELL, k % 2, 0.4));
                V mid = v(top.sub(out.mul(0.06)), part, SHELL, 0.5, 0);
                face(foot, false, v(top.add(p.mul(r * 0.5)), part, SHELL, 0.2, 0.3), v(top.add(q.mul(r * 0.5)), part, SHELL, 0.8, 0.3), mid, mid);
            }
        }
        for (int s = -1; s <= 1; s += 2) for (double z = -28; z < 29; z += z > 8 ? 1.5 : 1.9) {
            boolean jaw = z > 10;
            P at = jaw ? bone(CHIN, -1, z, s * 0.72) : trunk(z, s * (1.72 + 0.1 * Math.sin(z * 0.4))), out = at.sub(new P(0, jaw ? 0 : at(TRUNK, z)[4], z)).unit(), up = out.cross(new P(0, 0, 1)).unit();
            double r = 0.12 + 0.16 * Math.min(1, (z + 30) / 20);
            P c = at.add(out.mul(0.09)), f = new P(0, 0, 1).sub(out.mul(out.z())).unit();
            int part = jaw ? JAW : BODY;
            face(at.sub(out), true, v(c.add(f.mul(r)).add(up.mul(r)), part, SPARK, 0, 0), v(c.sub(f.mul(r)).add(up.mul(r)), part, SPARK, 1, 0), v(c.sub(f.mul(r)).sub(up.mul(r)), part, SPARK, 1, 1), v(c.add(f.mul(r)).sub(up.mul(r)), part, SPARK, 0, 1));
        }
    }

    // ---- moving it ----

    /** @param gape 0: its mouth is shut, 1: wide open @param beat where its tail is, in radians */
    private static P moved(V v, double gape, double beat) {
        double x = v.at.x(), y = v.at.y(), z = v.at.z();
        if (v.part != BODY) {
            double a = Math.toRadians(v.part == HEAD ? UP : -DOWN) * gape, c = Math.cos(a), s = Math.sin(a), h = y - HINGE_Y, l = z - HINGE_Z;
            y = HINGE_Y + h * c + l * s;
            z = HINGE_Z - h * s + l * c;
        }
        double back = Math.clamp((8 - z) / 40, 0, 1.2);
        return new P(x + 4.2 * back * back * Math.sin(z * 0.085 + beat) + 0.25 * Math.sin(beat), y, z);
    }

    /** As it is now. */
    public ShipModel.Mesh pose(double gape, double beat) {
        ShipModel.Mesh mesh = new ShipModel.Mesh();
        for (int i = 0; i < faces.size(); i++) {
            V[] f = faces.get(i);
            P a = moved(f[0], gape, beat), b = moved(f[1], gape, beat), c = moved(f[2], gape, beat), d = moved(f[3], gape, beat), n = c.sub(a).cross(d.sub(b));
            double l = n.length();
            if (l < 1e-6) continue;
            mesh.quads.add(new ShipModel.Quad(a, b, c, d, new float[] {f[0].u, f[0].v, f[1].u, f[1].v, f[2].u, f[2].v, f[3].u, f[3].v}, n.mul(1 / l), glows.get(i)));
        }
        return mesh;
    }

    /** How high its snout is over the sea when it comes up from below, that many ticks after it opened its mouth. */
    public static double lunge(double ticks) {
        double up = Math.clamp(ticks / 25, 0, 1), down = Math.clamp((ticks - 31) / 28, 0, 1);
        return -14 + 29 * up * up * (3 - 2 * up) - 34 * down * down;
    }
}
