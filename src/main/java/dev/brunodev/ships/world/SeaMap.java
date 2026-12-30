package dev.brunodev.ships.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the sea is like at every place: the port's island, the bottom, icebergs and rocks, and where the fish are. The same seed always gives
 * the same sea, however far out. The port is at the origin and its berth faces east (+X). Plain Java.
 */
public final class SeaMap {
    /** The topmost layer of water. */
    public static final int WATER = 62;
    /** Nothing in the way this close to the port. */
    private static final double HARBOR = 170;
    private static final int CELL = 96;
    /** New fish come once a day of the game. */
    public static final int STAY = 24000;

    /** Ice or rock in the water. x, z: its middle; r: radius at the waterline; h: height above it. */
    public record Obstacle(double x, double z, double r, double h, boolean rock, long seed) {
        /** How far out this point is: 0 in the middle, 1 at the edge. The edge is ragged. */
        double out(double px, double pz) {
            double dx = px - x, dz = pz - z, a = Math.atan2(dz, dx), s = (seed & 1023) / 160.0;
            return Math.hypot(dx, dz) / (r * (1 + 0.2 * Math.sin(3 * a + s) + 0.1 * Math.sin(5 * a + s * 2.3)));
        }

        /** Top of it at this point, in blocks above the waterline; below 0 where there is none. */
        public double top(double px, double pz) {
            double t = out(px, pz);
            if (t >= 1) return -1;
            double lump = 0.55 + 0.45 * smoothNoise(seed, px / 5, pz / 5);
            return rock ? h * (1 - t) * lump + 1 : h * (1 - t * t * t) * lump + 1;
        }

        /** How deep it goes at this point, in blocks below the waterline; most of an iceberg is down there. */
        public double depth(double px, double pz) {
            double t = out(px, pz) / 1.25;
            return t >= 1 ? 0 : rock ? 60 * (1 - t) + 4 : (3 + h * 1.7) * Math.sqrt(1 - t);
        }
    }

    /** A region full of fish. kilos: what there is to catch, before anybody comes. */
    public record School(long id, double x, double z, double r, double kilos) {}

    /** A fishing ground, as the chart on the bridge has it. id: its place in the list; note: what somebody scribbled beside it. */
    public record Region(int id, String name, String note, double x, double z, double r) {}

    private final long seed;
    private final List<Region> regions;
    /** Kilos taken out of each school. */
    private final Map<Long, Float> taken = new HashMap<>();

    public SeaMap(long seed) {
        this.seed = seed;
        regions = chart();
    }

    // ---- chance ----

    private static long mix(long h) {
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return h ^ h >>> 31;
    }

    private static long hash(long seed, long x, long z) {
        return mix(mix(seed + x * 0x9E3779B97F4A7C15L) + z * 0xC2B2AE3D27D4EB4FL);
    }

    /** The n-th number from 0 to 1 that belongs to this hash. */
    private static double part(long hash, int n) {
        return (mix(hash + n * 0x632BE59BD9B4E019L) >>> 11) * 0x1.0p-53;
    }

    static double smoothNoise(long seed, double x, double z) {
        long x0 = (long) Math.floor(x), z0 = (long) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = part(hash(seed, x0, z0), 0), b = part(hash(seed, x0 + 1, z0), 0), c = part(hash(seed, x0, z0 + 1), 0), d = part(hash(seed, x0 + 1, z0 + 1), 0);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    // ---- ground ----

    /** The topmost solid block, without ice and rocks. */
    public int ground(int x, int z) {
        double bottom = 30 + 9 * smoothNoise(seed + 1, x / 90.0, z / 90.0) + 3 * smoothNoise(seed + 2, x / 17.0, z / 17.0);
        // The island: an oval west of the quay, with a hill for the lighthouse
        double ragged = 0.22 * (smoothNoise(seed + 3, x / 22.0, z / 22.0) - 0.5);
        double d = Math.hypot((x + 74) / 60.0, z / 66.0) + ragged;
        double hill = Math.hypot((x + 84) / 34.0, z / 38.0) + ragged;
        double land = d < 1 ? WATER + Math.min(2.4, (1 - d) * 16) + 17 * smooth(1 - hill) + (d < 0.9 ? 1.2 * smoothNoise(seed + 4, x / 7.0, z / 7.0) * smooth((-32.0 - x) / 10) : 0) : WATER - (d - 1) * 75;
        if (x > -8 && land > 46) land = 46;   // deep enough for the ship
        if (x <= -8 && x >= -32 && Math.abs(z) <= 38) land = WATER + 1;
        return (int) Math.floor(Math.max(bottom, land));
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ---- in the way ----

    /** Everything that reaches into this rectangle. */
    public List<Obstacle> obstacles(double x0, double z0, double x1, double z1) {
        List<Obstacle> found = new ArrayList<>();
        double most = 30;
        for (int cx = (int) Math.floor((x0 - most) / CELL); cx <= Math.floor((x1 + most) / CELL); cx++) {
            for (int cz = (int) Math.floor((z0 - most) / CELL); cz <= Math.floor((z1 + most) / CELL); cz++) {
                Obstacle o = obstacle(cx, cz);
                if (o != null && o.x > x0 - most && o.x < x1 + most && o.z > z0 - most && o.z < z1 + most) found.add(o);
            }
        }
        return found;
    }

    private Obstacle obstacle(int cx, int cz) {
        long h = hash(seed + 10, cx, cz);
        double x = (cx + 0.25 + part(h, 1) * 0.5) * CELL, z = (cz + 0.25 + part(h, 2) * 0.5) * CELL, far = Math.hypot(x, z);
        // More of them, and bigger ones, the farther out
        if (far < HARBOR || part(h, 0) > Math.min(0.65, 0.2 + (far - HARBOR) / 1600)) return null;
        double size = part(h, 3) * part(h, 3) * Math.min(1, 0.4 + far / 1500);
        boolean rock = part(h, 4) < 0.22;
        return rock ? new Obstacle(x, z, 4 + size * 7, 5 + size * 12, true, h) : new Obstacle(x, z, 6 + size * 15, 5 + size * 20, false, h);
    }

    // ---- fish ----

    /** Where they are: as many blocks from the port, and which way, in degrees from +X towards +Z. The farther, the bigger. */
    private static final double[][] PLACES = {{380, -52, 105}, {450, 48, 110}, {780, 3, 120}, {880, -47, 125}, {1200, 29, 135}, {1420, -23, 140}, {2000, 7, 160}};
    private static final String[][] NAMES = {{"Banco das Gaivotas", "Água mansa. Bom para aprender."}, {"Baixio do Avô", "O velho pescava aqui de barco a remo."}, {"Canal do Sino", "Às vezes toca. Não há sino nenhum."}, {"Vala Fria", "Peixe gordo. Levem casaco."},
        {"Campo de Destroços", "O que caiu dos outros navios ainda boia."}, {"Fossa dos Surdos", "Ninguém respondeu pelo rádio."}, {"A Boca", "Aqui o papel está rasgado."}};

    private List<Region> chart() {
        List<Region> all = new ArrayList<>();
        for (int i = 0; i < PLACES.length; i++) {
            long h = hash(seed + 30, i, 0);
            double far = PLACES[i][0] * (0.96 + 0.08 * part(h, 1)), a = Math.toRadians(PLACES[i][1] + 6 * part(h, 2) - 3);
            all.add(new Region(i, NAMES[i][0], NAMES[i][1], Math.cos(a) * far, Math.sin(a) * far, PLACES[i][2]));
        }
        return List.copyOf(all);
    }

    /** The fishing grounds, the nearest to the port first. */
    public List<Region> regions() {
        return regions;
    }

    /** What is there today: every day of the game the fish come back, more of them the farther out. */
    private School school(Region r, long time) {
        long cell = hash(seed + 20, r.id, 0), h = hash(cell, Math.floorDiv(time + Math.floorMod(cell, STAY), STAY), 0);
        return new School(h, r.x, r.z, r.r, (150 + part(h, 4) * 60) * (1 + Math.hypot(r.x, r.z) / 1000));
    }

    /** Those that begin no farther away than that, and are not fished out. */
    public List<School> schools(double x, double z, double reach, long time) {
        List<School> found = new ArrayList<>();
        for (Region r : regions) {
            School s = school(r, time);
            if (left(s) > 1 && Math.hypot(s.x - x, s.z - z) < reach + s.r) found.add(s);
        }
        return found;
    }

    /** Kilos that are still there. */
    public double left(School s) {
        return Math.max(0, s.kilos - taken.getOrDefault(s.id, 0f));
    }

    /** How well the net fills here: next to nothing in the open sea, 1 and more in the middle of a fishing ground. */
    public double density(double x, double z, long time) {
        double best = 0.03;
        for (School s : schools(x, z, 0, time)) best = Math.max(best, density(s, x, z));
        return best;
    }

    private double density(School s, double x, double z) {
        return 1.6 * smooth((1 - Math.hypot(s.x - x, s.z - z) / s.r) * 2) * Math.min(1, 0.3 + left(s) / s.kilos);
    }

    /** That much was caught here. */
    public void take(double x, double z, long time, float kilos) {
        School best = null;
        for (School s : schools(x, z, 0, time)) if (Math.hypot(s.x - x, s.z - z) < s.r && (best == null || density(s, x, z) > density(best, x, z))) best = s;
        if (best != null) taken.merge(best.id, kilos, Float::sum);
    }
}
