package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * What {@link Coisa} looks like: it was somebody once, or several. A starved body, too long, that crawls on its hands and gets up to attack; its chest opens from the
 * throat down, with the ribs for teeth, and the face of another one shows on its back. Looks along +z, the floor at 0. Bent anew for every picture.
 * Its skin is painted by tools/CoisaTexture. Plain Java.
 */
public final class CoisaBody {
    /**
     * @param time in ticks @param walks 0 to 1, how much its limbs go @param gape 0 to 1, how far chest and jaw are open @param rise 0: on all fours, 1: on its feet
     * @param reach 0 to 1, both arms stretched out ahead @param holds 0 to 1, one arm behind it, with somebody in it @param over 0 to 1, whether it hangs from the ceiling: its face stays upright
     */
    public record Look(double time, double walks, double gape, double rise, double reach, double holds, double over) {}

    /** How high it is on all fours, and on its feet. */
    public static final double LOW = 0.85, HIGH = 1.8;
    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] SKIN = {0, 0, 0.75f, 0.5f}, FACE = {0.75f, 0, 0.25f, 0.5f}, LIMB = {0, 0.5f, 0.5f, 0.5f}, MOUTH = {0.5f, 0.5f, 0.25f, 0.5f}, NAIL = {0.75f, 0.5f, 0.0625f, 0.5f}, HAIR = {0.8125f, 0.5f, 0.0625f, 0.5f},
        TOOTH = {0.875f, 0.5f, 0.125f, 0.5f};
    /** The trunk from the pelvis to the neck, on all fours and on its feet: height, z. */
    private static final double[][] CRAWLS = {{0.5, -0.56}, {0.62, -0.42}, {0.7, -0.16}, {0.67, 0.12}, {0.62, 0.34}, {0.62, 0.5}}, STANDS = {{0.76, -0.16}, {0.88, -0.17}, {1.12, -0.2}, {1.36, -0.14}, {1.5, 0.04}, {1.53, 0.2}};
    /** Half width and half depth there. */
    private static final double[][] THICK = {{0.06, 0.06}, {0.15, 0.1}, {0.095, 0.075}, {0.175, 0.13}, {0.16, 0.095}, {0.05, 0.055}};
    private static final P X = new P(1, 0, 0);

    private record V(P at, float u, float v) {}

    private ShipModel.Mesh mesh;
    private Look look;

    // ---- brushes ----

    private static V v(P at, float[] in, double u, double v) {
        return new V(at, in[0] + in[2] * (float) Math.clamp(u, 0.03, 0.97), in[1] + in[3] * (float) Math.clamp(v, 0.02, 0.98));
    }

    private static double dot(P a, P b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z();
    }

    /** One face, that looks away from there. */
    private void face(P inside, V a, V b, V c, V d) {
        P n = c.at.sub(a.at).cross(d.at.sub(b.at)), out = a.at.add(b.at).add(c.at).add(d.at).mul(0.25).sub(inside);
        if (n.length() < 1e-9) return;
        boolean right = dot(n, out) > 0;
        V[] q = right ? new V[] {a, b, c, d} : new V[] {d, c, b, a};
        float[] uv = new float[8];
        for (int i = 0; i < 4; i++) {
            uv[i * 2] = q[i].u;
            uv[i * 2 + 1] = q[i].v;
        }
        mesh.quads.add(new ShipModel.Quad(q[0].at, q[1].at, q[2].at, q[3].at, uv, n.mul((right ? 1 : -1) / n.length()), false));
    }

    /** A bone with its skin on, thicker at one end; v runs along it from one value to the other. */
    private void bone(P a, P b, double ra, double rb, float[] in, double from, double to, int sides) {
        P along = b.sub(a).unit(), side = along.cross(Math.abs(along.y()) < 0.9 ? new P(0, 1, 0) : X).unit(), up = side.cross(along), mid = a.to(b, 0.5);
        for (int k = 0; k < sides; k++) {
            double s = 2 * Math.PI * k / sides, t = 2 * Math.PI * (k + 1) / sides;
            P p = side.mul(Math.cos(s)).add(up.mul(Math.sin(s))), q = side.mul(Math.cos(t)).add(up.mul(Math.sin(t)));
            double u = k / (double) sides, w = (k + 1) / (double) sides;
            face(mid, v(a.add(p.mul(ra)), in, u, from), v(a.add(q.mul(ra)), in, w, from), v(b.add(q.mul(rb)), in, w, to), v(b.add(p.mul(rb)), in, u, to));
        }
    }

    /** Where two bones meet. */
    private void knob(P at, double r, double u) {
        int n = 8, m = 5;
        for (int j = 0; j < m; j++) for (int i = 0; i < n; i++) {
            V[] q = new V[4];
            for (int k = 0; k < 4; k++) {
                double a = 2 * Math.PI * (i + (k == 1 || k == 2 ? 1 : 0)) / n, t = Math.PI * (j + (k > 1 ? 1 : 0)) / m;
                q[k] = v(at.add(new P(Math.sin(t) * Math.sin(a), Math.cos(t), Math.sin(t) * Math.cos(a)).mul(r)), LIMB, a / (2 * Math.PI), u + 0.03 * t);
            }
            face(at, q[0], q[1], q[2], q[3]);
        }
    }

    /** Flesh around a bone: thin at the joints, with a belly nearer to the first one. */
    private void flesh(P a, P b, double ra, double thick, double rb, double from, double to) {
        double[] r = {ra, thick, (thick + rb) * 0.5, rb}, t = {0, 0.32, 0.68, 1};
        for (int i = 0; i < 3; i++) bone(a.to(b, t[i]), a.to(b, t[i + 1]), r[i], r[i + 1], LIMB, from + (to - from) * t[i], from + (to - from) * t[i + 1], 8);
    }

    private static double curve(double[][] cuts, double t, int k) {
        double x = Math.clamp(t, 0, 1) * (cuts.length - 1);
        int i = Math.min((int) x, cuts.length - 2);
        double f = x - i, a = cuts[Math.max(i - 1, 0)][k], b = cuts[i][k], c = cuts[i + 1][k], d = cuts[Math.min(i + 2, cuts.length - 1)][k];
        return 0.5 * (2 * b + (c - a) * f + (2 * a - 5 * b + 4 * c - d) * f * f + (3 * b - a - 3 * c + d) * f * f * f);
    }

    // ---- the trunk ----

    /** The middle of the trunk, 0 at the pelvis and 1 at the neck. */
    private P spine(double t) {
        double r = look.rise, go = look.walks, swing = look.time * (0.42 - 0.12 * r);
        double y = curve(CRAWLS, t, 0) * (1 - r) + curve(STANDS, t, 0) * r, z = curve(CRAWLS, t, 1) * (1 - r) + curve(STANDS, t, 1) * r;
        // Bent to one side, even at rest: it was not put together well
        double x = 0.05 * Math.sin(t * 3.4) + go * 0.05 * Math.sin(swing + t * 2.2);
        return new P(x, y + 0.012 * Math.sin(look.time * 0.11 + t * 2) + go * 0.022 * Math.sin(swing * 2), z);
    }

    private P along(double t) {
        return spine(Math.min(1, t + 0.02)).sub(spine(Math.max(0, t - 0.02))).unit();
    }

    /** Towards its belly. */
    private P front(double t) {
        return X.cross(along(t)).unit();
    }

    /** How far the chest is open there, as an angle from the middle of the front. */
    private double split(double t) {
        double s = Math.clamp((t - 0.3) / 0.62, 0, 1);
        return Math.pow(Math.sin(Math.PI * s), 0.7) * (0.07 + 1.0 * look.gape);
    }

    /** a: 0 is the middle of the front, half a turn the back. */
    private P skin(double t, double a) {
        P mid = spine(t), f = front(t);
        double w = curve(THICK, t, 0), d = curve(THICK, t, 1), g = split(t), c = Math.cos(a), s = Math.sin(a);
        double ribs = t > 0.42 && t < 0.8 ? 0.008 * Math.sin(t * 95) * Math.abs(s) : 0, back = c < 0 ? 0.02 * Math.pow(-c, 6) : 0;
        // The halves of the chest swing outwards
        double open = look.gape * 0.09 * Math.sin(Math.PI * Math.clamp((t - 0.3) / 0.62, 0, 1)) * Math.max(0, 1 - Math.abs(Math.abs(a) - g) / 1.3);
        return mid.add(X.mul(s * (w + ribs) + Math.signum(s) * open)).add(f.mul(c * (d + ribs) - back + open * 0.9));
    }

    private void trunk() {
        int n = 30, m = 9;
        for (int j = 0; j < n; j++) {
            double t = j / (double) n, y = (j + 1) / (double) n;
            P mid = spine((t + y) / 2);
            for (int s = -1; s <= 1; s += 2) {
                for (int i = 0; i < m; i++) {
                    double p = i / (double) m, q = (i + 1) / (double) m;
                    double a = split(t) + (Math.PI - split(t)) * p, b = split(t) + (Math.PI - split(t)) * q, c = split(y) + (Math.PI - split(y)) * q, d = split(y) + (Math.PI - split(y)) * p;
                    face(mid, v(skin(t, s * a), SKIN, t, 1 - p), v(skin(t, s * b), SKIN, t, 1 - q), v(skin(y, s * c), SKIN, y, 1 - q), v(skin(y, s * d), SKIN, y, 1 - p));
                }
                // Inside, down to the spine
                if (split(t) + split(y) < 0.02) continue;
                P far = mid.add(front(t).mul(-0.5)), lip = skin(t, s * split(t)), lap = skin(y, s * split(y)), low = spine(t).add(front(t).mul(-0.035)), lower = spine(y).add(front(y).mul(-0.035));
                P bulge = lip.to(low, 0.5).add(X.mul(s * 0.03 * look.gape)), bulging = lap.to(lower, 0.5).add(X.mul(s * 0.03 * look.gape));
                face(far, v(lip, MOUTH, t, 0), v(bulge, MOUTH, t, 0.45), v(bulging, MOUTH, y, 0.45), v(lap, MOUTH, y, 0));
                face(far, v(bulge, MOUTH, t, 0.45), v(low, MOUTH, t, 0.95), v(lower, MOUTH, y, 0.95), v(bulging, MOUTH, y, 0.45));
            }
        }
        // The ribs, laced over the gap as long as it is shut
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 9; i++) {
            double t = 0.4 + 0.052 * i + (s > 0 ? 0.02 : 0), l = 0.1 * Math.sin(Math.PI * (i + 1.5) / 11) + 0.035;
            P root = skin(t, s * (split(t) + 0.12)), f = front(t), knee = root.add(f.mul(l * (0.25 + 0.45 * look.gape))).add(X.mul(s * 0.02 * look.gape));
            P tip = knee.add(f.mul(l * 0.15)).add(X.mul(-s * l * (0.55 + 0.25 * look.gape)));
            bone(root, knee, 0.014, 0.012, TOOTH, 0, 0.4, 5);
            bone(knee, tip, 0.012, 0.002, TOOTH, 0.4, 1, 5);
        }
        // Vertebrae
        for (int i = 0; i < 13; i++) {
            double t = 0.1 + i * 0.066;
            P at = skin(t, Math.PI), f = front(t);
            bone(at.add(f.mul(0.02)), at.add(f.mul(-0.022)).add(along(t).mul(-0.012)), 0.024, 0.01, SKIN, 0.3, 0.32, 5);
        }
        // Skin that hangs off its belly
        for (int i = 0; i < 4; i++) {
            double t = 0.2 + 0.05 * i;
            P at = skin(t, (i - 1.5) * 0.5), down = new P(0.02 * Math.sin(look.time * 0.09 + i), look.over > 0.5 ? 1 : -1, 0);
            bone(at, at.add(down.mul(0.1 + 0.05 * (i % 2))), 0.02, 0.003, SKIN, 0.25, 0.45, 4);
        }
    }

    // ---- limbs ----

    /** The elbow or the knee between two ends, bent towards that side. */
    private static P joint(P a, P b, double upper, double lower, P pole) {
        P way = b.sub(a);
        double d = Math.clamp(way.length(), 0.05, (upper + lower) * 0.995);
        P dir = way.unit(), off = pole.sub(dir.mul(dot(pole, dir))).unit();
        double x = (upper * upper - lower * lower + d * d) / (2 * d);
        return a.add(dir.mul(x)).add(off.mul(Math.sqrt(Math.max(0, upper * upper - x * x))));
    }

    /** As far towards b as the limb is long. */
    private static P within(P a, P b, double length) {
        P way = b.sub(a);
        return way.length() <= length * 0.99 ? b : a.add(way.unit().mul(length * 0.99));
    }

    private void arm(int side) {
        // One of them is longer than the other
        double upper = side > 0 ? 0.47 : 0.42, fore = side > 0 ? 0.56 : 0.45, r = look.rise, phase = look.time * 0.42 + (side > 0 ? 0 : Math.PI), go = look.walks;
        P shoulder = spine(0.84).add(X.mul(side * 0.165)).add(front(0.84).mul(-0.01));
        P crawl = new P(side * 0.27, 0.045 + go * (1 - r) * 0.16 * Math.max(0, Math.cos(phase)), 0.62 + (side > 0 ? 0.12 : 0) + go * 0.24 * Math.sin(phase));
        P hang = new P(side * (0.3 + 0.02 * Math.sin(look.time * 0.07)), side > 0 ? 0.52 : 0.68, 0.16 + go * 0.12 * Math.sin(phase));
        P wrist = crawl.to(hang, r);
        double grabs = look.reach, back = side < 0 ? look.holds : 0;
        wrist = wrist.to(new P(side * (0.15 + 0.03 * Math.sin(look.time * 0.5 + side)), shoulder.y() - 0.12 + (side > 0 ? 0.14 : 0), shoulder.z() + 0.85), grabs).to(new P(side * 0.24, 0.42, -0.62), back);
        wrist = within(shoulder, wrist, upper + fore);
        P elbow = joint(shoulder, wrist, upper, fore, new P(side * 0.55, -0.1 - 0.5 * grabs, -0.8 + 0.6 * back));
        bone(shoulder.add(new P(-side * 0.05, 0, 0)), shoulder.add(new P(side * 0.012, 0, 0)), 0.06, 0.05, LIMB, 0, 0.05, 8);
        flesh(shoulder, elbow, 0.052, 0.05, 0.03, 0.05, 0.42);
        flesh(elbow, wrist, 0.034, 0.042, 0.021, 0.48, 0.86);
        knob(shoulder, 0.058, 0.03);
        knob(elbow, 0.036, 0.4);
        knob(wrist, 0.023, 0.8);
        P level = new P(side * 0.12, 0, 1).unit(), way = level.to(wrist.sub(elbow).unit(), Math.max(r, back)).unit(), palm = new P(0, -1, 0).to(new P(-side, 0, -0.2), r * (1 - grabs)).unit();
        hand(wrist, way, palm, side, 1, 0.25 + 0.4 * Math.max(back, r * (1 - grabs)));
    }

    /** Four long fingers and a thumb. curl: 0 flat, 1 a fist */
    private void hand(P wrist, P way, P palm, int side, double size, double curl) {
        palm = palm.sub(way.mul(dot(palm, way))).unit();
        P aside = way.cross(palm).unit().mul(side), knuckles = wrist.add(way.mul(0.1 * size));
        bone(wrist, knuckles, 0.022 * size, 0.04 * size, LIMB, 0.86, 0.92, 7);
        for (int f = 0; f < 5; f++) {
            boolean thumb = f == 4;
            double w = thumb ? -0.95 : (f - 1.5) * 0.2, l = (thumb ? 0.13 : 0.23 - 0.02 * Math.abs(f - 1.2)) * size, c = curl * (0.8 + 0.25 * Math.sin(look.time * 0.23 + f * 1.3));
            P out = way.mul(Math.cos(w)).add(aside.mul(Math.sin(w))).unit(), from = thumb ? wrist.add(way.mul(0.03 * size)).add(aside.mul(-0.02 * size)) : knuckles.add(aside.mul((f - 1.5) * 0.02 * size)).sub(way.mul(0.01));
            P[] p = {from, null, null, null};
            for (int k = 0; k < 3; k++) {
                double b = c * (k + 0.4) * 0.75;
                p[k + 1] = p[k].add(out.mul(Math.cos(b)).add(palm.mul(Math.sin(b))).mul(l * (k == 0 ? 0.42 : 0.29)));
            }
            for (int k = 0; k < 3; k++) bone(p[k], p[k + 1], (0.0145 - k * 0.002) * size, (0.0125 - k * 0.002) * size, LIMB, 0.92 + k * 0.025, 0.945 + k * 0.025, 5);
            P tip = p[3].sub(p[2]).unit();
            bone(p[3].sub(tip.mul(0.012 * size)), p[3].add(tip.mul(0.035 * size)), 0.0085 * size, 0.003 * size, NAIL, 0, 1, 4);
        }
    }

    private void leg(int side) {
        double thigh = 0.43, shin = 0.45, r = look.rise, go = look.walks, phase = look.time * 0.42 + (side > 0 ? Math.PI : 0);
        P hip = spine(0.16).add(X.mul(side * 0.1));
        // It pulls one leg after it
        double lame = side < 0 ? 0.45 : 1;
        P crawl = new P(side * 0.24, 0.06 + go * 0.12 * lame * Math.max(0, Math.cos(phase)), -0.72 - (side < 0 ? 0.22 : 0) + go * 0.24 * lame * Math.sin(phase));
        P stand = new P(side * 0.15, 0.06 + go * 0.12 * lame * Math.max(0, Math.cos(phase)), -0.16 + go * 0.26 * lame * Math.sin(phase));
        P ankle = within(hip, crawl.to(stand, r), thigh + shin), knee = joint(hip, ankle, thigh, shin, new P(side * (0.55 - 0.4 * r), -0.15, 0.8));
        flesh(hip, knee, 0.072, 0.066, 0.038, 0, 0.42);
        flesh(knee, ankle, 0.042, 0.047, 0.024, 0.48, 0.86);
        knob(hip, 0.078, 0.02);
        knob(knee, 0.046, 0.4);
        knob(ankle, 0.029, 0.8);
        P way = new P(side * 0.25, 0, 1).unit(), heel = ankle.add(way.mul(-0.05)).add(new P(0, -0.035, 0)), ball = ankle.add(way.mul(0.15)).add(new P(0, -0.035, 0));
        bone(ankle, heel, 0.026, 0.024, LIMB, 0.86, 0.9, 6);
        bone(ankle.add(new P(0, 0.005, 0)), ball, 0.026, 0.03, LIMB, 0.86, 0.94, 7);
        P aside = new P(way.z(), 0, -way.x());
        for (int f = 0; f < 5; f++) bone(ball.add(aside.mul((f - 2) * 0.014)), ball.add(aside.mul((f - 2) * 0.022)).add(way.mul(0.075 - Math.abs(f - 1.5) * 0.008)).add(new P(0, -0.012, 0)), 0.0115, 0.008, LIMB, 0.94, 1, 4);
    }

    /** An arm that never grew, out of its side: it feels its way by itself. */
    private void stump() {
        P root = skin(0.56, -1.75), elbow = root.add(new P(-0.16, 0.03 + 0.02 * Math.sin(look.time * 0.19), 0.05)), wrist = elbow.add(new P(-0.02, -0.13, 0.1 + 0.04 * Math.sin(look.time * 0.27)));
        flesh(root, elbow, 0.03, 0.024, 0.017, 0.05, 0.42);
        flesh(elbow, wrist, 0.018, 0.019, 0.012, 0.48, 0.86);
        knob(elbow, 0.019, 0.4);
        hand(wrist, wrist.sub(elbow).unit(), new P(0.6, -0.5, -0.3), -1, 0.55, 0.7 + 0.3 * Math.sin(look.time * 0.16));
    }

    // ---- faces ----

    /** Where a head is and which way it looks. */
    private record Head(P at, P right, P up, P ahead, double size) {
        P put(double x, double y, double z) {
            return at.add(right.mul(x * size)).add(up.mul(y * size)).add(ahead.mul(z * size));
        }
    }

    /** a: 0 is ahead; h: 1 the crown, 0 the upper lip. */
    private static P skull(Head head, double a, double h) {
        double t = Math.acos(Math.clamp(h * 1.36 - 0.36, -1, 1)), r = Math.sin(t), y = 0.155 * Math.cos(t), c = Math.cos(a), s = Math.sin(a);
        double front = Math.max(0, c), x = 0.105 * r * s, z = (c > 0 ? 0.115 : 0.14) * r * c;
        // Cheeks fallen in, sockets with nothing in them, and hardly a nose
        double socket = Math.exp(-Math.pow((Math.abs(a) - 0.47) / 0.24, 2) - Math.pow((y - 0.01) / 0.03, 2)), brow = Math.exp(-Math.pow((y - 0.05) / 0.02, 2)) * front, nose = Math.exp(-Math.pow(a / 0.14, 2) - Math.pow((y + 0.02) / 0.022, 2));
        double cheek = Math.exp(-Math.pow((Math.abs(a) - 0.95) / 0.3, 2) - Math.pow((y + 0.045) / 0.02, 2)), k = 1 - 0.3 * socket + 0.05 * brow - 0.13 * cheek + 0.09 * nose;
        return head.put(x * k, y, z * k + 0.01);
    }

    private void head(Head head, double gape, boolean hair) {
        int rows = 11, cols = 22;
        P mid = head.put(0, 0.02, 0);
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            double a = 2 * Math.PI * i / cols - Math.PI, b = 2 * Math.PI * (i + 1) / cols - Math.PI, h = 1 - j / (double) rows, l = 1 - (j + 1) / (double) rows, u = i / (double) cols, w = (i + 1) / (double) cols;
            face(mid, v(skull(head, a, h), FACE, u, (1 - h) * 0.72), v(skull(head, b, h), FACE, w, (1 - h) * 0.72), v(skull(head, b, l), FACE, w, (1 - l) * 0.72), v(skull(head, a, l), FACE, u, (1 - l) * 0.72));
        }
        // The jaw hangs by the skin of the cheeks, longer than a jaw can
        double most = 0.012 + 0.15 * gape;
        P roof = head.put(0, 0.2, 0), throat = head.put(0, -0.06 - most * 0.5, -0.02);
        for (int i = 0; i < cols; i++) {
            // The bottom of the skull
            P base = head.put(0, -0.05, -0.02);
            double a = 2 * Math.PI * i / cols - Math.PI, b = 2 * Math.PI * (i + 1) / cols - Math.PI;
            if (Math.abs(a + b) / 2 > 1.2) face(roof, v(skull(head, a, 0), FACE, i / (double) cols, 0.7), v(skull(head, b, 0), FACE, (i + 1) / (double) cols, 0.7), v(base, FACE, 0.05, 0.7), v(base, FACE, 0.05, 0.7));
        }
        int n = 18;
        for (int i = 0; i < n; i++) {
            double a = (2.0 * i / n - 1) * HINGE, b = (2.0 * (i + 1) / n - 1) * HINGE, drop = (hang(a) + hang(b)) / 2 * most, u = 0.5 + a / (2 * Math.PI), w = 0.5 + b / (2 * Math.PI);
            P p = skull(head, a, 0), q = skull(head, b, 0), pl = lip(head, a, hang(a) * most), ql = lip(head, b, hang(b) * most), pc = chin(head, a, hang(a) * most), qc = chin(head, b, hang(b) * most);
            face(throat, v(pl, FACE, u, 0.74), v(ql, FACE, w, 0.74), v(qc, FACE, w, 0.98), v(pc, FACE, u, 0.98));
            P under = head.put(0, -0.1 - most * 0.55, -0.01);
            face(roof, v(pc, FACE, u, 0.97), v(qc, FACE, w, 0.97), v(under, FACE, 0.5, 0.9), v(under, FACE, 0.5, 0.9));
            // Stretched cheeks, and only the dark between them
            if (Math.abs(a + b) / 2 > 0.62) face(throat, v(p, FACE, u, 0.72), v(q, FACE, w, 0.72), v(ql.to(q, 0.02), FACE, w, 0.76), v(pl.to(p, 0.02), FACE, u, 0.76));
            P in = head.put(0, -0.055, -0.03), deep = head.put(0, -0.075 - most * 0.6, -0.03);
            P away = head.put(0, -0.06 - most / 2, -0.6);
            face(away, v(p.to(in, 0.08), MOUTH, 0.2, 0.1), v(q.to(in, 0.08), MOUTH, 0.8, 0.1), v(in, MOUTH, 0.5, 0.95), v(in, MOUTH, 0.5, 0.95));
            face(away, v(pl.to(deep, 0.08), MOUTH, 0.2, 0.1), v(ql.to(deep, 0.08), MOUTH, 0.8, 0.1), v(deep, MOUTH, 0.5, 0.95), v(deep, MOUTH, 0.5, 0.95));
            face(away, v(in, MOUTH, 0.4, 0.9), v(q.to(in, 0.6), MOUTH, 0.6, 0.8), v(ql.to(deep, 0.6), MOUTH, 0.6, 0.8), v(deep, MOUTH, 0.4, 0.9));
            face(away, v(p.to(in, 0.6), MOUTH, 0.4, 0.8), v(in, MOUTH, 0.6, 0.9), v(deep, MOUTH, 0.6, 0.9), v(pl.to(deep, 0.6), MOUTH, 0.4, 0.8));
        }
        // Teeth like ours: too many of them
        P down = head.up().mul(-0.026 * head.size());
        for (int row = 0; row < 2; row++) for (int i = 0; i < 12; i++) {
            double a = (i - 5.5) * 0.15;
            P at = (row == 0 ? skull(head, a, 0) : lip(head, a, hang(a) * most)).to(head.put(0, row == 0 ? -0.055 : -0.06 - hang(a) * most, 0), 0.09);
            bone(at.sub(down.mul(row == 0 ? 0.3 : -0.3)), at.add(down.mul((row == 0 ? 1 : -1) * (0.75 + 0.35 * Math.sin(i * 2.3 + row)))), 0.0085 * head.size(), 0.006 * head.size(), TOOTH, 0.1, 0.9, 4);
        }
        if (!hair) return;
        // What is left of its hair, wet, hanging wherever down is
        P falls = new P(0, 2 * look.over - 1, 0);
        for (int i = 0; i < 26; i++) {
            double a = 0.75 + (2 * Math.PI - 1.5) * i / 25 + 0.1 * Math.sin(i * 5.1), h = 0.55 + 0.33 * Math.abs(Math.sin(i * 2.7)), l = 0.2 + 0.18 * Math.abs(Math.sin(i * 1.9));
            P from = skull(head, a, h), out = from.sub(mid).unit().mul(0.035), at = from;
            for (int k = 0; k < 3; k++) {
                P to = at.add(out.mul(k == 0 ? 1 : 0.1)).add(falls.mul(l / 3)).add(new P(0.012 * Math.sin(look.time * 0.1 + i + k), 0, 0.012 * Math.sin(look.time * 0.13 + i * 2 + k)));
                bone(at, to, 0.017 - k * 0.004, 0.013 - k * 0.005, HAIR, k / 3.0, (k + 1) / 3.0, 3);
                at = to;
            }
        }
    }

    /** From where it turns, at the ears, to the middle: how much of the jaw's fall gets there. */
    private static final double HINGE = 1.75;

    private static double hang(double a) {
        return 1 - Math.pow(Math.abs(a) / HINGE, 3);
    }

    private static P lip(Head head, double a, double drop) {
        double narrow = 1 - 0.8 * drop;
        return head.put(0.092 * Math.sin(a) * narrow, -0.06 - drop, 0.1 * Math.cos(a) * narrow + 0.005 - drop * 0.12);
    }

    private static P chin(Head head, double a, double drop) {
        return head.put(0.062 * Math.sin(a), -0.115 - drop + 0.02 * Math.abs(Math.sin(a)), 0.085 * Math.cos(a) - drop * 0.12);
    }

    public ShipModel.Mesh pose(Look look) {
        this.look = look;
        mesh = new ShipModel.Mesh();
        trunk();
        for (int side = -1; side <= 1; side += 2) {
            arm(side);
            leg(side);
        }
        stump();
        // It holds its head aslant, and shifts it in jerks to listen
        double jerk = Math.sin(Math.floor(look.time / 17) * 2.4), roll = 0.42 + 0.3 * jerk + Math.PI * look.over, turn = 0.3 * Math.sin(Math.floor(look.time / 23) * 1.7) * (1 - look.gape);
        P neck = spine(1), ahead = new P(Math.sin(turn), 0.05 - 0.12 * look.rise, Math.cos(turn)).unit(), right = new P(0, 1, 0).cross(ahead).unit(), up = ahead.cross(right);
        P r = right.mul(Math.cos(roll)).add(up.mul(Math.sin(roll))), u = up.mul(Math.cos(roll)).sub(right.mul(Math.sin(roll)));
        Head head = new Head(neck.add(ahead.mul(0.12)).add(u.mul(0.075)), r, u, ahead, 1.12);
        bone(spine(0.93), head.put(0, -0.04, -0.05), 0.055, 0.045, SKIN, 0.9, 0.98, 8);
        head(head, look.gape, true);
        // The last one it ate looks out of its back
        P out = front(0.66).mul(-1), over = along(0.66), beside = over.cross(out);
        head(new Head(skin(0.66, Math.PI + 0.45).add(out.mul(-0.045)), beside, over, out.add(X.mul(0.25)).unit(), 0.82), 0.35 + 0.25 * Math.sin(look.time * 0.08), false);
        return mesh;
    }
}
