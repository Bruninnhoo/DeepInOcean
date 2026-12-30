package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * The {@link Pescador} in his boat, drawn the right way up: he is turned over where he is put. A bent man in oilskins with arms much too long, a hood with hardly a face in it, a rod,
 * and a lantern. Waterline of the boat at the origin, it lies along z, he looks along +x. Few faces, hard edges. Painted by tools/PescadorTexture. Plain Java.
 */
public final class PescadorBody {
    // Where things are in the picture, in parts of it: x, y, width, height
    private static final float[] WOOD = {0, 0, 0.5f, 0.5f}, COAT = {0.5f, 0, 0.5f, 0.5f}, FACE = {0, 0.5f, 0.25f, 0.5f}, SKIN = {0.25f, 0.5f, 0.25f, 0.5f}, DARK = {0.5f, 0.5f, 0.25f, 0.5f}, GLOW = {0.75f, 0.5f, 0.25f, 0.5f};
    /** Of the rod. */
    public static final P TIP = new P(2.3, 1.55, 0.2);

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
            double s = 2 * Math.PI * k / sides, t = 2 * Math.PI * (k + 1) / sides, u = k / (double) sides, w = (k + 1) / (double) sides;
            P p = side.mul(Math.cos(s)).add(up.mul(Math.sin(s))), q = side.mul(Math.cos(t)).add(up.mul(Math.sin(t)));
            face(mid, a.add(p.mul(ra)), a.add(q.mul(ra)), b.add(q.mul(rb)), b.add(p.mul(rb)), in, u, from, w, from, w, to, u, to);
        }
    }

    /** Six corners around that point, wider across than from front to back; uneven. */
    private static P[] ring(P at, double deep, double wide, int seed) {
        P[] p = new P[6];
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 3 * i + Math.PI / 6, r = 1 + 0.13 * Math.sin(i * 2.7 + seed * 1.9);
            p[i] = at.add(new P(Math.cos(a) * deep * r, 0.04 * Math.sin(i * 1.7 + seed), Math.sin(a) * wide * r));
        }
        return p;
    }

    private void loft(P[] a, P[] b, float[] in, double from, double to) {
        P mid = new P(0, 0, 0);
        for (P p : a) mid = mid.add(p.mul(1.0 / 12));
        for (P p : b) mid = mid.add(p.mul(1.0 / 12));
        for (int i = 0; i < 6; i++) {
            int k = (i + 1) % 6;
            face(mid, a[i], a[k], b[k], b[i], in, i / 6.0, from, (i + 1) / 6.0, from, (i + 1) / 6.0, to, i / 6.0, to);
        }
    }

    /** The boat, in ribs along z: a point of its side. */
    private static P plank(int i, int row, int side) {
        double t = i / 6.0 * 2 - 1, wide = 0.62 * (1 - Math.pow(Math.abs(t), 2.6)) + 0.03;
        double[] out = {0.25, 0.8, 1}, up = {-0.26, -0.06, 0.32};
        return new P(side * wide * out[row], up[row] + 0.2 * t * t * (row == 2 ? 1 : 0.6), 1.65 * t);
    }

    private void boat() {
        P above = new P(0, 0.5, 0), below = new P(0, -5, 0);
        for (int i = 0; i < 6; i++) {
            double u = i % 3 / 3.0, w = u + 1 / 3.0;
            for (int s = -1; s <= 1; s += 2) for (int row = 0; row < 2; row++) {
                if (i == 4 && s > 0 && row == 1) continue;   // a board is gone
                P a = plank(i, row, s), b = plank(i + 1, row, s), c = plank(i + 1, row + 1, s), d = plank(i, row + 1, s);
                double v = row * 0.33;
                face(above, a, b, c, d, WOOD, u, v, w, v, w, v + 0.33, u, v + 0.33);
                P in = a.add(c).mul(0.5), away = in.add(in.sub(new P(0, 0.4, in.z())).mul(5));
                face(away, a.mul(0.97), b.mul(0.97), c.mul(0.97), d.mul(0.97), WOOD, u, v, w, v, w, v + 0.33, u, v + 0.33);
            }
            face(above, plank(i, 0, -1), plank(i + 1, 0, -1), plank(i + 1, 0, 1), plank(i, 0, 1), WOOD, u, 0.7, w, 0.7, w, 0.98, u, 0.98);
            face(below, plank(i, 0, -1).add(new P(0, 0.03, 0)), plank(i + 1, 0, -1).add(new P(0, 0.03, 0)), plank(i + 1, 0, 1).add(new P(0, 0.03, 0)), plank(i, 0, 1).add(new P(0, 0.03, 0)), WOOD, u, 0.7, w, 0.7, w, 0.98, u, 0.98);
        }
        for (double z : new double[] {-0.75, 0.1}) bone(new P(-0.55, 0.12, z), new P(0.55, 0.12, z), 0.09, 0.09, 4, WOOD, 0, 0.6);
    }

    /** @param pull 0 to 1: how hard he hauls */
    public ShipModel.Mesh pose(double time, double pull) {
        mesh = new ShipModel.Mesh();
        boat();
        double sway = 0.03 * Math.sin(time * 0.06), lean = 0.12 * pull * Math.sin(time * 0.35);
        P hip = new P(-0.12, 0.2, 0.1), chest = new P(-0.12 - lean, 0.68, 0.1 + sway), neck = new P(0.08 - lean, 1.02, 0.1 + sway), crown = new P(0.13 - lean * 1.3, 1.4, 0.1 + sway * 1.5);
        // His coat, and the rags of it over the thwart
        P[] a = ring(hip, 0.3, 0.36, 1), b = ring(chest, 0.27, 0.37, 2), c = ring(neck, 0.15, 0.2, 3);
        loft(a, b, COAT, 0.98, 0.45);
        loft(b, c, COAT, 0.45, 0.2);
        for (int i = 0; i < 6; i++) {
            P tip = a[i].add(new P((a[i].x() - hip.x()) * 0.35, -0.16 - 0.1 * (i * 5 % 3), (a[i].z() - hip.z()) * 0.35 + 0.03 * Math.sin(time * 0.08 + i)));
            face(hip.add(new P(0, -0.1, 0)), a[i], a[(i + 1) % 6], tip, tip, COAT, i / 6.0, 0.7, (i + 1) / 6.0, 0.7, i / 6.0 + 0.08, 0.98, i / 6.0 + 0.08, 0.98);
        }
        for (int s = -1; s <= 1; s += 2) bone(new P(0.05, 0.2, 0.1 + s * 0.17), new P(0.42, 0.0, 0.1 + s * 0.2), 0.12, 0.09, 4, COAT, 0.5, 0.95);
        // The hood stands open to the front
        P[] h = ring(crown.add(new P(-0.03, -0.12, 0)), 0.2, 0.21, 4), top = ring(crown.add(new P(-0.08, 0.06, 0)), 0.07, 0.07, 5);
        loft(c, h, COAT, 0.3, 0.05);
        loft(h, top, COAT, 0.2, 0.02);
        // In it a long pale face, more jaw than anything else
        P brow = crown.add(new P(0.21, -0.07, 0)), chin = crown.add(new P(0.3 + 0.03 * pull, -0.62 - 0.1 * pull, 0)), behind = crown.add(new P(-0.1, -0.3, 0));
        P l = crown.add(new P(0.12, -0.2, 0.13)), r = crown.add(new P(0.12, -0.2, -0.13)), nose = crown.add(new P(0.31, -0.24, 0));
        face(behind, l, brow, nose, nose, FACE, 0.02, 0.35, 0.5, 0.02, 0.5, 0.45, 0.5, 0.45);
        face(behind, brow, r, nose, nose, FACE, 0.5, 0.02, 0.98, 0.35, 0.5, 0.45, 0.5, 0.45);
        face(behind, l, nose, chin, chin, FACE, 0.02, 0.35, 0.5, 0.45, 0.5, 0.98, 0.5, 0.98);
        face(behind, nose, r, chin, chin, FACE, 0.5, 0.45, 0.98, 0.35, 0.5, 0.98, 0.5, 0.98);
        face(new P(5, 1, 0), l, r, chin, chin, DARK, 0.1, 0.1, 0.9, 0.1, 0.5, 0.9, 0.5, 0.9);
        // The rod, thin and bent, and two arms with an elbow too far out
        P butt = new P(0.3 - lean, 0.42, 0.1), grip = new P(0.82 - lean, 0.78, 0.13), bend = new P(1.65, 1.42 + 0.1 * pull, 0.17);
        bone(butt, grip, 0.03, 0.027, 4, WOOD, 0, 0.5);
        bone(grip, bend, 0.027, 0.018, 4, WOOD, 0, 0.7);
        bone(bend, TIP, 0.018, 0.006, 3, WOOD, 0, 0.7);
        for (int s = -1; s <= 1; s += 2) {
            P shoulder = chest.add(new P(0.02, 0.16, s * 0.3)), hand = s > 0 ? grip : butt.to(grip, 0.35), elbow = shoulder.to(hand, 0.5).add(new P(-0.05, -0.18, s * 0.42));
            bone(shoulder, elbow, 0.13, 0.08, 4, COAT, 0.4, 0.8);
            bone(elbow, hand, 0.06, 0.035, 4, SKIN, 0, 0.7);
            for (int f = 0; f < 3; f++) bone(hand, hand.add(new P(0.05 + 0.04 * f, 0.03 - 0.07 * f, -s * 0.13)), 0.022, 0.006, 3, SKIN, 0.6, 1);
        }
        // Where his lantern hangs
        bone(new P(0, 0.4, -1.35), new P(0, 1.1, -1.3), 0.03, 0.025, 4, WOOD, 0, 0.6);
        bone(new P(0, 1.08, -1.3), new P(0.3, 1.02, -1.3), 0.022, 0.02, 4, WOOD, 0, 0.4);
        for (double y : new double[] {0.66, 0.9}) bone(new P(0.3, y, -1.3), new P(0.3, y + 0.05, -1.3), 0.12, 0.1, 6, DARK, 0.1, 0.4);
        return mesh;
    }

    /** What shines by itself: the lantern, and two eyes in the hood. */
    public ShipModel.Mesh glow(double time, double pull) {
        mesh = new ShipModel.Mesh();
        bone(new P(0.3, 0.71, -1.3), new P(0.3, 0.9, -1.3), 0.075, 0.075, 6, GLOW, 0.05, 0.6);
        double sway = 0.03 * Math.sin(time * 0.06), lean = 0.12 * pull * Math.sin(time * 0.35);
        P crown = new P(0.13 - lean * 1.3, 1.4, 0.1 + sway * 1.5);
        for (int s = -1; s <= 1; s += 2) {
            P e = crown.add(new P(0.235, -0.185, s * 0.062)), up = new P(0.01, 0.022, 0), side = new P(-0.02 * 1, 0, s * 0.026);
            face(crown.add(new P(-1, 0, 0)), e.add(up), e.add(side), e.sub(up), e.sub(side), GLOW, 0.4, 0.75, 0.6, 0.85, 0.4, 0.95, 0.2, 0.85);
        }
        return mesh;
    }
}
