package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/** A flame on the floor: blades of fire around a pale heart, bent at the middle, on a burnt patch. Few faces, hard edges, never still. Painted by tools/FogoTexture. Plain Java. */
public final class FogoBody {
    // Where things are in the picture, in parts of it: x, y, width, height; the tips are up
    private static final float[] OUTER = {0, 0, 0.5f, 1}, HEART = {0.5f, 0, 0.5f, 0.5f}, BURNT = {0.5f, 0.5f, 0.5f, 0.5f};
    private ShipModel.Mesh mesh;

    private void face(P inside, P a, P b, P c, P d, float[] in, double... at) {
        P n = c.sub(a).cross(d.sub(b)), out = a.add(b).add(c).add(d).mul(0.25).sub(inside);
        if (n.length() < 1e-9) return;
        float[] uv = new float[8];
        for (int i = 0; i < 8; i++) uv[i] = in[i % 2] + in[2 + i % 2] * (float) Math.clamp(at[i], 0.02, 0.98);
        if (n.x() * out.x() + n.y() * out.y() + n.z() * out.z() > 0) mesh.quads.add(new ShipModel.Quad(a, b, c, d, uv, n.unit(), false));
        else mesh.quads.add(new ShipModel.Quad(d, c, b, a, new float[] {uv[6], uv[7], uv[4], uv[5], uv[2], uv[3], uv[0], uv[1]}, n.mul(-1 / n.length()), false));
    }

    private static P corner(P mid, double r, double turn, int i) {
        double a = turn + i * 2 * Math.PI / 3;
        return mid.add(new P(Math.cos(a) * r, 0, Math.sin(a) * r));
    }

    /** One blade: wide at a third of its height, then to a point. */
    private void blade(P foot, P belly, P tip, double r, double turn, float[] in) {
        for (int i = 0; i < 3; i++) {
            double u = i / 3.0, w = u + 1 / 3.0;
            P a = corner(foot, r * 0.7, turn, i), b = corner(foot, r * 0.7, turn, i + 1), c = corner(belly, r, turn + 0.5, i + 1), d = corner(belly, r, turn + 0.5, i);
            face(foot.to(belly, 0.5), a, b, c, d, in, u, 1, w, 1, w, 0.6, u, 0.6);
            face(belly, d, c, tip, tip, in, u, 0.6, w, 0.6, (u + w) / 2, 0, (u + w) / 2, 0);
        }
    }

    private static double some(int seed, int i) {
        int n = (seed * 7349 + i * 2654435) * 1274126177;
        return ((n ^ n >>> 15) & 0xFFF) / 4095.0;
    }

    /** @param size 0 to 1 */
    public ShipModel.Mesh pose(int seed, double time, double size) {
        mesh = new ShipModel.Mesh();
        double wide = 0.2 + 0.8 * size;
        P under = new P(0, -5, 0);
        for (int i = 0; i < 3; i++) {
            P[] p = new P[4];
            double[] at = new double[8];
            for (int k = 0; k < 4; k++) {
                double a = k == 3 ? 0 : (i * 2 + k) * Math.PI / 3 + seed, r = k == 3 ? 0 : (0.42 + 0.22 * some(seed, 40 + (i * 2 + k) % 6)) * wide;
                p[k] = new P(Math.cos(a) * r, 0.012, Math.sin(a) * r);
                at[k * 2] = 0.5 + Math.cos(a) * r * 0.7;
                at[k * 2 + 1] = 0.5 + Math.sin(a) * r * 0.7;
            }
            face(under, p[0], p[1], p[2], p[3], BURNT, at);
        }
        int n = size < 0.4 ? 3 : size < 0.75 ? 4 : 6;
        for (int i = 0; i <= n; i++) {
            boolean heart = i == n;
            double around = i * 2 * Math.PI / n + some(seed, i) * 0.9, out = heart ? 0 : (0.16 + 0.12 * some(seed, i + 10)) * wide, beat = time * (0.32 + 0.2 * some(seed, i + 20)) + some(seed, i + 30) * 6.3;
            // It leaps up and falls back, sharply
            double leap = 1 + 0.22 * Math.sin(beat) + 0.12 * Math.sin(beat * 2.7 + 1), high = (heart ? 0.55 : 0.6 + 0.6 * some(seed, i + 50)) * (0.25 + 0.75 * size) * leap;
            double x = Math.cos(around) * out, z = Math.sin(around) * out, sway = 0.13 * wide;
            P foot = new P(x, 0.01, z), belly = new P(x * 1.25 + sway * 0.3 * Math.sin(beat * 0.8), high * 0.36, z * 1.25 + sway * 0.3 * Math.cos(beat * 0.7));
            P tip = new P(x * 0.5 + sway * Math.sin(beat * 0.8 + 1.2), high, z * 0.5 + sway * Math.cos(beat * 0.6 + 0.4));
            blade(foot, belly, tip, (heart ? 0.15 : 0.14 + 0.05 * some(seed, i + 60)) * wide, around + 0.15 * Math.sin(beat), heart ? HEART : OUTER);
        }
        return mesh;
    }
}
