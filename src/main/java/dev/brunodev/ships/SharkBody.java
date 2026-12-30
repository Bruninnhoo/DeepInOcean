package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;
import java.util.ArrayList;
import java.util.List;

/** What {@link Shark} looks like: along z, its snout at +2.4, a jaw that drops, and a tail that beats. Its skin is painted by tools/SharkTexture. */
public final class SharkBody {
    // z, half width, height over and below the middle, height of the middle
    private static final double[][] CUTS = {{-2.2, 0.004, 0.004, 0.004, 0.06}, {-2.1, 0.05, 0.08, 0.07, 0.06}, {-1.75, 0.1, 0.13, 0.11, 0.04}, {-1.1, 0.24, 0.27, 0.22, 0}, {-0.3, 0.41, 0.43, 0.36, 0}, {0.45, 0.48, 0.49, 0.43, 0}, {1.1, 0.44, 0.43, 0.4, 0}, {1.6, 0.36, 0.33, 0.3, 0.03}, {2.05, 0.24, 0.21, 0.15, 0.08}, {2.32, 0.11, 0.1, 0.07, 0.11}, {2.4, 0.004, 0.004, 0.004, 0.12}};
    /** The mouth: where it ends, where its corners are and how high the lips are; the jaw turns around the corners. */
    private static final double FRONT = 2.0, CORNER = 1.2, LIP = -0.13;
    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] SKIN = {0, 0, 1, 0.5f}, FIN = {0, 0.5f, 0.5f, 0.5f}, MOUTH = {0.5f, 0.5f, 0.25f, 0.5f}, EYE = {0.75f, 0.5f, 0.125f, 0.25f}, TOOTH = {0.875f, 0.5f, 0.125f, 0.25f};

    private record V(P at, boolean jaw, float u, float v) {}

    private final List<V[]> faces = new ArrayList<>();

    public SharkBody() {
        body();
        jaw();
        teeth();
        for (int s = -1; s <= 1; s += 2) {
            eye(s);
            fin(new P(s * 0.36, -0.2, 0.75), new P(s * 1.35, -0.5, 0), 0.62, 0.12, 0.06, false);
            fin(new P(s * 0.16, -0.18, -0.95), new P(s * 0.48, -0.34, -1.3), 0.3, 0.08, 0.035, false);
        }
        fin(new P(0, 0.42, 0.3), new P(0, 1.28, -0.32), 0.78, 0.14, 0.06, true);
        fin(new P(0, 0.18, -1.3), new P(0, 0.36, -1.5), 0.22, 0.06, 0.03, true);
        fin(new P(0, 0.08, -1.98), new P(0, 0.98, -2.72), 0.42, 0.1, 0.045, true);
        fin(new P(0, 0, -1.98), new P(0, -0.52, -2.36), 0.36, 0.08, 0.04, true);
    }

    private static double[] at(double z) {
        int i = 0;
        while (i < CUTS.length - 2 && z > CUTS[i + 1][0]) i++;
        double t = Math.clamp((z - CUTS[i][0]) / (CUTS[i + 1][0] - CUTS[i][0]), 0, 1);
        double[] out = new double[5];
        for (int k = 0; k < 5; k++) {
            double a = CUTS[Math.max(i - 1, 0)][k], b = CUTS[i][k], c = CUTS[i + 1][k], d = CUTS[Math.min(i + 2, CUTS.length - 1)][k];
            out[k] = 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
        }
        return out;
    }

    private static V v(P at, boolean jaw, float[] in, double u, double v) {
        return new V(at, jaw, in[0] + in[2] * (float) Math.clamp(u, 0.01, 0.99), in[1] + in[3] * (float) Math.clamp(v, 0.01, 0.99));
    }

    /** One face, that looks away from there. */
    private void face(P inside, V a, V b, V c, V d) {
        P n = c.at.sub(a.at).cross(d.at.sub(b.at)), out = a.at.add(b.at).add(c.at).add(d.at).mul(0.25).sub(inside);
        faces.add(n.x() * out.x() + n.y() * out.y() + n.z() * out.z() > 0 ? new V[] {a, b, c, d} : new V[] {d, c, b, a});
    }

    /** a: 0 is the back, half a turn the belly */
    private static P skin(double z, double a) {
        double[] c = at(z);
        double s = Math.sin(a), k = Math.cos(a);
        return new P(Math.signum(s) * Math.pow(Math.abs(s), 0.9) * c[1], c[4] + k * (k > 0 ? c[2] : c[3]), z);
    }

    /** Below the lips there is nothing but the roof of the mouth. */
    private static P upper(double z, double a) {
        P p = skin(z, a);
        return z > CORNER - 0.01 && z < FRONT + 0.01 && p.y() < LIP ? new P(p.x(), LIP, z) : p;
    }

    private static V paint(P at, double a, boolean jaw) {
        double t = a / Math.PI;
        return v(at, jaw, SKIN, (at.z() + 2.2) / 4.6, t > 1 ? 2 - t : t);
    }

    private void body() {
        int n = 20;
        double step = 0.2;
        for (int j = 0; j < 23; j++) for (int i = 0; i < n; i++) {
            double z = -2.2 + j * step, y = z + step, a = i * 2 * Math.PI / n, b = (i + 1) * 2 * Math.PI / n;
            P p = upper(z, a), q = upper(y, a), r = upper(y, b), o = upper(z, b);
            P mid = new P(0, at(z + step / 2)[4], z + step / 2);
            boolean roof = p.y() == LIP && q.y() == LIP && r.y() == LIP && o.y() == LIP;
            if (roof) face(mid.add(new P(0, 1, 0)), v(p, false, MOUTH, p.x() + 0.5, (FRONT - z) / 0.9), v(q, false, MOUTH, q.x() + 0.5, (FRONT - y) / 0.9), v(r, false, MOUTH, r.x() + 0.5, (FRONT - y) / 0.9), v(o, false, MOUTH, o.x() + 0.5, (FRONT - z) / 0.9));
            else face(mid, paint(p, a, false), paint(q, a, false), paint(r, b, false), paint(o, b, false));
        }
    }

    /** The outside of the jaw, and what one sees when it is open. */
    private static P chin(double z, double t) {
        double[] c = at(z);
        double low = c[4] - c[3], w = c[1] * Math.sqrt(Math.max(0, 1 - Math.pow((LIP - c[4]) / c[3], 2)));
        if (low > LIP) low = LIP - 0.02;
        return new P(w * 0.97 * Math.sin(t * Math.PI / 2), LIP + (low - LIP) * Math.cos(t * Math.PI / 2), z);
    }

    private void jaw() {
        int m = 5, n = 8;
        double from = CORNER - 0.2, to = 1.92;
        for (int j = 0; j < m; j++) {
            double z = from + (to - from) * j / m, y = from + (to - from) * (j + 1) / m;
            for (int i = 0; i < n; i++) {
                double t = -1 + 2.0 * i / n, s = t + 2.0 / n;
                P mid = new P(0, LIP, (z + y) / 2);
                face(mid.add(new P(0, 0.02, 0)), paint(chin(z, t), Math.PI * (1 - Math.abs(t) * 0.3), true), paint(chin(y, t), Math.PI * (1 - Math.abs(t) * 0.3), true), paint(chin(y, s), Math.PI * (1 - Math.abs(s) * 0.3), true), paint(chin(z, s), Math.PI * (1 - Math.abs(s) * 0.3), true));
                face(mid.add(new P(0, -1, 0)), tongue(z, t), tongue(y, t), tongue(y, s), tongue(z, s));
            }
        }
        for (int i = 0; i < n; i++) {
            double t = -1 + 2.0 * i / n, s = t + 2.0 / n;
            V tip = paint(new P(0, LIP - 0.03, to + 0.07), Math.PI, true);
            face(new P(0, LIP, to - 0.5), paint(chin(to, t), Math.PI, true), tip, tip, paint(chin(to, s), Math.PI, true));
        }
    }

    private static V tongue(double z, double t) {
        P p = chin(z, t);
        return v(new P(p.x() * 0.96, LIP + (p.y() - LIP) * 0.45, z), true, MOUTH, 0.5 + t * 0.5, (FRONT - z) / 0.9);
    }

    private void teeth() {
        for (int row = 0; row < 2; row++) for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 9; i++) {
            boolean jaw = row == 0;
            double z = CORNER + 0.08 + i * 0.078, x = chin(z, 1).x() * (jaw ? 0.88 : 0.93), l = 0.09 + 0.03 * Math.sin(i * 2.4 + row), up = jaw ? 1 : -1;
            P foot = new P(s * x, LIP - up * 0.02, z), tip = new P(s * x * 0.93, LIP + up * l, z - 0.02);
            for (int k = 0; k < 4; k++) {
                double a = k * Math.PI / 2, b = a + Math.PI / 2;
                V end = v(tip, jaw, TOOTH, 0.5, 1);
                face(foot, v(foot.add(new P(Math.cos(a) * 0.022, 0, Math.sin(a) * 0.036)), jaw, TOOTH, 0, 0), v(foot.add(new P(Math.cos(b) * 0.022, 0, Math.sin(b) * 0.036)), jaw, TOOTH, 1, 0), end, end);
            }
        }
    }

    private void eye(int s) {
        P at = skin(1.72, s * 1.12), out = at.sub(new P(0, 0.02, 1.62)).unit(), ahead = new P(0, 0, 1).sub(out.mul(out.z())).unit(), up = out.cross(ahead).unit();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4, b = a + Math.PI / 4, r = 0.062;
            P p = ahead.mul(Math.cos(a)).add(up.mul(Math.sin(a))), q = ahead.mul(Math.cos(b)).add(up.mul(Math.sin(b)));
            V top = v(at.add(out.mul(0.045)), false, EYE, 0.5, 0.5);
            face(at.sub(out), v(at.add(p.mul(r)), false, EYE, 0.5 + 0.48 * Math.cos(a), 0.5 + 0.48 * Math.sin(a)), v(at.add(q.mul(r)), false, EYE, 0.5 + 0.48 * Math.cos(b), 0.5 + 0.48 * Math.sin(b)), top, top);
        }
    }

    /** A blade from there to there, bent backwards. upright: it is thick along x, otherwise along y */
    private void fin(P root, P tip, double wide, double narrow, double thick, boolean upright) {
        int n = 6;
        for (int i = 0; i < n; i++) {
            P[] a = rib(root, tip, wide, narrow, thick, upright, i / (double) n), b = rib(root, tip, wide, narrow, thick, upright, (i + 1) / (double) n);
            P mid = a[1].add(b[3]).mul(0.5);
            double[] v = {0, 0.4, 1, 0.4};
            for (int k = 0; k < 4; k++) {
                int l = (k + 1) % 4;
                face(mid, v(a[k], false, FIN, i / (double) n, v[k]), v(a[l], false, FIN, i / (double) n, v[l]), v(b[l], false, FIN, (i + 1) / (double) n, v[l]), v(b[k], false, FIN, (i + 1) / (double) n, v[k]));
            }
        }
    }

    private static P[] rib(P root, P tip, double wide, double narrow, double thick, boolean upright, double t) {
        P c = root.to(tip, t).add(new P(0, 0, 0.14 * wide * Math.sin(Math.PI * t)));
        double w = wide + (narrow - wide) * Math.pow(t, 0.85), h = thick * (1 - 0.85 * t);
        P side = upright ? new P(h, 0, w * 0.08) : new P(0, h, w * 0.08);
        return new P[] {c.add(new P(0, 0, w * 0.45)), c.add(side), c.add(new P(0, 0, -w * 0.55)), c.add(new P(-side.x(), -side.y(), side.z()))};
    }

    private static P moved(V v, double gape, double beat) {
        double y = v.at.y(), z = v.at.z();
        if (v.jaw) {
            double a = Math.toRadians(-38) * gape, c = Math.cos(a), s = Math.sin(a), h = y - LIP, l = z - CORNER + 0.2;
            y = LIP + h * c + l * s;
            z = CORNER - 0.2 - h * s + l * c;
        }
        double back = Math.clamp((1.4 - z) / 3.6, 0, 1.2);
        return new P(v.at.x() + 0.5 * back * back * Math.sin(z * 0.9 + beat) + 0.04 * Math.sin(beat), y, z);
    }

    /** @param gape 0: its mouth is shut, 1: wide open @param beat where its tail is, in radians */
    public ShipModel.Mesh pose(double gape, double beat) {
        ShipModel.Mesh mesh = new ShipModel.Mesh();
        for (V[] f : faces) {
            P[] p = new P[4];
            float[] uv = new float[8];
            for (int i = 0; i < 4; i++) {
                p[i] = moved(f[i], gape, beat);
                uv[i * 2] = f[i].u;
                uv[i * 2 + 1] = f[i].v;
            }
            P n = p[2].sub(p[0]).cross(p[3].sub(p[1]));
            if (n.length() > 1e-9) mesh.quads.add(new ShipModel.Quad(p[0], p[1], p[2], p[3], uv, n.mul(1 / n.length()), false));
        }
        return mesh;
    }
}
