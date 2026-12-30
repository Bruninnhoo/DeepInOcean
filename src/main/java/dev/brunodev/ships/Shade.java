package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;
import dev.brunodev.ships.ShipModel.Quad;
import dev.brunodev.ships.ShipModel.Solid;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Soft shadows in corners, under tables and between things: how much of its surroundings every corner of a face sees. Plain Java, worked out once. */
public final class Shade {
    private static final double REACH = 1.3, STRENGTH = 0.62;
    private static final double[][] RAYS = rays();

    private final Map<Long, List<double[]>> cells = new HashMap<>();

    public Shade(List<Solid> solids) {
        for (Solid s : solids) {
            double[] box = {s.x0(), s.y0(), s.z0(), s.x1(), s.y1(), s.z1()};
            for (int x = cell(box[0] - REACH); x <= cell(box[3] + REACH); x++) for (int y = cell(box[1] - REACH); y <= cell(box[4] + REACH); y++) for (int z = cell(box[2] - REACH); z <= cell(box[5] + REACH); z++) {
                cells.computeIfAbsent(key(x, y, z), k -> new ArrayList<>()).add(box);
            }
        }
    }

    private static int cell(double v) {
        return (int) Math.floor(v / 2);
    }

    private static long key(int x, int y, int z) {
        return (x + 512L) << 20 | (y + 512L) << 10 | z + 512L;
    }

    /** Evenly over a sphere; whatever points into the face is skipped later. */
    private static double[][] rays() {
        double[][] rays = new double[28][];
        for (int i = 0; i < rays.length; i++) {
            double y = 1 - (i + 0.5) * 2 / rays.length, r = Math.sqrt(1 - y * y), a = i * 2.399963;
            rays[i] = new double[] {Math.cos(a) * r, y, Math.sin(a) * r};
        }
        return rays;
    }

    /** Four numbers per face, 1 in the open. */
    public float[] of(List<Quad> quads) {
        float[] light = new float[quads.size() * 4];
        Arrays.fill(light, 1);
        IntStream.range(0, quads.size()).parallel().forEach(i -> {
            Quad q = quads.get(i);
            if (q.glows() || isCurvedSkin(q)) return;
            P mid = q.a().to(q.c(), 0.5);
            P[] corners = {q.a(), q.b(), q.c(), q.d()};
            // A little off the edge, or a corner would sit right in the next wall
            for (int k = 0; k < 4; k++) light[i * 4 + k] = (float) at(corners[k].to(mid, 0.08).add(q.normal().mul(0.03)), q.normal());
        });
        return light;
    }

    /** Outside of the hull where it narrows. What is solid there goes in steps, and every step would throw a stripe of shadow on the plates. */
    private static boolean isCurvedSkin(Quad q) {
        for (P p : new P[] {q.a(), q.b(), q.c(), q.d()}) {
            if (p.z() > -20.5 && p.z() < 9.9 || p.x() * q.normal().x() < -1e-6 || Math.abs(Math.abs(p.x()) - ShipModel.halfWidth(p.z() - 1e-6, p.y())) > 0.05) return false;
        }
        return Math.abs(q.normal().y()) < 0.95;
    }

    private double at(P p, P n) {
        List<double[]> near = cells.get(key(cell(p.x()), cell(p.y()), cell(p.z())));
        if (near == null) return 1;
        double sum = 0, dark = 0;
        for (double[] d : RAYS) {
            double cos = d[0] * n.x() + d[1] * n.y() + d[2] * n.z();
            if (cos < 0.05) continue;
            sum += cos;
            double hit = REACH;
            for (double[] b : near) hit = Math.min(hit, hit(b, p, d));
            dark += cos * (1 - hit / REACH);
        }
        return 1 - STRENGTH * Math.min(1, 1.25 * dark / sum);
    }

    /** How far to this box; things around the point itself, like the outline of a winch, throw no shadow on it. */
    private static double hit(double[] b, P p, double[] d) {
        double x = p.x(), y = p.y(), z = p.z();
        if (x > b[0] && x < b[3] && y > b[1] && y < b[4] && z > b[2] && z < b[5]) return REACH;
        double near = 0, far = REACH;
        for (int i = 0; i < 3; i++) {
            double o = i == 0 ? x : i == 1 ? y : z, t0 = (b[i] - o) / d[i], t1 = (b[i + 3] - o) / d[i];
            near = Math.max(near, Math.min(t0, t1));
            far = Math.min(far, Math.max(t0, t1));
        }
        return near < far ? near : REACH;
    }
}
