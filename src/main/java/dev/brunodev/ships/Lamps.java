package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;
import dev.brunodev.ships.ShipModel.Quad;
import dev.brunodev.ships.ShipModel.Solid;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Where the light of the ship's own lamps gets to: each only shines around itself, and not through walls. Plain Java; for the ship itself worked out once. */
public final class Lamps {
    /** @param range blocks to where nothing is left of it @param level block light right at the lamp */
    public record Lamp(P at, double range, double level) {}

    /** Searchlights on the roof of the bridge, and where they point: along the bow, a little down. */
    public static final List<P> SEARCHLIGHTS = List.of(new P(-2.8, ShipModel.ROOF_TOP + 0.52, -12.3), new P(2.8, ShipModel.ROOF_TOP + 0.52, -12.3));
    public static final P AIM = new P(0, -0.085, 1).unit();
    /** Cosines of where the beam starts to fade, and of where it ends; blocks in which it loses most of its strength. The shader has the same ones. */
    private static final double BRIGHT = 0.99, EDGE = 0.95, BEAM = 90;

    private final List<Lamp> lamps = new ArrayList<>();
    private final Map<Long, List<double[]>> cells = new HashMap<>();
    private final List<double[]> boxes = new ArrayList<>();

    public Lamps(ShipModel model) {
        for (Solid s : model.solids) {
            double[] box = {s.x0(), s.y0(), s.z0(), s.x1(), s.y1(), s.z1()};
            boxes.add(box);
            for (int x = cell(box[0] - 0.5); x <= cell(box[3] + 0.5); x++) for (int y = cell(box[1] - 0.5); y <= cell(box[4] + 0.5); y++) for (int z = cell(box[2] - 0.5); z <= cell(box[5] + 0.5); z++) {
                cells.computeIfAbsent(key(x, y, z), k -> new ArrayList<>()).add(box);
            }
        }
        // Whatever glows on the ship itself is a lamp
        List<List<P>> found = new ArrayList<>();
        java.util.Set<P> small = new java.util.HashSet<>();
        for (ShipModel.Mesh mesh : List.of(model.hull, model.house, model.below)) for (Quad q : mesh.quads) {
            if (!q.glows()) continue;
            P mid = q.a().to(q.c(), 0.5);
            List<P> group = null;
            for (List<P> g : found) if (g.get(0).sub(mid).length() < 0.9) group = g;
            if (group == null) found.add(group = new ArrayList<>());
            if (isSmall(q)) small.add(mid);
            group.add(mid);
        }
        for (List<P> group : found) {
            P sum = new P(0, 0, 0);
            for (P p : group) sum = sum.add(p);
            P at = sum.mul(1.0 / group.size());
            if (SEARCHLIGHTS.stream().anyMatch(s -> s.sub(at).length() < 1)) continue;
            boolean flood = at.y() > 15;   // up on the mast, over the work deck
            if (small.contains(group.get(0))) lamps.add(new Lamp(at, 2.8, 9));
            else lamps.add(new Lamp(at, flood ? 24 : 8.5, flood ? 15 : 13));
        }
    }

    /** Screens and the lamp over the charts only light what is right in front of them. */
    private static boolean isSmall(Quad q) {
        float u = (q.uv()[0] + q.uv()[4]) / 2, v = (q.uv()[1] + q.uv()[5]) / 2;
        int slot = (int) (v * 16) * 16 + (int) (u * 16);
        return slot == ShipModel.Mat.RADAR.slot() || slot == ShipModel.Mat.SONAR.slot() || slot == ShipModel.Mat.LENS.slot();
    }

    public List<Lamp> all() {
        return lamps;
    }

    /** Which of the six rooms below this is, three on each floor, from aft; -1 for anywhere else. */
    public static int room(double x, double y, double z) {
        if (y < 0.5 || y > ShipModel.DECK - 0.15 || Math.abs(x) > 6 || z < ShipModel.HOLD_AFT || z > ShipModel.HOLD_FORE) return -1;
        return (y < ShipModel.TWEEN - 0.15 ? 0 : 3) + (z < ShipModel.ENGINE_BULKHEAD ? 0 : z < ShipModel.FISH_BULKHEAD ? 1 : 2);
    }

    /** Is this in a room where the lamps are broken? */
    public static boolean isSmashed(int smashed, double x, double y, double z) {
        if (smashed == 0) return false;
        int room = room(x, y, z);
        return room >= 0 && (smashed >> room & 1) != 0;
    }

    private static int cell(double v) {
        return (int) Math.floor(v / 2);
    }

    private static long key(int x, int y, int z) {
        return (x + 512L) << 20 | (y + 512L) << 10 | z + 512L;
    }

    /** Block light for each corner of each face, 0 to 15: of the lamps, or of the searchlights. */
    public float[] of(List<Quad> quads, boolean beam) {
        float[] light = new float[quads.size() * 4];
        IntStream.range(0, quads.size()).parallel().forEach(i -> {
            Quad q = quads.get(i);
            P mid = q.a().to(q.c(), 0.5);
            P[] corners = {q.a(), q.b(), q.c(), q.d()};
            for (int k = 0; k < 4; k++) {
                P p = corners[k].to(mid, 0.08).add(q.normal().mul(0.04));
                light[i * 4 + k] = (float) (beam ? beam(p, q.normal()) : at(p, q.normal()));
            }
        });
        return light;
    }

    /** Block light for something at this point of the ship. */
    public double at(double x, double y, double z) {
        return at(new P(x, y, z), null);
    }

    public double beam(double x, double y, double z) {
        return beam(new P(x, y, z), null);
    }

    private double at(P p, P normal) {
        double best = 0;
        for (Lamp lamp : lamps) {
            P way = lamp.at.sub(p);
            double far = way.length();
            if (far >= lamp.range) continue;
            double light = lamp.level * (1 - far / lamp.range) * facing(way, far, normal);
            if (light > best && isClear(p, lamp.at)) best = light;
        }
        return best;
    }

    private double beam(P p, P normal) {
        double best = 0;
        for (P lamp : SEARCHLIGHTS) {
            P way = lamp.sub(p);
            double far = way.length();
            if (far < 0.5) continue;
            double mid = -(way.x() * AIM.x() + way.y() * AIM.y() + way.z() * AIM.z()) / far;
            if (mid <= EDGE) continue;
            double t = Math.min(1, (mid - EDGE) / (BRIGHT - EDGE)), light = 15 * t * t * (3 - 2 * t) * Math.exp(-far / BEAM) * facing(way, far, normal);
            if (light > best && isClear(p, lamp)) best = light;
        }
        return best;
    }

    /** Blocks from here to the first thing in the way, at most max. For the flashlights: what is behind it stays dark. */
    public double reach(P from, P aim, double max) {
        double best = max;
        for (double[] b : boxes) {
            if (isIn(b, from)) continue;
            double t = enter(b, from, aim.x(), aim.y(), aim.z(), best);
            if (t >= 0) best = t;
        }
        return best;
    }

    /** What faces away still gets a little, from the walls around. */
    private static double facing(P way, double far, P n) {
        if (n == null || far < 1e-6) return 1;
        double cos = (way.x() * n.x() + way.y() * n.y() + way.z() * n.z()) / far;
        return 0.45 + 0.55 * Math.sqrt(Math.max(0, cos));
    }

    /** Nothing solid between them. What either of them is inside of does not count. */
    private boolean isClear(P from, P to) {
        double dx = to.x() - from.x(), dy = to.y() - from.y(), dz = to.z() - from.z(), length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double end = 1 - 0.25 / Math.max(length, 0.25);   // the lamp's own housing
        long last = Long.MIN_VALUE;
        int steps = (int) Math.ceil(length);
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) Math.max(1, steps);
            long key = key(cell(from.x() + dx * t), cell(from.y() + dy * t), cell(from.z() + dz * t));
            if (key == last) continue;
            last = key;
            for (double[] b : cells.getOrDefault(key, List.of())) if (hits(b, from, to, dx, dy, dz, end)) return false;
        }
        return true;
    }

    private static boolean hits(double[] b, P from, P to, double dx, double dy, double dz, double end) {
        return !isIn(b, from) && !isIn(b, to) && enter(b, from, dx, dy, dz, end) >= 0;
    }

    /** How many times the way there is to this box, -1 when it is not met before the end. */
    private static double enter(double[] b, P from, double dx, double dy, double dz, double end) {
        double near = 0, far = end;
        for (int i = 0; i < 3; i++) {
            double o = i == 0 ? from.x() : i == 1 ? from.y() : from.z(), d = i == 0 ? dx : i == 1 ? dy : dz;
            if (Math.abs(d) < 1e-9) {
                if (o <= b[i] || o >= b[i + 3]) return -1;
                continue;
            }
            double t0 = (b[i] - o) / d, t1 = (b[i + 3] - o) / d;
            near = Math.max(near, Math.min(t0, t1));
            far = Math.min(far, Math.max(t0, t1));
        }
        return near < far ? near : -1;
    }

    private static boolean isIn(double[] b, P p) {
        return p.x() > b[0] && p.x() < b[3] && p.y() > b[1] && p.y() < b[4] && p.z() > b[2] && p.z() < b[5];
    }
}
