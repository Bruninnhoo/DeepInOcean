package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The trawler: what is drawn and what is solid come from the same calls, so they cannot drift apart.
 * Plain Java on purpose: tools/ModelPreview.java draws it to an image without the game.
 * Ship space in blocks: keel at y 0, +Z bow, +X port.
 */
public final class ShipModel {
    /** Tiles of the texture, 32x32 pixels (2x2 blocks), 16 per row, with so many variants each. Painted by tools/ShipTexture.java. */
    public enum Mat {
        // Hull and deck
        RED(3), WEED(3), STRIPE(2), BLUE(6), BULWARK(4), CAP(3), PLANK(5), STEEL(5), HOUSE(6, 1), ROOF(3), GLASS(4), BOARDS(2), DOOR(2), TIRE, ROPE, NET, PATCH(3), NAME(3),
        // Bare and painted metal
        METAL(3), RUST(3), YELLOW(3), HAZARD(3), PAINT(3), PIPE(2), COPPER(2), LAGGING(2), TAPE, BLACK(2), FUNNEL(2),
        // Rooms
        PANEL(5), CEILING(3), BULKHEAD(6, 2), CEILING_STEEL(3), GRATING(2), TILES(5), COLD(3), ICE(3), PORTHOLE, LAMP, DEAD_LAMP,
        // Things
        BIN(3), CRATE_RED(3), WOOD(3), TIMBER(3), BEAM(4), MATTRESS(2), SHEET, CORNICE(2), NOTES, SEAT, BLANKET(2), PILLOW, LOCKER(4), FRIDGE, STOVE, STOVE_TOP, COUNTER(2), MAP, CONSOLE(2), HELM, RING, RAFT, BUOY, FISH(2), BELT,
        ENGINE(4), GAUGES(3), DIALS(2), SWITCHES(4), FILTER(3), BATTERY(2), FIRE(3), WATER,
        // Signs, lights and dirt
        HIGH_VOLTAGE, WATER_SIGN, ACCIDENTS, WARNING(2), NUMBERS, RED_LAMP, GREEN_LAMP, PUDDLE(2), OIL(2),
        // Bilge water, four moments of it, and water under pressure
        FLOOD(4), JET(2),
        TUNA,
        // Dirt on the floors, dinner, the toilet and the gull
        SLIME(2), VOMIT, STEW, BURNT, PORCELAIN, WC, FEATHER, WING,
        // Of the figurehead: painted face, and hair
        CARRANCA, MANE,
        // Bridge: screens that shine, faces of the instruments, papers and an oilskin coat
        BRASS, RADAR, SONAR, CARD, CLOCK, METER(3), RADIO, CHART, OILSKIN, LENS,
        // What comes at night: wet black skin
        HIDE(3);

        public final int variants;
        /** So many of the last variants show one thing (a patch, a tally) that must not be cut in half. */
        private final int whole;

        Mat() {
            this(1);
        }

        Mat(int variants) {
            this(variants, 0);
        }

        Mat(int variants, int whole) {
            this.variants = variants;
            this.whole = whole;
        }

        private static final int[] SLOTS = new int[values().length + 1];

        static {
            for (Mat m : values()) SLOTS[m.ordinal() + 1] = SLOTS[m.ordinal()] + m.variants;
        }

        /** Place of the first variant in the texture. */
        public int slot() {
            return SLOTS[ordinal()];
        }

        /** The same place always gets the same variant. */
        int pick(int hash) {
            return pick(hash, true);
        }

        int pick(int hash, boolean all) {
            hash = (hash ^ ordinal() * 0x5BD1E995) * 0x9E3779B1;
            hash = (hash ^ hash >>> 15) * 0x85EBCA6B;
            return slot() + Math.floorMod(hash ^ hash >>> 13, all ? variants : variants - whole);
        }

        boolean twoSided() {
            return this == GLASS || this == NET || this == BOARDS;
        }

        /** Pictures are painted at the shape of the thing: how many of the 32 pixels across they take, from the left. */
        public int across() {
            return this == DOOR ? 16 : this == LOCKER || this == FRIDGE ? 13 : this == SWITCHES ? 21 : 32;
        }

        /** And down, from the top. */
        public int down() {
            return this == GAUGES || this == DIALS ? 20 : 32;
        }

        /** Wood: the grain runs along the piece. */
        boolean grained() {
            return this == TIMBER || this == BEAM;
        }

        /** Has a frame or rim that belongs on every edge, whatever the size of the box. */
        boolean framed() {
            return this == WOOD || this == BIN || this == CRATE_RED || this == PILLOW || this == MATTRESS || this == PAINT || this == CONSOLE;
        }
    }

    public record P(double x, double y, double z) {
        P add(P o) {
            return new P(x + o.x, y + o.y, z + o.z);
        }

        P sub(P o) {
            return new P(x - o.x, y - o.y, z - o.z);
        }

        P mul(double s) {
            return new P(x * s, y * s, z * s);
        }

        P cross(P o) {
            return new P(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
        }

        double length() {
            return Math.sqrt(x * x + y * y + z * z);
        }

        P unit() {
            double l = length();
            return l < 1e-9 ? new P(0, 1, 0) : mul(1 / l);
        }

        P to(P o, double t) {
            return add(o.sub(this).mul(t));
        }
    }

    /** Corners go counterclockwise seen from outside; uv holds four u,v pairs. */
    public record Quad(P a, P b, P c, P d, float[] uv, P normal, boolean glows) {}

    public record Solid(double x0, double y0, double z0, double x1, double y1, double z1, @Nullable String part) {}

    public static final double DRAFT = 3.5, DECK = 6, FORE_DECK = 8, CABINS = 8.5, BRIDGE = 11, ROOF_TOP = 13.5;
    /** Floors inside the hull: engine room, water and hold; then the passage with its rooms, the switchboards and the fish factory. */
    public static final double LOWER = 1, TWEEN = 3.5;
    private static final double PLATE = 0.3;
    public static final double STOVE_TOP = DECK + 1;
    /** The toilet: its door in the passage of the house, from and to, and the wall before it. */
    public static final double HEAD_FROM = -22.75, HEAD_TO = -21.75, HEAD_WALL = -21.3;
    public static final double STERN = -28, BOW = 32, WIDTH = 6, FORE = 20;
    /** The hollow part of the hull, and the bulkheads that divide it. */
    public static final double HOLD_AFT = -24, ENGINE_BULKHEAD = -10, FISH_BULKHEAD = -4, HOLD_FORE = 20;
    /** Where the hull starts to narrow. */
    private static final double SHOULDER = 10, QUARTER = -20;
    /** Tight on purpose: half the width of passages, half the width and the height of doors. */
    private static final double AISLE = 0.6, DOOR = 0.55, DOOR_TOP = 2.05;
    public static final double LADDER_Z = -8.6;
    /** Opening in the starboard bulwark where the net comes in. */
    public static final double GATE_FROM = 0, GATE_TO = 6;
    public static final P BOOM_TIP = new P(-7.6, 14, 3), MAST_HEAD = new P(0, 19, 3);
    public static final P WHEEL_AT = new P(0, BRIDGE + 1.05, -14.22), LEVER_AT = new P(-1.02, BRIDGE + 1.02, -13.88), CARD_AT = new P(0, BRIDGE + 1.35, -13.95), DRUM_AT = new P(2, DECK + 0.75, 3), WINDLASS_AT = new P(0, FORE_DECK + 0.75, 24.5), RADAR_AT = new P(0, 16.6, -15.5), BIN_AT = new P(1.34, LOWER + 0.25, 6.6), LID_AT = new P(1.8, LOWER + 1.15, 6.6),
        DOOR_AT = new P(-0.7, DECK, HEAD_TO), BOWL = new P(-2.6, DECK + 0.45, -23.2);

    /** Middle of a lifebuoy at the rail: 0 to starboard, aft of the net's opening, 1 to port. */
    public static P buoyAt(int i) {
        return i == 0 ? new P(-5.5, DECK + 0.66, -1.2) : new P(5.5, DECK + 0.66, 1.5);
    }

    /** Fire extinguishers on their hooks, at the foot: on the bridge, and at the end of the passage over the engines. */
    public static final List<P> EXTINGUISHERS = List.of(new P(-3.03, BRIDGE + 0.45, -17.12), new P(0, TWEEN + 0.6, -23.83));

    /** On the freezer. */
    public static final P FREEZER_LIGHT = new P(-1.17, TWEEN + 1.65, 9.75);

    /** The pen that the net empties into: a good part of the deck between low boards, from the opening in the rail to the hatch. */
    public static final double PEN_X0 = -4.95, PEN_X1 = -1.7, PEN_Z0 = -3.95, PEN_Z1 = 4.1, PEN_PART = (PEN_Z1 - PEN_Z0) / 3;

    /** Where fish lie: the middle of each third of the pen, the first one where they fall and the last one beside the hatch. Then the conveyor below it. */
    public static P boxAt(int i) {
        return i < 3 ? new P((PEN_X0 + PEN_X1) / 2, DECK, PEN_Z1 - (i + 0.5) * PEN_PART) : new P(1.3, TWEEN + 0.86, -2.6);
    }

    /** Where the conveyor drops the fish into the chute to the tank. */
    public static final double BELT_END = 8.75;

    /** The way down for the fish, and for whoever does not look where they go: an opening in the deck over the fish factory. */
    public static final double HATCH_X = 1.5, HATCH_FROM = -3.8, HATCH_TO = -1.6, HATCH_TOP = DECK + 0.47;

    /**
     * A door: its hinge at the floor, how wide the leaf is, and which way it points from there when shut and when open, in degrees from +z towards +x.
     * steel: a watertight one with a wheel. inTheWay: open, it stands out into the way instead of lying against a wall.
     */
    public record Door(P hinge, double width, double shut, double open, boolean steel, boolean inTheWay) {
        /** Where the leaf ends, so far open. */
        public P end(double far) {
            double a = Math.toRadians(shut + (open - shut) * far);
            return new P(hinge.x + Math.sin(a) * width, hinge.y, hinge.z + Math.cos(a) * width);
        }

        /** On the leaf, along +z from its hinge: where the wheel or the lever turns. */
        public P grip() {
            return steel ? new P(0, 1.02, width * 0.52) : new P(0, 1, width - 0.12);
        }
    }

    /** Every door but that of the toilet, which has ideas of its own. */
    public static final List<Door> DOORS = List.of(
        // Outside: house, front and back; cabins; bridge; the way down to the fish
        new Door(new P(-0.6, DECK, -10.94), 1.2, 90, -90, true, false), new Door(new P(-0.6, DECK, -24.06), 1.2, 90, 270, true, false),
        new Door(new P(-0.6, CABINS, -11.94), 1.2, 90, -90, true, false), new Door(new P(-3.46, BRIDGE, -15.86), 1.08, 180, 270, true, false),
        new Door(new P(-2.33, DECK, 10.86), 0.98, 90, 180, true, true),
        // Stores, mess and galley; three cabins. Like all that follow they open into the room, never into the narrow passage
        new Door(new P(0.755, DECK, -16.28), 1.04, 180, 90, false, true), new Door(new P(0.755, DECK, -12.32), 0.99, 0, 90, false, true), new Door(new P(-0.755, DECK, -13.28), 1.04, 180, 270, false, true),
        new Door(new P(0.755, CABINS, -20.82), 1.04, 0, 90, false, true), new Door(new P(0.755, CABINS, -17.98), 1.04, 180, 90, false, true), new Door(new P(-0.755, CABINS, -14.68), 1.04, 180, 270, false, true),
        // Off the passage over the engines
        new Door(new P(0.755, TWEEN, -21.38), 1.04, 180, 90, true, true), new Door(new P(0.755, TWEEN, -12.98), 1.04, 180, 90, true, true),
        new Door(new P(-0.755, TWEEN, -17.72), 1.04, 0, -90, true, true), new Door(new P(-0.755, TWEEN, -11.08), 1.04, 180, 270, true, true),
        // In the bulkheads, below and above
        new Door(new P(-0.6, LOWER, -9.82), 1.2, 90, 0, true, false), new Door(new P(0.6, LOWER, -3.82), 1.2, -90, 0, true, false),
        new Door(new P(0.57, TWEEN, -10.18), 1.17, -90, -180, true, false), new Door(new P(0.6, TWEEN, -3.82), 1.2, -90, 0, true, false));

    /** Status lights: both engines, electricity, the four filters; and the alarms on the bridge and the control desk. */
    public static final List<P> LIGHTS = List.of(new P(1.45, LOWER + 1.55, -12.85), new P(-1.45, LOWER + 1.55, -12.85), new P(-2.8, TWEEN + 1.55, -13.55),
        new P(1.35, LOWER + 1.93, -9.1), new P(1.35, LOWER + 1.93, -7.75), new P(1.35, LOWER + 1.93, -6.4), new P(1.35, LOWER + 1.93, -5.05));
    public static final List<P> ALARMS = List.of(new P(-0.85, BRIDGE + 1.11, -12.87), new P(3.6, TWEEN + 1.15, -13.3));

    /** Old pipes that burst: where the water comes out, and which way. */
    public record Leak(P at, P out) {}

    public static final List<Leak> LEAKS = List.of(new Leak(new P(0, LOWER + 1.2, -23.72), new P(0, 0, 1)), new Leak(new P(-0.72, LOWER + 1.2, -8.3), new P(1, 0, 0)), new Leak(new P(0, LOWER + 1.2, 19.72), new P(0, 0, -1)));

    /** Stairs along z: the top step leaves the upper floor at zTop and goes down towards dir. Also the hole they need. */
    public record Stairs(double x0, double x1, double yTop, double drop, double zTop, int dir) {
        double zEnd() {
            return zTop + dir * (Math.round(drop / 0.5) - 1) * 0.6;
        }

        /** Past the last step, or heads would hit the low ceiling. */
        double holeEnd() {
            return zEnd() + dir * 0.7;
        }

        public double z0() {
            return Math.min(zTop, holeEnd());
        }

        public double z1() {
            return Math.max(zTop, holeEnd());
        }
    }

    /** House to the rooms over the engines, deck to fish factory: the ways below, open to the sky or to the house. */
    public static final Stairs TO_ENGINES = new Stairs(3, 3.9, DECK, DECK - TWEEN, -17.4, -1), TO_FACTORY = new Stairs(-2.3, -1.4, DECK, DECK - TWEEN, 11, 1);
    static final Stairs TO_ENGINE_FLOOR = new Stairs(-3.8, -2.9, TWEEN, TWEEN - LOWER, -17.6, -1), TO_HOLD = new Stairs(1.4, 2.3, TWEEN, TWEEN - LOWER, 11, 1);
    static final Stairs TO_CABINS = new Stairs(-3.5, -2.6, CABINS, CABINS - DECK, -20.5, 1), TO_BRIDGE = new Stairs(2, 2.9, BRIDGE, BRIDGE - CABINS, -14.5, -1);

    public static final class Mesh {
        public final List<Quad> quads = new ArrayList<>();
        /** Every solid box drawn here, to find what they hide. */
        private final List<double[]> boxes = new ArrayList<>();
        private void raw(Mat m, P a, P b, P c, P d, double u, double v) {
            int spot = spot(a, c, a.to(c, 0.5));
            if (m == Mat.BLANKET) spot = (a.x > 0 ? 5 : 9) + (a.z < -15 ? 31 : 0);   // one color per bunk
            double from = 0;
            if (m == Mat.BEAM && u < 1) from = Math.floorMod(((int) (a.x * 50) * 31 + (int) (a.y * 50) * 17 + (int) (a.z * 50)) * 7919 >>> 3, 32 - (int) Math.min(31, u * 32)) / 32.0;   // every bar its own strip of wood
            put(m, m.pick(spot, u > 0.999 && v > 0.999), a, b, c, d, from, 0, from + Math.min(u, 1 - from), v);
        }

        /** Square of 2 blocks of the wall or floor where this is, whatever way it is cut. */
        private static int spot(P a, P c, P mid) {
            double dx = Math.abs(c.x - a.x), dy = Math.abs(c.y - a.y), dz = Math.abs(c.z - a.z);
            int x = (int) Math.floor(mid.x / 2), y = (int) Math.floor(mid.y / 2), z = (int) Math.floor(mid.z / 2);
            return dx <= dy && dx <= dz ? (mid.x > 0 ? 7 : 3) + y * 131 + z * 1009 : dy <= dz && dy <= dx ? 11 + x * 257 + y * 31 + z * 1009 : 17 + x * 257 + y * 131 + z * 7;
        }

        /** A face with part of a tile, from u0,v0 (top left) to u1,v1. */
        private void put(Mat m, int slot, P a, P b, P c, P d, double u0, double v0, double u1, double v1) {
            P n = b.sub(a).cross(d.sub(a));
            if (n.length() < 1e-9) n = c.sub(b).cross(d.sub(b));
            if (n.length() < 1e-9) return;
            n = n.unit();
            double s = 1 / 16.0, e = 0.02 / 32;   // a hair inside the tile, so neighbors don't bleed
            int col = slot % 16, row = slot / 16;
            float ul = (float) ((col + u0 + e) * s), ur = (float) ((col + u1 - e) * s), vt = (float) ((row + v0 + e) * s), vb = (float) ((row + v1 - e) * s);
            float[] uv = {ul, vb, ur, vb, ur, vt, ul, vt};
            add(m, new Quad(a, b, c, d, uv, n, glows(m)));
        }

        /** The whole picture on one face. */
        void fit(Mat m, P a, P b, P c, P d) {
            if (m.across() == 32 && m.down() == 32) raw(m, a, b, c, d, 1, 1);
            else put(m, m.pick(spot(a, c, a.to(c, 0.5))), a, b, c, d, 0, 0, m.across() / 32.0, m.down() / 32.0);
        }

        /** A flat face of any shape, measured along its lower edge and across it, so that nothing on it is stretched or leans. */
        private void flat(Mat m, P a, P b, P c, P d) {
            P along = b.sub(a).length() > c.sub(d).length() ? b.sub(a) : c.sub(d), n = c.sub(a).cross(d.sub(b));
            if (n.length() < 1e-9 || along.length() < 1e-9) return;
            along = along.unit();
            P up = n.unit().cross(along);
            P[] p = {a, b, c, d};
            double[] u = new double[4], v = new double[4];
            double u0 = Double.MAX_VALUE, v0 = u0, u1 = -u0, v1 = -u0;
            for (int i = 0; i < 4; i++) {
                P o = p[i].sub(a);
                u[i] = o.x * along.x + o.y * along.y + o.z * along.z;
                v[i] = o.x * up.x + o.y * up.y + o.z * up.z;
                u0 = Math.min(u0, u[i]);
                u1 = Math.max(u1, u[i]);
                v0 = Math.min(v0, v[i]);
                v1 = Math.max(v1, v[i]);
            }
            int seed = spot(a, c, a.to(c, 0.5));
            // Hardly more than a tile: rather that than a thin strip of the next
            double w = u1 - u0, h = v1 - v0, su = w > 2 && w < 2.3 ? 2 / w : 1, sv = h > 2 && h < 2.3 ? 2 / h : 1, from = m == Mat.BEAM && w < 2 ? Math.floorMod(seed * 7919 >>> 3, 32) / 32.0 * (2 - w) : 0;
            for (int i = 0; i < 4; i++) {
                u[i] = (u[i] - u0) * su + from;
                v[i] = (v[i] - v0) * sv;
            }
            mapped(m, seed, p, u, v);
        }

        /** A face whose corners know their place on the texture, in blocks to the right and up: it is cut where a tile ends. */
        private void mapped(Mat m, int seed, P[] p, double[] u, double[] v) {
            P n = p[2].sub(p[0]).cross(p[3].sub(p[1]));
            if (n.length() < 1e-9) return;
            n = n.unit();
            double[][] whole = new double[p.length][];
            double u0 = Double.MAX_VALUE, v0 = u0, u1 = -u0, v1 = -u0;
            for (int i = 0; i < p.length; i++) {
                whole[i] = new double[] {p[i].x, p[i].y, p[i].z, u[i], v[i]};
                u0 = Math.min(u0, u[i]);
                u1 = Math.max(u1, u[i]);
                v0 = Math.min(v0, v[i]);
                v1 = Math.max(v1, v[i]);
            }
            for (int i = (int) Math.floor(u0 / 2 + 1e-6); i * 2 < u1 - 1e-6; i++) for (int j = (int) Math.floor(v0 / 2 + 1e-6); j * 2 < v1 - 1e-6; j++) {
                List<double[]> piece = List.of(whole);
                piece = cut(cut(piece, 3, i * 2, 1), 3, i * 2 + 2, -1);
                piece = cut(cut(piece, 4, j * 2, 1), 4, j * 2 + 2, -1);
                double area = 0;
                for (int k = 0; k < piece.size(); k++) {
                    double[] x = piece.get(k), y = piece.get((k + 1) % piece.size());
                    area += x[3] * y[4] - y[3] * x[4];
                }
                if (Math.abs(area) < 1e-6) continue;
                double[][] t = new double[piece.size()][];
                for (int k = 0; k < t.length; k++) t[k] = new double[] {piece.get(k)[3] / 2 - i, 1 - (piece.get(k)[4] / 2 - j)};
                fan(m, tile(m, seed, i, j), piece.stream().map(x -> new P(x[0], x[1], x[2])).toArray(P[]::new), t, n);
            }
        }

        /** The variant for a tile of a wall: never the one that its neighbor has. */
        private static int tile(Mat m, int seed, int i, int j) {
            int row = Integer.rotateLeft((seed + j * 131) * 0x6C8E9CF5, 15), n = m.variants - m.whole, slot = m.pick(row + i * 0x2545F491, false);
            return n > 2 && slot == m.pick(row + (i - 1) * 0x2545F491, false) ? m.slot() + (slot - m.slot() + 1) % n : slot;
        }

        /** What is left of a shape on one side of a line of the texture. */
        private static List<double[]> cut(List<double[]> shape, int axis, double at, int side) {
            List<double[]> kept = new ArrayList<>();
            for (int i = 0; i < shape.size(); i++) {
                double[] x = shape.get(i), y = shape.get((i + 1) % shape.size());
                double dx = (x[axis] - at) * side, dy = (y[axis] - at) * side;
                if (dx >= -1e-9) kept.add(x);
                if (dx < -1e-9 && dy > 1e-9 || dx > 1e-9 && dy < -1e-9) {
                    double[] mid = new double[5];
                    for (int k = 0; k < 5; k++) mid[k] = x[k] + (y[k] - x[k]) * dx / (dx - dy);
                    kept.add(mid);
                }
            }
            return kept;
        }

        /** A shape without dents as faces of four corners, each corner at its u,v in the tile. */
        private void fan(Mat m, int slot, P[] p, double[][] t, P n) {
            for (int i = 1; i + 1 < p.length; i += 2) {
                boolean three = i + 2 >= p.length;
                P last = three ? p[i + 1] : p[i + 2], third = three ? p[i].to(p[i + 1], 0.5) : p[i + 1];
                double[] tl = three ? t[i + 1] : t[i + 2], tt = three ? new double[] {(t[i][0] + t[i + 1][0]) / 2, (t[i][1] + t[i + 1][1]) / 2} : t[i + 1];
                float[] uv = new float[8];
                double[][] all = {t[0], t[i], tt, tl};
                for (int k = 0; k < 4; k++) {
                    uv[k * 2] = (float) ((slot % 16 + Math.clamp(all[k][0], 0.02 / 32, 1 - 0.02 / 32)) / 16);
                    uv[k * 2 + 1] = (float) ((slot / 16 + Math.clamp(all[k][1], 0.02 / 32, 1 - 0.02 / 32)) / 16);
                }
                add(m, new Quad(p[0], p[i], third, last, uv, n, glows(m)));
            }
        }

        private static boolean glows(Mat m) {
            return m == Mat.LAMP || m == Mat.RADAR || m == Mat.SONAR || m == Mat.LENS || m == Mat.RED_LAMP || m == Mat.GREEN_LAMP;
        }

        private void add(Mat m, Quad q) {
            quads.add(q);
            if (!m.twoSided()) return;
            float[] uv = q.uv;
            quads.add(new Quad(q.b, q.a, q.d, q.c, new float[] {uv[2], uv[3], uv[0], uv[1], uv[6], uv[7], uv[4], uv[5]}, q.normal.mul(-1), false));
        }

        private static boolean square(P a, P b, P c, P d) {
            P x = b.sub(a), y = d.sub(a);
            double w = x.length(), h = y.length();
            return w > 1e-9 && h > 1e-9 && Math.abs(x.x * y.x + x.y * y.y + x.z * y.z) < 0.03 * w * h && c.sub(b.add(y)).length() < 0.03 * Math.min(w, h);
        }

        /** A face (bottom left, bottom right, top right, top left) at 16 pixels per block, cut into tiles. */
        void face(Mat m, P a, P b, P c, P d) {
            double w = Math.max(b.sub(a).length(), c.sub(d).length()), h = Math.max(d.sub(a).length(), c.sub(b).length());
            if (m == Mat.TIMBER && Math.min(w, h) < 0.32) m = Mat.BEAM;
            if (m.grained() && w > h + 1e-6) {
                face(m, b, c, d, a);
                return;
            }
            if (!square(a, b, c, d)) {
                flat(m, a, b, c, d);
                return;
            }
            if (m.framed() && w < 2 - 1e-6 && h < 2 + 1e-6) {
                int slot = m.pick(spot(a, c, a.to(c, 0.5)));
                P low = a.to(b, 0.5), high = d.to(c, 0.5);
                double u = w / 4, v = h / 2;
                put(m, slot, a, low, high, d, 0, 0, u, v);
                put(m, slot, low, b, c, high, 1 - u, 0, 1, v);
                return;
            }
            int nu = Math.max(1, (int) Math.ceil(w / 2 - 1e-6)), nv = Math.max(1, (int) Math.ceil(h / 2 - 1e-6));
            for (int i = 0; i < nu; i++) {
                double s0 = Math.min(1, i * 2 / w), s1 = i == nu - 1 ? 1 : (i + 1) * 2 / w;
                for (int j = 0; j < nv; j++) {
                    double t0 = Math.min(1, j * 2 / h), t1 = j == nv - 1 ? 1 : (j + 1) * 2 / h;
                    P lo0 = a.to(b, s0), lo1 = a.to(b, s1), hi0 = d.to(c, s0), hi1 = d.to(c, s1);
                    raw(m, lo0.to(hi0, t0), lo1.to(hi1, t0), lo1.to(hi1, t1), lo0.to(hi0, t1), Math.min(1, (s1 - s0) * w / 2), Math.min(1, (t1 - t0) * h / 2));
                }
            }
        }

        /** Upright face of a wall that stands on a floor: the tiles keep their place, so what is painted lines up across doors and windows. */
        void panel(Mat m, P a, P b, P c, P d, double floor) {
            boolean alongX = Math.abs(b.x - a.x) > Math.abs(b.z - a.z);
            double from = alongX ? a.x : a.z, to = alongX ? b.x : b.z, dir = to > from ? 1 : -1, fixed = alongX ? a.z : a.x;
            double t = from * dir, end = to * dir;
            while (t < end - 1e-6) {
                double cell = Math.floor(t / 2 + 1e-6) * 2, next = Math.min(end, cell + 2);
                for (double y = a.y; y < d.y - 1e-6; ) {
                    double row = Math.floor((y - floor) / 2 + 1e-6) * 2 + floor, top = Math.min(d.y, row + 2);
                    double low = 1 - (y - row) / 2, high = 1 - (top - row) / 2;
                    if (row > floor + 1) {   // the last bit below the ceiling repeats the top of the tile, not its skirting
                        high = 0;
                        low = (top - y) / 2;
                    }
                    P p0 = alongX ? new P(t * dir, y, a.z) : new P(a.x, y, t * dir), p1 = alongX ? new P(next * dir, y, a.z) : new P(a.x, y, next * dir);
                    P p2 = new P(p1.x, top, p1.z), p3 = new P(p0.x, top, p0.z);
                    if (m == Mat.PANEL && row > floor + 1) put(Mat.CORNICE, Mat.CORNICE.pick((int) cell), p0, p1, p2, p3, (t - cell) / 2, 0, (next - cell) / 2, low);
                    else put(m, m.pick((int) (cell * 509 + row * 131 + Math.round(fixed * 10) * 17 + dir), next - cell > 1.99 && t - cell < 0.01 && top - y > 1.99), p0, p1, p2, p3, (t - cell) / 2, high, (next - cell) / 2, low);
                    y = top;
                }
                t = next;
            }
        }

        void box(Mat side, Mat top, double x0, double y0, double z0, double x1, double y1, double z1) {
            box(side, top, side, x0, y0, z0, x1, y1, z1);
        }

        void box(Mat side, Mat top, Mat bottom, double x0, double y0, double z0, double x1, double y1, double z1) {
            if (!side.twoSided() && !top.twoSided() && side != Mat.GLASS) boxes.add(new double[] {x0, y0, z0, x1, y1, z1});
            P a = new P(x0, y0, z0), b = new P(x1, y0, z0), c = new P(x1, y0, z1), d = new P(x0, y0, z1);
            P e = new P(x0, y1, z0), f = new P(x1, y1, z0), g = new P(x1, y1, z1), h = new P(x0, y1, z1);
            face(side, d, c, g, h);
            face(side, b, a, e, f);
            face(side, c, b, f, g);
            face(side, a, d, h, e);
            face(top, h, g, f, e);
            face(bottom, a, b, c, d);
        }

        /** Throws away the faces that lie inside of a box, like the bottom of what stands on another: nobody ever sees them. */
        private void prune() {
            List<Quad> seen = quads.stream().parallel().filter(q -> {
                for (double[] b : boxes) if (within(b, q.a, q.normal) && within(b, q.c, q.normal) && within(b, q.b, q.normal) && within(b, q.d, q.normal)) return false;
                return true;
            }).toList();
            quads.clear();
            quads.addAll(seen);
            boxes.clear();
        }

        private static boolean within(double[] b, P p, P n) {
            double e = 0.004, x = p.x + n.x * 0.006, y = p.y + n.y * 0.006, z = p.z + n.z * 0.006;
            return x > b[0] - (n.x == 0 ? e : -e) && x < b[3] + (n.x == 0 ? e : -e) && y > b[1] - (n.y == 0 ? e : -e) && y < b[4] + (n.y == 0 ? e : -e) && z > b[2] - (n.z == 0 ? e : -e) && z < b[5] + (n.z == 0 ? e : -e);
        }

        /** Square bar between two points. */
        void beam(Mat m, P p, P q, double thick) {
            prism(m, m, p, q, thick * 0.7071, 4, false, 0.5);
        }

        /**
         * A round thing along any way, as thick as r says at each point (or everywhere, with one number). The texture runs along with it: so many blocks
         * to a tile, and this share of its width once around.
         */
        void tube(Mat m, @Nullable Mat cap, double[] r, int n, boolean closed, double tile, double share, List<P> way) {
            int count = way.size(), last = closed ? count : count - 1;
            P[] ahead = new P[count];
            P[][] ring = new P[count][n];
            for (int i = 0; i < count; i++) {
                P from = way.get(closed ? (i + count - 1) % count : Math.max(0, i - 1)), to = way.get(closed ? (i + 1) % count : Math.min(count - 1, i + 1));
                ahead[i] = to.sub(from).unit();
            }
            P side = ahead[0].cross(Math.abs(ahead[0].y) > 0.9 ? new P(0, 0, 1) : new P(0, 1, 0)).unit();
            for (int i = 0; i < count; i++) {
                double lean = side.x * ahead[i].x + side.y * ahead[i].y + side.z * ahead[i].z;
                side = side.sub(ahead[i].mul(lean)).unit();
                P up = side.cross(ahead[i]);
                double thick = r[Math.min(i, r.length - 1)];
                for (int j = 0; j < n; j++) {
                    double a = j * 2 * Math.PI / n;
                    ring[i][j] = way.get(i).add(side.mul(Math.cos(a) * thick)).add(up.mul(Math.sin(a) * thick));
                }
            }
            int slot = m.pick(spot(way.get(0), way.get(count - 1), way.get(count / 2)), false);
            double at = 0;
            for (int i = 0; i < last; i++) {
                P[] x = ring[i], y = ring[(i + 1) % count];
                double length = Math.hypot(way.get((i + 1) % count).sub(way.get(i)).length(), r[Math.min((i + 1) % count, r.length - 1)] - r[Math.min(i, r.length - 1)]) / tile;
                if (length < 1e-6) continue;
                for (double v = at; v < at + length - 1e-6; ) {
                    double whole = Math.floor(v + 1e-6), next = Math.min(at + length, whole + 1), t0 = (v - at) / length, t1 = (next - at) / length;
                    for (int j = 0; j < n; j++) {
                        int k = (j + 1) % n;
                        double u = (n - 1 - j) * share / n;
                        u -= Math.floor(u + 1e-9);
                        put(m, slot, x[k].to(y[k], t0), x[j].to(y[j], t0), x[j].to(y[j], t1), x[k].to(y[k], t1), u, 1 - (next - whole), u + share / n, 1 - Math.max(0, v - whole));
                    }
                    v = next;
                }
                at += length;
            }
            if (closed || cap == null) return;
            for (int end = 0; end < 2; end++) {
                P[] shape = new P[n];
                double[][] t = new double[n][];
                double size = Math.min(0.5, r[end == 0 ? 0 : r.length - 1] / 2);
                for (int j = 0; j < n; j++) {
                    int k = end == 0 ? j : n - 1 - j;
                    double a = k * 2 * Math.PI / n;
                    shape[j] = ring[end == 0 ? 0 : count - 1][k];
                    t[j] = new double[] {0.5 + Math.cos(a) * size * (end == 0 ? 1 : -1), 0.5 - Math.sin(a) * size};
                }
                fan(cap, cap.pick(spot(shape[0], shape[n / 2], shape[0].to(shape[n / 2], 0.5)), false), shape, t, end == 0 ? ahead[0].mul(-1) : ahead[count - 1]);
            }
        }

        /** Laid rope: its strands wind around it, at the same scale however thick it is. */
        void rope(double r, P... way) {
            rope(r, false, List.of(way));
        }

        void rope(double r, boolean closed, List<P> way) {
            boolean thin = r < 0.045;
            tube(Mat.ROPE, Mat.ROPE, new double[] {r}, thin ? 5 : 6, closed, 2 * Math.PI * r * (thin ? 4 : 2), thin ? 0.25 : 0.5, way);
        }

        /** Rope that hangs between two points, this deep in the middle. */
        void slack(double r, double sag, P a, P b) {
            List<P> way = new ArrayList<>();
            int n = Math.max(4, Math.min(10, (int) (b.sub(a).length() * 1.5)));
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n;
                way.add(a.to(b, t).add(new P(0, -4 * sag * t * (1 - t), 0)));
            }
            rope(r, false, way);
        }

        /** Turned on a lathe: heights above the foot and how wide it is there. The heights must rise. */
        void lathe(Mat m, Mat cap, P foot, int n, double[]... shape) {
            double[] r = new double[shape.length];
            List<P> way = new ArrayList<>();
            double wide = 0;
            for (int i = 0; i < shape.length; i++) {
                way.add(foot.add(new P(0, shape[i][0], 0)));
                wide = Math.max(wide, r[i] = shape[i][1]);
            }
            tube(m, cap, r, n, false, 2, Math.min(1, Math.PI * wide), way);
        }

        /** Chain: links as long as this along the way, every other one on its side. */
        void links(double pitch, double r, List<P> way) {
            double at = pitch / 2, done = 0;
            int k = 0;
            for (int i = 0; i + 1 < way.size(); i++) {
                P a = way.get(i), b = way.get(i + 1);
                double length = b.sub(a).length();
                for (; at < done + length; at += pitch, k++) {
                    P c = a.to(b, (at - done) / length), along = b.sub(a).unit(), side = along.cross(Math.abs(along.y) > 0.9 ? new P(0, 0, 1) : new P(0, 1, 0)).unit();
                    if (k % 2 == 1) side = side.cross(along);
                    double l = pitch * 0.5 + r, w = pitch * 0.34;
                    bar(Mat.RUST, r, 4, true, c.add(along.mul(l)), c.add(along.mul(l * 0.55)).add(side.mul(w)), c.sub(along.mul(l * 0.55)).add(side.mul(w)), c.sub(along.mul(l)), c.sub(along.mul(l * 0.55)).sub(side.mul(w)), c.add(along.mul(l * 0.55)).sub(side.mul(w)));
                }
                done += length;
            }
        }

        /** Pipe or bar with round corners, painted at the scale of everything else. */
        void bar(Mat m, double r, int n, boolean closed, P... way) {
            tube(m, m, new double[] {r}, n, closed, 2, Math.min(1, Math.PI * r), List.of(way));
        }

        /** Another mesh, turned and moved. */
        public void copy(Mesh other, java.util.function.UnaryOperator<P> turn, P at) {
            for (Quad q : other.quads) quads.add(new Quad(turn.apply(q.a).add(at), turn.apply(q.b).add(at), turn.apply(q.c).add(at), turn.apply(q.d).add(at), q.uv, turn.apply(q.normal), q.glows));
        }

        void cylinder(Mat m, Mat cap, P p, P q, double r, int sides, boolean fitCap) {
            prism(m, cap, p, q, r, sides, fitCap, 0);
        }

        private void prism(Mat m, Mat cap, P p, P q, double r, int n, boolean fitCap, double turn) {
            if (m == Mat.TIMBER) m = Mat.BEAM;
            int seed = (int) (p.x * 50) * 31 + (int) (p.y * 50) * 17 + (int) (p.z * 50);
            P axis = q.sub(p).unit();
            P side = axis.cross(Math.abs(axis.y) > 0.9 ? new P(0, 0, 1) : new P(0, 1, 0)).unit(), up = side.cross(axis);
            P[] ring = new P[n];
            for (int i = 0; i < n; i++) {
                double a = (i + turn) * 2 * Math.PI / n;
                ring[i] = side.mul(Math.cos(a) * r).add(up.mul(Math.sin(a) * r));
            }
            for (int i = 0; i < n; i++) {
                // The texture goes once around, instead of the same strip on every side
                P s = ring[i], t = ring[(i + 1) % n];
                double length = q.sub(p).length(), du = Math.min(1, t.sub(s).length() / 2), base = m.grained() ? Math.floorMod(seed * 7919 >>> 3, 32) / 32.0 : 0;
                double u = base + (n - 1 - i) * du;
                u = Math.min(u - Math.floor(u), 1 - du);
                for (int k = 0; k * 2 < length - 1e-6; k++) {
                    double t0 = k * 2 / length, t1 = Math.min(1, (k + 1) * 2 / length);
                    P x = p.to(q, t0), y = p.to(q, t1);
                    put(m, m.pick(seed + k * 1009), x.add(t), x.add(s), y.add(s), y.add(t), u, 1 - (t1 - t0) * length / 2, u + du, 1);
                }
            }
            if (fitCap) {
                P s = side.mul(r), u = up.mul(r);
                fit(cap, p.sub(s).sub(u), p.add(s).sub(u), p.add(s).add(u), p.sub(s).add(u));
                fit(cap, q.add(s).sub(u), q.sub(s).sub(u), q.sub(s).add(u), q.add(s).add(u));
                return;
            }
            // A disc cut out of the tile, somewhere in it
            double size = Math.min(0.5, r / 2), free = 1 - size * 2, cu = size + free * Math.floorMod(seed * 7919 >>> 3, 17) / 16.0, cv = size + free * Math.floorMod(seed * 104729 >>> 3, 17) / 16.0;
            for (int end = 0; end < 2; end++) {
                P[] shape = new P[n];
                double[][] t = new double[n][];
                for (int i = 0; i < n; i++) {
                    int k = end == 0 ? i : n - 1 - i;
                    double a = (k + turn) * 2 * Math.PI / n;
                    shape[i] = (end == 0 ? p : q).add(ring[k]);
                    t[i] = new double[] {cu + Math.cos(a) * size * (end == 0 ? 1 : -1), cv - Math.sin(a) * size};
                }
                fan(cap, cap.pick(spot(shape[0], shape[n / 2], shape[0].to(shape[n / 2], 0.5)), false), shape, t, end == 0 ? axis.mul(-1) : axis);
            }
        }
    }

    /** Outside; rooms above the deck; rooms inside the hull. Drawn apart: indoors has its own light. */
    public final Mesh hull = new Mesh(), house = new Mesh(), below = new Mesh();
    public final List<Solid> solids = new ArrayList<>();
    // Moving parts, each around its own origin
    /** What the anchor hangs from, to port; to starboard it is the same mirrored. */
    public static final P HAWSE = new P(halfWidth(27.2, 7.3) + 0.06, 7.3, 27.2);
    /** The anchors drawn up to the hull, starboard first; one that hangs from its chain; a block of chain, downwards; and the drum that pulls it. */
    public final List<Mesh> stowed = List.of(new Mesh(), new Mesh());
    public final Mesh anchor = new Mesh(), chain = new Mesh(), windlass = new Mesh();
    /** How far the compass leans towards whoever steers, in degrees. */
    public static final float CARD_TILT = -28;
    public final Mesh wheel = new Mesh(), alarmLamp = new Mesh(), card = new Mesh(), lever = new Mesh(), drum = new Mesh(), radar = new Mesh(), rope = new Mesh(), net = new Mesh(), catchBall = new Mesh(), binFish = new Mesh(), redLamp = new Mesh(), greenLamp = new Mesh(), plate = new Mesh(), jet = new Mesh(), tuna = new Mesh(), lid = new Mesh(),
        pan = new Mesh(), raw = new Mesh(), stew = new Mesh(), burnt = new Mesh(), door = new Mesh(), gull = new Mesh(), wing = new Mesh(), carranca = new Mesh(), stare = new Mesh(), gaze = new Mesh(), ring = new Mesh(), hatch = new Mesh(), boxFish = new Mesh(), minnow = new Mesh();
    /** The outside of the Imitador, a leaf to port and one to starboard, each from its hinge at the origin; first those of a room, then the watertight ones. And the frame around. */
    public final List<Mesh> mimic = List.of(new Mesh(), new Mesh(), new Mesh(), new Mesh());
    public final Mesh mimicFrame = new Mesh();
    /** The line of the Pescador, one block of it, downwards. */
    public final Mesh thread = new Mesh();
    /** Standing on the origin, its hose to starboard. */
    public final Mesh extinguisher = new Mesh();
    /** The hose of the Mergulhador, the same way. */
    public final Mesh hose = new Mesh();
    /** The freight, see Carga: standing on the origin, the crate one block wide; and what ties each of them down. */
    public final Mesh barrel = new Mesh(), box = new Mesh(), barrelTies = new Mesh(), boxTies = new Mesh();
    /** Fish on a third of the pen, from a few to as many as fit. */
    public final List<Mesh> piles = List.of(new Mesh(), new Mesh(), new Mesh(), new Mesh());
    /** One leaf for each of DOORS, its hinge at the origin, along +z. */
    public final List<Mesh> leaves = DOORS.stream().map(d -> new Mesh()).toList();
    /** What keeps them shut, turning around x at the grip: a wheel, and a lever. */
    public final Mesh doorWheel = new Mesh(), doorLever = new Mesh();
    /** One block wide each, by the kinds in Slick. */
    public final List<Mesh> stains = List.of(new Mesh(), new Mesh(), new Mesh());

    public ShipModel() {
        buildMinnow();
        buildRing();   // some hang on the wall
        buildHull();
        buildFittings();
        buildDecks();
        buildHouse();
        buildWorkDeck();
        buildForecastle();
        buildEngineRoom();
        buildWaterRoom();
        buildElectrical();
        buildFactory();
        buildHold();
        buildPlumbing();
        buildWear();
        buildParts();
        buildFreight();
        buildMimic();
        for (Mesh mesh : List.of(hull, house, below)) mesh.prune();
    }

    // ---- shape of the hull ----

    /** Where the stem is at this height: it leans forward. */
    private static double stem(double y) {
        return Math.min(BOW, 26 + 4 * y / DECK);
    }

    private static double transom(double y) {
        return STERN + Math.max(0, DECK - y) * 0.3;
    }

    /** Height of the bulwark over this deck: it sweeps up to the stern, and up to the forecastle and the stem. */
    private static double rail(double z, double floor) {
        if (floor > DECK) return 1 + 0.8 * Math.pow((z - FORE) / (BOW - FORE), 2);
        double fore = Math.clamp((z - 8) / 9, 0, 1), ramp = Math.clamp((z - 17) / 3, 0, 1), aft = Math.clamp((-18 - z) / 10, 0, 1);
        return 1 + 0.3 * fore * fore + 1.7 * ramp * ramp * (3 - 2 * ramp) + 0.3 * aft * aft;
    }

    /** Half the hull's width; 0 outside of it. */
    public static double halfWidth(double z, double y) {
        if (z < transom(y) - 1e-6 || z > stem(y)) return 0;
        double belly = y <= 0 ? 0.68 : y < 2 ? 0.68 + 0.32 * Math.sin(y / 2 * Math.PI / 2) : 1;
        double u = Math.max(0, (z - SHOULDER) / (stem(y) - SHOULDER)), back = Math.max(0, (QUARTER - z) / 8);
        // Above the water the bow flares out, to throw the waves aside
        return WIDTH * belly * (1 - Math.pow(u, 2.3 + Math.max(0, y - DRAFT) * 0.24)) * (1 - 0.14 * back * back);
    }

    /** Half the width between the straight walls inside the hull, with tanks between them and the hull. */
    private static double inner(double z, double y) {
        return y < TWEEN - PLATE ? halfWidth(z, LOWER) - 0.4 : halfWidth(z, TWEEN) - 0.5;
    }

    /** Height of the open deck there (houses aside). */
    public static double deckAt(double z) {
        return z >= FORE ? FORE_DECK : DECK;
    }

    /** In the rooms inside the hull: below the waterline, but dry. */
    public static boolean inside(double x, double y, double z) {
        return y > LOWER - 0.2 && y < DECK && z > HOLD_AFT && z < HOLD_FORE && Math.abs(x) < inner(z, y) + 0.1;
    }

    /** Anywhere with electric light. */
    public static boolean indoors(double x, double y, double z) {
        return inside(x, y, z) || y >= DECK && y < CABINS && Math.abs(x) < 4.4 && z > -24 && z < -11
            || y >= CABINS && y < BRIDGE && Math.abs(x) < 3.9 && z > -23 && z < -12 || y >= BRIDGE && y < ROOF_TOP && Math.abs(x) < 3.4 && z > -18 && z < -12.5;
    }

    private static boolean gap(int side, double z) {
        return Math.abs(z - LADDER_Z) < 0.6 || side < 0 && z > GATE_FROM && z < GATE_TO;
    }

    private void solid(double x0, double y0, double z0, double x1, double y1, double z1) {
        solids.add(new Solid(Math.min(x0, x1), y0, Math.min(z0, z1), Math.max(x0, x1), y1, Math.max(z0, z1), null));
    }

    /** Makes the last solid something to right click. */
    private void name(String part) {
        Solid s = solids.removeLast();
        solids.add(new Solid(s.x0, s.y0, s.z0, s.x1, s.y1, s.z1, part));
    }

    private void block(Mesh mesh, Mat side, Mat top, double x0, double y0, double z0, double x1, double y1, double z1) {
        mesh.box(side, top, x0, y0, z0, x1, y1, z1);
        solid(x0, y0, z0, x1, y1, z1);
    }

    /** Cross-sections along the ship: straight part, then the bow, whose sections follow the leaning stem. */
    private static final int STRAIGHT = 19, STATIONS = 55;

    private static double station(int i, double y) {
        if (i <= STRAIGHT) return i == 0 ? transom(y) : STERN + i * 2;
        return SHOULDER + (stem(y) - SHOULDER) * (i - STRAIGHT) / (STATIONS - STRAIGHT);
    }

    /** How far a point of the skin is along the hull, following its curve: with it the plates keep their size at the bow. */
    private static double along(double z, double y) {
        z = Math.min(z, stem(y));
        if (z <= SHOULDER) return z;
        double sum = SHOULDER, step = (z - SHOULDER) / 24, was = halfWidth(SHOULDER, y);
        for (int i = 1; i <= 24; i++) {
            double w = halfWidth(SHOULDER + step * i, y);
            sum += Math.hypot(step, w - was);
            was = w;
        }
        return sum;
    }

    /** And how far up: around the bilge there is more skin than height. */
    private static double girth(double y) {
        return y <= 1.2 ? y / 1.2 * 2 : 2 + (y - 1.2) * 1.1;
    }

    /** A piece of the skin (side 1 port, -1 starboard), its corners given as for {@link #plate}; inward: seen from the deck. */
    private void skinned(Mat m, int side, boolean inward, boolean bilge, P... p) {
        int look = inward ? -side : side;
        P[] q = look > 0 ? new P[] {p[1], p[0], p[3], p[2]} : p;
        double[] u = new double[4], v = new double[4];
        for (int i = 0; i < 4; i++) {
            u[i] = -look * along(q[i].z, q[i].y);
            v[i] = bilge ? girth(q[i].y) : q[i].y;
        }
        hull.mapped(m, side * 7 + (inward ? 50021 : 0), q, u, v);
    }

    /** Wall along the inside of the hull. Over its first tile, the last bit below the ceiling repeats the top of the tile, not its skirting. */
    private void lining(Mat m, int side, double z, double z1, double w, double w1, double y0, double y1) {
        for (double y = y0; y < y1 - 1e-6; y += 2) {
            double top = Math.min(y + 2, y1);
            P[] p = {p(side * w, y, z), p(side * w1, y, z1), p(side * w1, top, z1), p(side * w, top, z)};
            if (side < 0) p = new P[] {p[1], p[0], p[3], p[2]};
            double[] u = new double[4];
            for (int i = 0; i < 4; i++) u[i] = side * p[i].z;
            below.mapped(m, side * 7 + (int) (y * 10) * 31, p, u, new double[] {2 - top + y, 2 - top + y, 2, 2});
        }
    }

    private static P skin(int side, int i, double y) {
        double z = station(i, y);
        return new P(side * halfWidth(z, y), y, z);
    }

    /** A face of a wall that runs along the ship, seen from port (side 1) or starboard. */
    private static void plate(Mesh mesh, Mat m, int side, P aftLow, P foreLow, P foreHigh, P aftHigh) {
        if (side > 0) mesh.face(m, foreLow, aftLow, aftHigh, foreHigh);
        else mesh.face(m, aftLow, foreLow, foreHigh, aftHigh);
    }

    /** Short steps where the hull curves, and one wherever a hole or opening starts. */
    private static double[] slices() {
        java.util.TreeSet<Double> cuts = new java.util.TreeSet<>();
        for (double z = STERN; z <= BOW; z += z < QUARTER ? 1 : z < SHOULDER ? 2 : 0.5) cuts.add(z);
        cuts.add(LADDER_Z - 0.6);
        cuts.add(LADDER_Z + 0.6);
        cuts.add(HATCH_FROM);
        cuts.add(HATCH_TO);
        for (Stairs s : List.of(TO_ENGINES, TO_FACTORY, TO_ENGINE_FLOOR, TO_HOLD)) {
            cuts.add(s.z0());
            cuts.add(s.z1());
        }
        Double[] all = cuts.toArray(new Double[0]);
        List<Double> kept = new ArrayList<>();
        for (Double z : all) if (kept.isEmpty() || z - kept.getLast() > 1e-6) kept.add(z);
        return kept.stream().mapToDouble(d -> d).toArray();
    }

    private void buildHull() {
        double[] rows = {0, 0.6, 1.2, 2, 3.3, 3.7, 4, 6};
        for (int r = 0; r + 1 < rows.length; r++) {
            Mat m = rows[r] < 1.9 ? Mat.RED : rows[r] < 3 ? Mat.WEED : rows[r] < 3.6 ? Mat.STRIPE : Mat.BLUE;
            int row = (int) (rows[r] / 2);
            double g0 = m == Mat.RED ? girth(rows[r]) : rows[r], g1 = m == Mat.RED ? girth(rows[r + 1]) : rows[r + 1], low = 1 - (g0 / 2 - (int) (g0 / 2 + 1e-6)), high = low - (g1 - g0) / 2;
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < STATIONS; i++) {
                    P aft = skin(side, i, rows[r]), fore = skin(side, i + 1, rows[r]), foreHigh = skin(side, i + 1, rows[r + 1]), aftHigh = skin(side, i, rows[r + 1]);
                    skinned(m, side, false, m == Mat.RED, aft, fore, foreHigh, aftHigh);
                }
            }
            for (int k = 0; k < 6; k++) {
                P p0 = skin(1, 0, rows[r]).to(skin(-1, 0, rows[r]), k / 6.0), p1 = skin(1, 0, rows[r]).to(skin(-1, 0, rows[r]), (k + 1) / 6.0);
                P p2 = skin(1, 0, rows[r + 1]).to(skin(-1, 0, rows[r + 1]), (k + 1) / 6.0), p3 = skin(1, 0, rows[r + 1]).to(skin(-1, 0, rows[r + 1]), k / 6.0);
                hull.put(m, m.pick(k * 77 + row * 131), p0, p1, p2, p3, 0, high, 1, low);
            }
        }
        for (int i = 0; i < STATIONS; i++) {
            P[] p = {skin(-1, i, 0), skin(1, i, 0), skin(1, i + 1, 0), skin(-1, i + 1, 0)};
            hull.mapped(Mat.RED, 3, p, new double[] {p[0].x, p[1].x, p[2].x, p[3].x}, new double[] {p[0].z, p[1].z, p[2].z, p[3].z});
        }

        double[] cuts = slices();
        for (int c = 0; c + 1 < cuts.length; c++) {
            double z = cuts[c], z1 = cuts[c + 1], mid = (z + z1) / 2, floor = deckAt(mid), top = floor + rail(z, floor), top1 = floor + rail(z1, floor);
            for (int side = -1; side <= 1; side += 2) {
                if (floor > DECK) skinStrip(side, z, z1, DECK, floor, floor, Mat.BLUE);
                if (!gap(side, mid)) {
                    skinStrip(side, z, z1, floor, top, top1, Mat.BLUE);
                    double a = halfWidth(z, top), b = halfWidth(z1, top1), ia = Math.max(0, a - 0.3), ib = Math.max(0, b - 0.3);
                    P i0 = new P(side * ia, top, z), i1 = new P(side * ib, top1, z1);
                    capRail(side, z, z1, top, top1, a, b, gap(side, z - 0.01), gap(side, z1 + 0.01));
                    P f0 = new P(side * Math.min(ia, halfWidth(z, floor)), floor, Math.min(z, stem(floor))), f1 = new P(side * Math.min(ib, halfWidth(z1, floor)), floor, Math.min(z1, stem(floor)));
                    skinned(Mat.BULWARK, side, true, false, f0, f1, i1, i0);
                    if (gap(side, z - 0.01)) bulwarkEnd(side, z, floor, top, true);
                    if (gap(side, z1 + 0.01)) bulwarkEnd(side, z1, floor, top1, false);
                    double lo = Math.max(0, Math.min(halfWidth(z, floor), halfWidth(z1, floor)) - 0.3), hi = Math.max(halfWidth(z, floor), halfWidth(z1, floor));
                    if (hi > 0.05) solid(side * lo, floor, z, side * hi, (top + top1) / 2, z1);
                }
                // Rubbing strakes: a heavy one below the deck, a light one over the waterline
                // They stop at the ladder, or it would vanish behind them
                if (z > STERN + 0.4 && Math.abs(mid - LADDER_Z) > 0.6) {
                    if (z < FORE) strake(side, z, z1, 5.15, 5.55, 0.24);
                    strake(side, z, z1, 3.98, 4.12, 0.09);
                }
            }
            // Solid hull: full at the ends, hollow where the rooms are
            boolean hollow = mid > HOLD_AFT && mid < HOLD_FORE;
            double[] layers = {0, LOWER, 2, TWEEN - PLATE, DECK - PLATE, DECK, FORE_DECK};
            for (int k = 0; k < (floor > DECK ? 6 : 5); k++) {
                double w = halfWidth(mid, k == 5 ? FORE_DECK : k == 1 ? 1.5 : (layers[k] + layers[k + 1]) / 2);
                if (w < 0.05) continue;
                if (!hollow || k == 0 || k == 5) solid(-w, layers[k], z, w, layers[k + 1], z1);
                else if (k < 4) for (int side = -1; side <= 1; side += 2) solid(side * inner(mid, layers[k]), layers[k], z, side * w, layers[k + 1], z1);
            }
        }
        double w = halfWidth(STERN, DECK);
        block(hull, Mat.BLUE, Mat.CAP, -w, DECK, STERN - 0.02, w, DECK + rail(STERN, DECK) + 0.02, STERN + 0.3);
        // Rudder, shafts and blades
        hull.box(Mat.RED, Mat.RED, -0.15, 0, -28, 0.15, 2.8, -26.4);
        for (int side = -1; side <= 1; side += 2) {
            hull.cylinder(Mat.METAL, Mat.METAL, new P(side * 1.6, 1.1, -27.2), new P(side * 1.6, 1.1, -25), 0.2, 8, false);
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2 + 0.4;
                hull.beam(Mat.YELLOW, new P(side * 1.6, 1.1, -27), new P(side * 1.6 + Math.cos(a) * 0.95, 1.1 + Math.sin(a) * 0.95, -27 + i % 2 * 0.04), 0.22);
            }
            // Ladders from the water to the openings
            double x = side * (WIDTH + 0.06);
            for (int k = -1; k <= 1; k += 2) hull.beam(Mat.YELLOW, new P(x, 1.4, LADDER_Z + k * 0.35), new P(x, DECK + 0.05, LADDER_Z + k * 0.35), 0.1);
            for (double y = 1.6; y < DECK; y += 0.4) hull.beam(Mat.YELLOW, new P(x, y, LADDER_Z - 0.35), new P(x, y, LADDER_Z + 0.35), 0.07);
            solid(side * WIDTH, 1.4, LADDER_Z - 0.4, side * (WIDTH + 0.12), DECK, LADDER_Z + 0.4);
            // Old tires as fenders
            for (double z : new double[] {-25, -19, -13, -4, 8, 14}) {
                double t = halfWidth(z, 4.6);
                P[] tread = new P[14];
                for (int i = 0; i < 14; i++) tread[i] = p(side * (t + 0.17), 4.6 + Math.sin(i * Math.PI / 7) * 0.4, z + Math.cos(i * Math.PI / 7) * 0.4);
                hull.bar(Mat.BLACK, 0.16, 8, true, tread);
                double high = DECK + rail(z, DECK), over = halfWidth(z, high);
                // Its rope goes through the hole, up the side and over the rail
                for (int s = -1; s <= 1; s += 2) hull.rope(0.035, p(side * (t + 0.36), 4.9, z), p(side * (t + 0.3), 5.22, z + s * 0.03), p(side * (over + 0.13), high - 0.15, z + s * 0.09), p(side * (over + 0.13), high + 0.04, z + s * 0.1), p(side * (over - 0.4), high + 0.04, z + s * 0.1));
            }
            // Portholes of the rooms below
            for (double z : new double[] {-22, -15, -9.8, 3.4, 11.2, 16.6}) {
                double t = halfWidth(z, 4.6);
                for (int i = 0; i < 8; i++) {
                    double t0 = i * Math.PI / 4, t1 = (i + 1) * Math.PI / 4;
                    hull.beam(Mat.RUST, p(side * (t + 0.04), 4.62 + Math.sin(t0) * 0.3, z + Math.cos(t0) * 0.3), p(side * (t + 0.04), 4.62 + Math.sin(t1) * 0.3, z + Math.cos(t1) * 0.3), i % 2 == 0 ? 0.11 : 0.12);
                }
                P e = p(side * (t + 0.015), 4.36, z - 0.26), g = p(side * (t + 0.015), 4.36, z + 0.26), up = p(0, 0.52, 0);
                facing(hull, Mat.PORTHOLE, p(0, 4.6, z), e, g, g.add(up), e.add(up));
            }
            // Freeing ports in the bulwark, for the water that comes over: a hole with a flap
            for (double z : new double[] {-22.5, -16, -5.8, 9.6, 12.8}) {
                for (int k = 0; k < 2; k++) {
                    double plane = halfWidth(z, DECK) - k * 0.3, o = k == 0 ? side : -side, at = side * plane + o * 0.012;
                    facing(hull, Mat.BLACK, p(side * (plane - o * side), DECK + 0.3, z), p(at, DECK + 0.08, z - 0.45), p(at, DECK + 0.08, z + 0.45), p(at, DECK + 0.42, z + 0.45), p(at, DECK + 0.42, z - 0.45));
                }
                double skin = side * halfWidth(z, DECK);
                P in = p(side * 3, DECK + 0.2, z), l = p(skin + side * 0.03, DECK + 0.44, z - 0.45), q = p(skin + side * 0.03, DECK + 0.44, z + 0.45), down = p(side * 0.17, -0.3, 0);
                facing(hull, Mat.RUST, in, l.add(down), q.add(down), q, l);
                facing(hull, Mat.RUST, p(side * 9, DECK, z), l.add(down), q.add(down), q, l);
                hull.beam(Mat.METAL, l.add(p(0, 0, -0.05)), q.add(p(0, 0, 0.05)), 0.06);
            }
            // Bilge keel
            for (double z = -18; z < 8; z += 2) {
                P k0 = p(side * halfWidth(z, 1), 1, z), k1 = p(side * halfWidth(z + 2, 1), 1, z + 2), o = p(side * 0.3, -0.25, 0);
                facing(hull, Mat.RED, p(0, 0, z), k0, k1, k1.add(o), k0.add(o));
                facing(hull, Mat.RED, p(side * 9, 3, z), k0, k1, k1.add(o), k0.add(o));
            }
            anchor(side);
        }
        // Sill of the net opening
        hull.box(Mat.HAZARD, Mat.HAZARD, -WIDTH - 0.02, DECK - 0.1, GATE_FROM, -WIDTH + 0.45, DECK + 0.03, GATE_TO);
    }

    /** Drawn up into its hawsepipe. */
    private void anchor(int side) {
        double z = 27.2, hole = 7.3;
        P eye = p(side * (halfWidth(z, hole) + 0.06), hole, z), foot = p(side * (halfWidth(z, 5.6) + 0.22), 5.6, z);
        P out = p(side * 0.8, -0.35, 0.45).unit();
        hull.cylinder(Mat.RUST, Mat.BLACK, eye.sub(out.mul(0.3)), eye.add(out.mul(0.1)), 0.42, 10, false);
        hull.cylinder(Mat.METAL, Mat.BLACK, eye, eye.add(out.mul(0.14)), 0.3, 10, false);
        Mesh up = stowed.get(side < 0 ? 0 : 1);
        up.beam(Mat.RUST, eye.add(out.mul(0.12)), foot, 0.2);
        up.beam(Mat.RUST, foot.add(p(0, 0.02, -0.5)), foot.add(p(0, 0.02, 0.5)), 0.28);
        for (int k = -1; k <= 1; k += 2) {
            P root = foot.add(p(side * 0.05, 0, k * 0.42)), tip = foot.add(p(side * 0.3, 1, k * 0.62));
            up.beam(Mat.RUST, root, tip, 0.13);
            knee(up, Mat.RUST, root.add(p(0, 0.35, 0)), tip, root.add(p(0, 0.35, k * 0.38)), p(0.05, 0, 0));
        }
    }

    /** The same, hanging: its ring at the origin. And its chain, and the drum of the windlass around the X axis. */
    private void buildAnchor() {
        P ring = p(0, 0, 0), foot = p(0, -1.8, 0);
        for (int s = -1; s <= 1; s += 2) anchor.beam(Mat.METAL, p(0, 0.02, s * 0.13), p(0, -0.24, s * 0.13), 0.06);
        for (double y : new double[] {0.02, -0.24}) anchor.beam(Mat.METAL, p(0, y, -0.15), p(0, y, 0.15), 0.06);
        anchor.beam(Mat.RUST, ring.add(p(0, -0.2, 0)), foot, 0.2);
        anchor.beam(Mat.RUST, foot.add(p(0, 0, -0.5)), foot.add(p(0, 0, 0.5)), 0.28);
        for (int k = -1; k <= 1; k += 2) {
            P root = foot.add(p(0.05, 0, k * 0.42)), tip = foot.add(p(0.3, 1, k * 0.62));
            anchor.beam(Mat.RUST, root, tip, 0.13);
            knee(anchor, Mat.RUST, root.add(p(0, 0.35, 0)), tip, root.add(p(0, 0.35, k * 0.38)), p(0.05, 0, 0));
        }
        chain.links(0.25, 0.035, List.of(p(0, 0, 0), p(0, -1, 0)));
        windlass.cylinder(Mat.RUST, Mat.RUST, p(-1.4, 0, 0), p(1.4, 0, 0), 0.38, 12, false);
        for (int s = -1; s <= 1; s += 2) {
            // Where the chain bites, and the warping heads outside
            windlass.cylinder(Mat.METAL, Mat.METAL, p(s * 0.92, 0, 0), p(s * 1.24, 0, 0), 0.47, 8, false);
            windlass.cylinder(Mat.STEEL, Mat.STEEL, p(s * 1.4, 0, 0), p(s * 1.5, 0, 0), 0.46, 12, false);
            for (int i = 0; i < 4; i++) {
                double a = i * Math.PI / 2, c = Math.cos(a), n = Math.sin(a);
                windlass.beam(Mat.YELLOW, p(s * 0.35, c * 0.3, n * 0.3), p(s * 0.35, c * 0.49, n * 0.49), 0.1);
            }
        }
    }

    /** Turns of rope or chain on a deck, one over the other and none quite round. */
    private void coil(Mat m, double x, double y, double z, double thick) {
        List<P> way = spiral(p(x, y, z), 0.8, m == Mat.ROPE ? 5 : 3, thick, 0.13);
        if (m == Mat.ROPE) hull.rope(thick / 2, false, way);
        else hull.links(0.27, 0.036, way);
    }

    /** Turns that lie half inside, half on top of each other, from the outside in; the end runs off over the deck. */
    private static List<P> spiral(P at, double wide, double turns, double thick, double inward) {
        List<P> way = new ArrayList<>();
        int n = (int) (turns * 14);
        way.add(at.add(p(wide * 1.15, thick * 0.5, -wide * 0.75)));
        way.add(at.add(p(wide * 1.12, thick * 0.5, -wide * 0.3)));
        for (int i = 0; i <= n; i++) {
            double a = i * Math.PI / 7, t = i / 14.0, wobble = 1 + 0.05 * Math.sin(t * 2.3 * Math.PI) + 0.02 * Math.sin(i * 1.7), r = (wide - inward * t) * wobble;
            way.add(at.add(p(Math.cos(a) * r, thick * (0.5 + 0.42 * Math.max(0, t - 0.15)), Math.sin(a) * r)));
        }
        return way;
    }

    /** A rope hung up in long loops on a peg; out points away from the wall. */
    private void hank(P peg, P out) {
        P side = out.cross(p(0, 1, 0));
        hull.bar(Mat.METAL, 0.025, 6, false, peg.sub(out.mul(0.05)), peg.add(out.mul(0.2)), peg.add(out.mul(0.23)).add(p(0, 0.06, 0)));
        List<P> way = new ArrayList<>();
        for (int i = 0; i <= 48; i++) {
            double a = i * Math.PI / 8, t = i / 16.0, down = 0.42 + 0.05 * Math.sin(t * 5), wide = 0.13 + 0.05 * Math.sin(a / 2 + t);
            way.add(peg.add(out.mul(0.03 + t * 0.05)).add(p(0, -down + Math.cos(a) * (down + 0.02), 0)).add(side.mul(Math.sin(a) * (wide + 0.12 * (1 - Math.cos(a)) / 2))));
        }
        way.add(way.getLast().add(p(0, -0.3, 0)).add(side.mul(-0.12)));
        way.add(way.getLast().add(p(0, -0.75, 0)));
        hull.rope(0.03, false, way);
        P waist = peg.add(p(0, -0.3, 0)).add(out.mul(0.1));
        P[] band = new P[8];
        for (int i = 0; i < 8; i++) band[i] = waist.add(side.mul(Math.cos(i * Math.PI / 4) * 0.19)).add(out.mul(Math.sin(i * Math.PI / 4) * 0.11));
        hull.rope(0.026, true, List.of(band));
    }

    private void bulwarkEnd(int side, double z, double floor, double top, boolean aft) {
        double w = halfWidth(z, top), x0 = Math.min(side * w, side * (w - 0.3)), x1 = Math.max(side * w, side * (w - 0.3));
        if (aft) hull.face(Mat.HAZARD, new P(x1, floor, z), new P(x0, floor, z), new P(x0, top, z), new P(x1, top, z));
        else hull.face(Mat.HAZARD, new P(x0, floor, z), new P(x1, floor, z), new P(x1, top, z), new P(x0, top, z));
    }

    /** Black timber along the hull, its edges worn round. */
    private void strake(int side, double z, double z1, double y0, double y1, double out) {
        if (z >= stem(y0)) return;
        z1 = Math.min(z1, stem(y0));
        double w0 = halfWidth(z, y0), w1 = halfWidth(z1, y0), v0 = halfWidth(z, y1), v1 = halfWidth(z1, y1), h = (y1 - y0) * 0.25;
        P[] a = {p(side * w0, y0, z), p(side * (w0 + out), y0 + h, z), p(side * (v0 + out), y1 - h, z), p(side * v0, y1, z)};
        P[] b = {p(side * w1, y0, z1), p(side * (w1 + out), y0 + h, z1), p(side * (v1 + out), y1 - h, z1), p(side * v1, y1, z1)};
        for (int i = 0; i < 3; i++) plate(hull, Mat.BLACK, side, a[i], b[i], b[i + 1], a[i + 1]);
        P inside = a[0].to(b[2], 0.5);
        if (Math.abs(z - LADDER_Z - 0.6) < 0.01) facing(hull, Mat.BLACK, inside, a[0], a[1], a[2], a[3]);
        if (Math.abs(z1 - LADDER_Z + 0.6) < 0.01) facing(hull, Mat.BLACK, inside, b[0], b[1], b[2], b[3]);
    }

    /** The rail on top of the bulwark: wider than what it lies on. */
    private void capRail(int side, double z, double z1, double t0, double t1, double w0, double w1, boolean aftEnd, boolean foreEnd) {
        double over = 0.09, thick = 0.13;
        P[][] ends = new P[2][];
        for (int i = 0; i < 2; i++) {
            double at = i == 0 ? z : z1, t = (i == 0 ? t0 : t1) + 0.005, w = i == 0 ? w0 : w1, in = Math.max(0, w - 0.3 - over);
            ends[i] = new P[] {p(side * (w + over), t - thick, at), p(side * (w + over), t, at), p(side * in, t, at), p(side * in, t - thick, at)};
        }
        P inside = ends[0][0].to(ends[1][2], 0.5);
        for (int i = 0; i < 4; i++) facing(hull, Mat.CAP, inside, ends[0][i], ends[1][i], ends[1][(i + 1) % 4], ends[0][(i + 1) % 4]);
        if (aftEnd) facing(hull, Mat.CAP, inside, ends[0][0], ends[0][1], ends[0][2], ends[0][3]);
        if (foreEnd) facing(hull, Mat.CAP, inside, ends[1][0], ends[1][1], ends[1][2], ends[1][3]);
    }

    /** A face that looks away from this point, whatever way its corners were given. */
    private static void facing(Mesh mesh, Mat m, P inside, P a, P b, P c, P d) {
        P n = b.sub(a).cross(d.sub(a)), out = a.to(c, 0.5).sub(inside);
        if (n.x * out.x + n.y * out.y + n.z * out.z < 0) mesh.face(m, b, a, d, c);
        else mesh.face(m, a, b, c, d);
    }

    /** Triangular plate in a corner: from the corner to two tips, this thick to both sides. */
    private static void knee(Mesh mesh, Mat m, P corner, P a, P b, P half) {
        P inside = corner.add(a).add(b).mul(1 / 3.0);
        for (int s = -1; s <= 1; s += 2) {
            P t = half.mul(s), x = corner.add(t), y = a.add(t), z = b.add(t);
            facing(mesh, m, inside, x, y, y.to(z, 0.5), z);
        }
        facing(mesh, m, inside, a.add(half), a.sub(half), b.sub(half), b.add(half));
    }

    private void skinStrip(int side, double z, double z1, double y0, double y1, double y2, Mat m) {
        P a = new P(side * halfWidth(z, y0), y0, Math.min(z, stem(y0))), b = new P(side * halfWidth(z1, y0), y0, Math.min(z1, stem(y0)));
        P c = new P(side * halfWidth(z1, y2), y2, Math.min(z1, stem(y2))), d = new P(side * halfWidth(z, y1), y1, Math.min(z, stem(y1)));
        skinned(m, side, false, false, a, b, c, d);
    }

    /** What is welded and bolted to the inside of the bulwark, and the gallows at the stern. */
    private void buildFittings() {
        for (int side = -1; side <= 1; side += 2) {
            for (double z = STERN + 1.4; z < 30.5; z += z < 10 ? 1.6 : 1.2) {
                double floor = deckAt(z), w = halfWidth(z, floor) - 0.3, t = floor + rail(z, floor) - 0.12, wt = halfWidth(z, t) - 0.3;
                if (w < 0.7 || gap(side, z - 0.35) || gap(side, z + 0.35) || Math.abs(z - FORE) < 0.3) continue;
                P low = p(side * Math.min(w, wt), floor, z);
                knee(hull, Mat.CAP, low, p(side * (Math.min(w, wt) - 0.3), floor, z), p(side * wt, Math.min(t, floor + 1.1), z), p(0, 0, 0.035));
            }
        }
        // Gallows: two legs, a beam, blocks for the warps
        double y = DECK, z = -27.35, h = y + 5.6;
        for (int side = -1; side <= 1; side += 2) {
            double x = side * 4.72;
            hull.beam(Mat.YELLOW, p(x, y, z), p(side * 4.1, h, z), 0.34);
            hull.beam(Mat.YELLOW, p(x, y, z + 2.3), p(side * 4.15, h - 0.7, z + 0.1), 0.2);
            for (double k : new double[] {z, z + 2.3}) block(hull, Mat.STEEL, Mat.STEEL, x - 0.3, y, k - 0.28, x + 0.3, y + 0.12, k + 0.28);
            solid(x - 0.18, y, z - 0.17, x + 0.18, y + 3, z + 0.17);
            solid(x - 0.1, y, z + 2.2, x + 0.1, y + 0.8, z + 2.4);
            knee(hull, Mat.YELLOW, p(side * 4.05, h - 0.1, z), p(side * 3.1, h - 0.1, z), p(side * 4.2, h - 1, z), p(0, 0, 0.05));
            // Sheaves, and a rope left to rot
            hull.beam(Mat.METAL, p(side * 2.4, h - 0.1, z), p(side * 2.4, h - 0.55, z), 0.1);
            hull.cylinder(Mat.RUST, Mat.METAL, p(side * 2.4 - 0.09, h - 0.75, z), p(side * 2.4 + 0.09, h - 0.75, z), 0.28, 10, false);
            hull.cylinder(Mat.BLACK, Mat.BLACK, p(side * 2.4 - 0.05, h - 0.75, z), p(side * 2.4 + 0.05, h - 0.75, z), 0.31, 10, false);
            hull.slack(0.032, 0.12, p(side * 2.4, h - 1.05, z), p(side * 2.7, y + 0.35, z + 0.7));
        }
        hull.beam(Mat.YELLOW, p(-4.35, h, z), p(4.35, h, z), 0.36);
        hull.box(Mat.HAZARD, Mat.HAZARD, -0.9, h - 0.2, z - 0.2, 0.9, h + 0.2, z + 0.2);
        hull.box(Mat.BLACK, Mat.BLACK, -0.24, h - 0.42, z + 0.02, 0.24, h - 0.18, z + 0.3);
        hull.box(Mat.LAMP, Mat.LAMP, -0.19, h - 0.46, z + 0.07, 0.19, h - 0.42, z + 0.27);
    }

    // ---- floors that follow the hull ----

    private record Hole(double x0, double x1, double z0, double z1) {
        static Hole of(Stairs s) {
            return new Hole(s.x0, s.x1, s.z0(), s.z1());
        }
    }

    private void buildDecks() {
        double[] cuts = slices();
        List<Hole> main = List.of(Hole.of(TO_ENGINES), Hole.of(TO_FACTORY), new Hole(-HATCH_X, HATCH_X, HATCH_FROM, HATCH_TO)), tween = List.of(Hole.of(TO_ENGINE_FLOOR), Hole.of(TO_HOLD));
        for (int c = 0; c + 1 < cuts.length; c++) {
            double z = cuts[c], z1 = cuts[c + 1], mid = (z + z1) / 2, y = deckAt(mid);
            boolean hollow = mid > HOLD_AFT && mid < HOLD_FORE, engine = mid < ENGINE_BULKHEAD, water = !engine && mid < FISH_BULKHEAD;
            for (double[] span : spans(-20, 20, mid, y > DECK ? List.of() : main)) {
                strip(hull, y > DECK ? Mat.STEEL : Mat.PLANK, z, z1, y, span, halfWidth(z, y), halfWidth(z1, y), true);
                if (!hollow) continue;
                strip(below, Mat.CEILING_STEEL, z, z1, y - PLATE, span, inner(z, 8), inner(z1, 8), false);
                double w = halfWidth(mid, DECK);
                solid(Math.max(span[0], -w), DECK - PLATE, z, Math.min(span[1], w), DECK, z1);
            }
            if (!hollow) continue;
            for (double[] span : spans(-20, 20, mid, tween)) {
                strip(below, engine ? Mat.GRATING : water ? Mat.STEEL : Mat.TILES, z, z1, TWEEN, span, inner(z, 8), inner(z1, 8), true);
                strip(below, engine || water ? Mat.CEILING_STEEL : Mat.COLD, z, z1, TWEEN - PLATE, span, inner(z, 8), inner(z1, 8), false);
                double w = inner(mid, 8);
                if (Math.min(span[1], w) > Math.max(span[0], -w)) solid(Math.max(span[0], -w), TWEEN - PLATE, z, Math.min(span[1], w), TWEEN, z1);
            }
            strip(below, engine ? Mat.STEEL : water ? Mat.TILES : Mat.ICE, z, z1, LOWER, new double[] {-20, 20}, inner(z, 2), inner(z1, 2), true);
            for (int side = -1; side <= 1; side += 2) {
                double l0 = inner(z, 2), l1 = inner(z1, 2), u0 = inner(z, 8), u1 = inner(z1, 8);
                Mat low = engine ? Mat.BULKHEAD : water ? Mat.TILES : Mat.COLD, high = !engine && !water ? Mat.TILES : Mat.BULKHEAD;
                lining(low, side, z, z1, l0, l1, LOWER, TWEEN);
                lining(high, side, z, z1, u0, u1, TWEEN, DECK);
            }
        }
        for (Hole h : main) rim(below, h, DECK);
        for (Hole h : tween) rim(below, h, TWEEN);
        // Ends of the hollow part, and the bulkheads with their doors
        double a = HOLD_AFT, f = HOLD_FORE, lowTop = TWEEN - PLATE, highTop = DECK - PLATE;
        for (double[] level : new double[][] {{LOWER, lowTop, 2}, {TWEEN, highTop, 8}}) {
            double wa = inner(a, level[2]), wf = inner(f, level[2]);
            below.face(Mat.BULKHEAD, new P(-wa, level[0], a), new P(wa, level[0], a), new P(wa, level[1], a), new P(-wa, level[1], a));
            below.face(level[0] > 2 ? Mat.TILES : Mat.COLD, new P(wf, level[0], f), new P(-wf, level[0], f), new P(-wf, level[1], f), new P(wf, level[1], f));
        }
        for (double z : new double[] {ENGINE_BULKHEAD, FISH_BULKHEAD}) {
            for (double[] level : new double[][] {{LOWER, lowTop, 2}, {TWEEN, highTop, 8}}) {
                double w = inner(z, level[2]) + 0.1;
                partition(below, Mat.BULKHEAD, true, z, -w, w, level[0], level[1], new Opening(-DOOR, DOOR, level[0], level[0] + DOOR_TOP, false));
                for (int k = -1; k <= 1; k += 2) {   // hazard frame around the door
                    double zf = z + k * 0.125;
                    for (double x : new double[] {-DOOR - 0.1, DOOR}) below.box(Mat.HAZARD, Mat.HAZARD, x, level[0], zf - 0.02, x + 0.1, level[0] + DOOR_TOP, zf + 0.02);
                    below.box(Mat.HAZARD, Mat.HAZARD, -DOOR - 0.1, level[0] + DOOR_TOP, zf - 0.02, DOOR + 0.1, level[0] + DOOR_TOP + 0.1, zf + 0.02);
                }
            }
        }
        // Over the engines: one narrow passage with a cramped room behind each door
        double p = AISLE + 0.1;
        partition(below, Mat.BULKHEAD, false, p, a, ENGINE_BULKHEAD, TWEEN, highTop, door(-22.4), door(-14));
        partition(below, Mat.BULKHEAD, false, -p, a, ENGINE_BULKHEAD, TWEEN, highTop, door(-17.7), door(-12.1));
        for (int side = -1; side <= 1; side += 2) {
            partition(below, Mat.BULKHEAD, false, side * 4.2, a, ENGINE_BULKHEAD, TWEEN, highTop);
            partition(below, Mat.BULKHEAD, true, -16.5, side > 0 ? p + 0.1 : -4.1, side > 0 ? 4.1 : -p - 0.1, TWEEN, highTop);
            // The water room, the hold and the factory are lined too: insulation and tanks take the rest of the hull
            partition(below, Mat.TILES, false, side * 2.3, ENGINE_BULKHEAD, FISH_BULKHEAD, LOWER, lowTop);
            partition(below, Mat.COLD, false, side * 3.2, FISH_BULKHEAD, f, LOWER, lowTop);
            partition(below, Mat.TILES, false, side * 3.2, FISH_BULKHEAD, f, TWEEN, highTop);
        }
        stairs(below, TO_ENGINES);
        stairs(below, TO_FACTORY);
        stairs(below, TO_ENGINE_FLOOR);
        stairs(below, TO_HOLD);
        guard(house, TO_ENGINES);
        guard(below, TO_HOLD);
        guard(below, TO_ENGINE_FLOOR);
        // Frames under both decks: the pipes go right through them
        for (double z = -23; z < HOLD_FORE; z += 1.9) {
            double at = z;
            if (java.util.stream.DoubleStream.of(-22.8, -21, -14, -13, -12.5, -7, 0, 6, 16.5).anyMatch(l -> Math.abs(l - at) < 0.3) || Math.abs(z - ENGINE_BULKHEAD) < 0.3 || Math.abs(z - FISH_BULKHEAD) < 0.3) continue;
            double w = z < ENGINE_BULKHEAD ? 4.1 : 3.1;
            for (int k = 0; k < 2; k++) for (double[] span : spans(-w, w, z, k == 0 ? main : tween)) {
                double top = k == 0 ? highTop : lowTop;
                below.box(Mat.RUST, Mat.RUST, span[0], top - 0.11, z - 0.03, span[1], top, z + 0.03);
                below.box(Mat.METAL, Mat.METAL, span[0], top - 0.14, z - 0.09, span[1], top - 0.11, z + 0.09);
            }
        }
        // Few lamps, and low
        for (double z : new double[] {-21, -14, -7, 0, 6, 16.5}) {
            lamp(below, 0, highTop, z);
            lamp(below, 0, lowTop, z);
        }
        for (int side = -1; side <= 1; side += 2) {
            lamp(below, side * 2.2, highTop, -22.8);
            lamp(below, side * 2.2, highTop, -13);
            lamp(below, side * 3.6, lowTop, -12.5);
        }
    }

    /** Narrow door in a wall inside the hull, from z on. */
    private static Opening door(double z) {
        return new Opening(z, z + 1, TWEEN, TWEEN + DOOR_TOP, false);
    }

    private static void lamp(Mesh mesh, double x, double ceiling, double z) {
        boolean dead = Math.floorMod((int) (x * 10) * 3 + (int) (z * 10) * 7 + (int) (ceiling * 10), 4) == 0;
        mesh.box(Mat.METAL, Mat.METAL, x - 0.4, ceiling - 0.05, z - 0.15, x + 0.4, ceiling - 0.005, z + 0.15);
        Mat m = dead ? Mat.DEAD_LAMP : Mat.LAMP;
        mesh.box(m, m, x - 0.35, ceiling - 0.12, z - 0.1, x + 0.35, ceiling - 0.05, z + 0.1);
    }

    /** What is left of a stretch of floor between the holes. */
    private static List<double[]> spans(double x0, double x1, double z, List<Hole> holes) {
        List<double[]> left = new ArrayList<>(List.of(new double[] {x0, x1}));
        for (Hole h : holes) {
            if (z < h.z0 || z > h.z1) continue;
            List<double[]> next = new ArrayList<>();
            for (double[] s : left) {
                if (h.x1 <= s[0] || h.x0 >= s[1]) {
                    next.add(s);
                    continue;
                }
                if (h.x0 > s[0] + 1e-6) next.add(new double[] {s[0], h.x0});
                if (h.x1 < s[1] - 1e-6) next.add(new double[] {h.x1, s[1]});
            }
            left = next;
        }
        return left;
    }

    /** Floor or ceiling between two cross-sections, with planks that run straight along the ship. */
    private static void strip(Mesh mesh, Mat m, double z, double z1, double y, double[] span, double w0, double w1, boolean up) {
        double s = 1 / 16.0, v = (z - Math.floor(z / 2) * 2) / 2;
        for (int k = -6; k < 6; k++) {
            double a = Math.max(k * 2, span[0]), b = Math.min(k * 2 + 2, span[1]);
            if (a >= b) continue;
            double[] x = {Math.clamp(a, -w1, w1), Math.clamp(b, -w1, w1), Math.clamp(b, -w0, w0), Math.clamp(a, -w0, w0)};
            if (x[1] - x[0] < 1e-6 && x[2] - x[3] < 1e-6) continue;
            P[] p = {new P(x[0], y, z1), new P(x[1], y, z1), new P(x[2], y, z), new P(x[3], y, z)};
            float[] uv = new float[8];
            int slot = m.pick(k * 257 + (int) Math.floor((z + z1) / 4) * 1009 + (int) (y * 10) * 31);
            int[] order = up ? new int[] {0, 1, 2, 3} : new int[] {3, 2, 1, 0};
            for (int i = 0; i < 4; i++) {
                int o = order[i];
                uv[i * 2] = (float) ((slot % 16 + Math.clamp((x[o] - k * 2) / 2, 0.001, 0.999)) * s);
                uv[i * 2 + 1] = (float) ((slot / 16 + Math.clamp(v + (o < 2 ? (z1 - z) / 2 : 0), 0.001, 0.999)) * s);
            }
            mesh.quads.add(new Quad(p[order[0]], p[order[1]], p[order[2]], p[order[3]], uv, new P(0, up ? 1 : -1, 0), false));
        }
    }

    /** Cut edges of a hole in a floor. */
    private static void rim(Mesh mesh, Hole h, double y) {
        double b = y - PLATE, in = 0.02;   // clear of the slabs, which have edges of their own
        h = new Hole(h.x0 + in, h.x1 - in, h.z0 + in, h.z1 - in);
        mesh.face(Mat.HAZARD, new P(h.x0, b, h.z1), new P(h.x0, b, h.z0), new P(h.x0, y, h.z0), new P(h.x0, y, h.z1));
        mesh.face(Mat.HAZARD, new P(h.x1, b, h.z0), new P(h.x1, b, h.z1), new P(h.x1, y, h.z1), new P(h.x1, y, h.z0));
        mesh.face(Mat.HAZARD, new P(h.x0, b, h.z0), new P(h.x1, b, h.z0), new P(h.x1, y, h.z0), new P(h.x0, y, h.z0));
        mesh.face(Mat.HAZARD, new P(h.x1, b, h.z1), new P(h.x0, b, h.z1), new P(h.x0, y, h.z1), new P(h.x1, y, h.z1));
    }

    private void stairs(Mesh mesh, Stairs s) {
        int n = (int) Math.round(s.drop / 0.5);
        for (int i = 1; i < n; i++) step(mesh, s.x0, s.yTop - 0.5 * i, s.zTop + s.dir * 0.6 * (i - 1), s.x1, s.zTop + s.dir * 0.6 * i);
        for (double x : new double[] {s.x0 + 0.03, s.x1 - 0.03}) {
            mesh.beam(Mat.YELLOW, new P(x, s.yTop - 0.2, s.zTop), new P(x, s.yTop - s.drop + 0.15, s.zEnd() + s.dir * 0.25), 0.12);
        }
    }

    /** Rails on three sides of a stairwell. */
    private void guard(Mesh mesh, Stairs s) {
        railing(mesh, new P(s.x0 - 0.05, s.yTop, s.z0()), new P(s.x0 - 0.05, s.yTop, s.z1()));
        railing(mesh, new P(s.x1 + 0.05, s.yTop, s.z0()), new P(s.x1 + 0.05, s.yTop, s.z1()));
        double end = s.holeEnd() + s.dir * 0.05;
        railing(mesh, new P(s.x0, s.yTop, end), new P(s.x1, s.yTop, end));
    }

    private void step(Mesh mesh, double x0, double top, double z0, double x1, double z1) {
        double a = Math.min(z0, z1), b = Math.max(z0, z1);
        block(mesh, Mat.STEEL, Mat.STEEL, x0, top - 0.12, a, x1, top, b);
    }

    private void railing(Mesh mesh, P p, P q) {
        railing(mesh, p, q, Mat.CAP);
    }

    private void railing(Mesh mesh, P p, P q, Mat bar) {
        P d = q.sub(p);
        int n = Math.max(1, (int) Math.round(d.length() / 2));
        // Rails that meet at a corner differ a little, or their faces would flicker
        boolean across = Math.abs(d.x) > Math.abs(d.z);
        double low = across ? 0.03 : 0, thick = across ? 0.06 : 0.075, post = across ? 0.105 : 0.13;
        for (int i = 0; i <= n; i++) {
            P at = p.to(q, i / (double) n);
            mesh.beam(Mat.CAP, at, at.add(new P(0, 1.02 - low, 0)), post);
        }
        for (double h : new double[] {0.55 - low, 1.05 - low}) {
            if (bar != Mat.ROPE) mesh.beam(bar, p.add(new P(0, h, 0)), q.add(new P(0, h, 0)), thick);
            else for (int i = 0; i < n; i++) mesh.slack(0.035, 0.15, p.to(q, i / (double) n).add(new P(0, h, 0)), p.to(q, (i + 1) / (double) n).add(new P(0, h, 0)));   // the rail is gone, somebody tied a rope
        }
        solid(Math.min(p.x, q.x) - 0.06, p.y, Math.min(p.z, q.z) - 0.06, Math.max(p.x, q.x) + 0.06, p.y + 1.1, Math.max(p.z, q.z) + 0.06);
    }

    // ---- walls ----

    /** Door or window in a wall: from/to along the wall, bottom, top. */
    private record Opening(double from, double to, double y0, double y1, boolean glass) {}

    private interface Piece {
        void put(double from, double to, double y0, double y1);
    }

    private static void around(double from, double to, double y0, double y1, Opening[] openings, Piece piece) {
        double at = from;
        for (Opening o : openings) {
            if (o.from > at + 1e-6) piece.put(at, o.from, y0, y1);
            if (o.y0 > y0 + 1e-6) piece.put(o.from, o.to, y0, o.y0);
            if (o.y1 < y1 - 1e-6) piece.put(o.from, o.to, o.y1, y1);
            at = o.to;
        }
        if (at < to - 1e-6) piece.put(at, to, y0, y1);
    }

    /** Outer wall of the house: painted outside, paneled inside. Openings go in order. alongX: the wall runs across the ship. */
    private void wall(boolean alongX, double at, int out, double from, double to, double y0, double y1, Opening... openings) {
        double in = at - out * 0.25, seam = at - out * 0.13;
        around(from, to, y0, y1, openings, (a, b, lo, hi) -> {
            // At the corners the outside goes all the way around, or the paneling shows on the end of the wall
            double more = alongX ? 0.12 : 0, less = alongX ? 0 : 0.13;
            slabbed(hull, Mat.HOUSE, alongX, Math.min(at, seam), Math.max(at, seam), a == from ? a - more : a, b == to ? b + more : b, lo, hi, y0);
            slabbed(house, Mat.PANEL, alongX, Math.min(in, seam), Math.max(in, seam), a == from ? a + less : a, b == to ? b - less : b, lo, hi, y0);
            if (alongX) solid(a, lo, in, b, hi, at);
            else solid(in, lo, a, at, hi, b);
            if (lo < y0 + 1e-6) proud(hull, Mat.CAP, alongX, at, out * 0.025, a, b, y0, y0 + 0.12);
        });
        // Stiffeners between the windows, with a knee under the deck above
        double last = from;
        for (int i = 0; i <= openings.length; i++) {
            double next = i == openings.length ? to : openings[i].from, mid = (last + next) / 2;
            if (next - last > 0.6 && !(alongX && Math.abs(mid) < 1.9)) {
                proud(hull, Mat.CAP, alongX, at, out * 0.07, mid - 0.05, mid + 0.05, y0 + 0.12, y1);
                P corner = alongX ? p(mid, y1, at) : p(at, y1, mid), o = alongX ? p(0, 0, out * 0.36) : p(out * 0.36, 0, 0);
                knee(hull, Mat.CAP, corner, corner.add(o), corner.add(p(0, -0.34, 0)), alongX ? p(0.04, 0, 0) : p(0, 0, 0.04));
            }
            if (i < openings.length) last = openings[i].to;
        }
        // A hood over every window, against the rain
        for (Opening o : openings) if (o.glass) {
            double a = o.from - 0.1, b = o.to + 0.1, y = o.y1 + 0.13, z = at + out * 0.17, in2 = at;
            P[] q = alongX ? new P[] {p(a, y, in2), p(b, y, in2), p(b, y - 0.08, z), p(a, y - 0.08, z)} : new P[] {p(in2, y, a), p(in2, y, b), p(z, y - 0.08, b), p(z, y - 0.08, a)};
            P low = q[0].to(q[2], 0.5).add(p(0, -1, 0)), high = low.add(p(0, 2, 0));
            facing(hull, Mat.CAP, low, q[0], q[1], q[2], q[3]);
            facing(hull, Mat.CAP, high, q[0], q[1], q[2], q[3]);
        }
        for (Opening o : openings) {
            frame(hull, Mat.CAP, alongX, seam, at + out * 0.05, o, y0);
            frame(house, Mat.BEAM, alongX, seam, in - out * 0.02, o, y0);
        }
        panes(alongX, at - out * 0.17, openings);
    }

    /** A strip that stands out from a wall by this much. */
    private static void proud(Mesh mesh, Mat m, boolean alongX, double wall, double by, double from, double to, double y0, double y1) {
        double t0 = Math.min(wall, wall + by), t1 = Math.max(wall, wall + by);
        if (alongX) mesh.box(m, m, from, y0, t0, to, y1, t1);
        else mesh.box(m, m, t0, y0, from, t1, y1, to);
    }

    /** Casing around a door or window. */
    private static void frame(Mesh mesh, Mat m, boolean alongX, double t0, double t1, Opening o, double floor) {
        double lo = Math.min(t0, t1), hi = Math.max(t0, t1), wide = 0.06, in = 0.03;
        boolean door = o.y0 < floor + 1e-6;
        double bottom = door ? o.y0 : o.y0 - wide;
        double[][] bars = {{o.from - wide, bottom, o.from + in, o.y1 + wide}, {o.to - in, bottom, o.to + wide, o.y1 + wide}, {o.from + in, o.y1 - in, o.to - in, o.y1 + wide}, {o.from + in, o.y0 - wide, o.to - in, o.y0 + in}};
        for (int i = 0; i < (door ? 3 : 4); i++) {
            double[] b = bars[i];
            if (alongX) mesh.box(m, m, b[0], b[1], lo, b[2], b[3], hi);
            else mesh.box(m, m, lo, b[1], b[0], hi, b[3], b[2]);
        }
    }

    private void partition(Mesh mesh, Mat m, boolean alongX, double at, double from, double to, double y0, double y1, Opening... openings) {
        around(from, to, y0, y1, openings, (a, b, lo, hi) -> {
            slabbed(mesh, m, alongX, at - 0.1, at + 0.1, a, b, lo, hi, y0);
            if (alongX) solid(a, lo, at - 0.1, b, hi, at + 0.1);
            else solid(at - 0.1, lo, a, at + 0.1, hi, b);
            if (m == Mat.PANEL) for (int k = -1; k <= 1; k += 2) {   // skirting and cornice
                if (lo < y0 + 1e-6) proud(mesh, Mat.BEAM, alongX, at + k * 0.1, k * 0.022, a, b, lo + 0.03, lo + 0.17);
                if (hi > y1 - 1e-6) proud(mesh, Mat.BEAM, alongX, at + k * 0.1, k * 0.035, a, b, hi - 0.13, hi - 0.03);
            }
        });
        if (m == Mat.PANEL) for (Opening o : openings) frame(mesh, Mat.BEAM, alongX, at - 0.12, at + 0.12, o, y0);
        panes(alongX, at, openings);
    }

    private static void slabbed(Mesh mesh, Mat m, boolean alongX, double t0, double t1, double a, double b, double lo, double hi, double floor) {
        double x0 = alongX ? a : t0, x1 = alongX ? b : t1, z0 = alongX ? t0 : a, z1 = alongX ? t1 : b;
        P p = new P(x0, lo, z0), q = new P(x1, lo, z0), r = new P(x1, lo, z1), s = new P(x0, lo, z1);
        P e = new P(x0, hi, z0), f = new P(x1, hi, z0), g = new P(x1, hi, z1), h = new P(x0, hi, z1);
        mesh.panel(m, s, r, g, h, floor);
        mesh.panel(m, q, p, e, f, floor);
        mesh.panel(m, r, q, f, g, floor);
        mesh.panel(m, p, s, h, e, floor);
        mesh.face(m, h, g, f, e);
        mesh.face(m, p, q, r, s);
    }

    private void panes(boolean alongX, double at, Opening[] openings) {
        for (Opening o : openings) {
            if (!o.glass) continue;
            P p = alongX ? new P(o.from, o.y0, at) : new P(at, o.y0, o.from), q = alongX ? new P(o.to, o.y1, at) : new P(at, o.y1, o.to);
            Mat m = o.y0 < BRIDGE && Math.floorMod((int) (o.from * 10) * 7 + (int) (at * 10), 6) == 0 ? Mat.BOARDS : Mat.GLASS;   // some are nailed shut
            // Its lower edge, where the dirt gathers
            double w = Math.min(1, (o.to - o.from) / 2), h = Math.min(1, (o.y1 - o.y0) / 2);
            hull.put(m, m.pick(Mesh.spot(p, q, p.to(q, 0.5))), p, new P(q.x, p.y, q.z), q, new P(p.x, q.y, p.z), 0, 1 - h, w, 1);
            solid(p.x - (alongX ? 0 : 0.04), p.y, p.z - (alongX ? 0.04 : 0), q.x + (alongX ? 0 : 0.04), q.y, q.z + (alongX ? 0.04 : 0));
        }
    }

    /** A row of equal windows, with an optional door cut in at a given place. */
    private static Opening[] windows(double from, double to, double y0, double y1, double width, double post) {
        List<Opening> all = new ArrayList<>();
        int n = (int) Math.floor((to - from + post) / (width + post));
        double left = from + (to - from - n * width - (n - 1) * post) / 2;
        for (int i = 0; i < n; i++) all.add(new Opening(left + i * (width + post), left + i * (width + post) + width, y0, y1, true));
        return all.toArray(new Opening[0]);
    }

    private static Opening[] with(Opening door, Opening... windows) {
        List<Opening> all = new ArrayList<>();
        // Room for the leaf of the front door, folded back against the wall
        for (Opening w : windows) if (w.to < door.from - (door.from == -DOOR ? 1.2 : 0.1) || w.from > door.to + 0.1) all.add(w);
        all.add(door);
        all.sort(java.util.Comparator.comparingDouble(Opening::from));
        return all.toArray(new Opening[0]);
    }

    /** Flat floor of the house with a stairwell in it. */
    private void slab(double x0, double z0, double x1, double z1, double y, @Nullable Stairs hole) {
        List<double[]> parts = new ArrayList<>();
        if (hole == null) parts.add(new double[] {x0, z0, x1, z1});
        else {
            parts.add(new double[] {x0, z0, x1, hole.z0()});
            parts.add(new double[] {x0, hole.z1(), x1, z1});
            parts.add(new double[] {x0, hole.z0(), hole.x0, hole.z1()});
            parts.add(new double[] {hole.x1, hole.z0(), x1, hole.z1()});
        }
        for (double[] p : parts) {
            hull.box(Mat.ROOF, Mat.STEEL, Mat.CAP, p[0], y - PLATE, p[1], p[2], y, p[3]);
            solid(p[0], y - PLATE, p[1], p[2], y, p[3]);
        }
        if (hole != null) rim(house, Hole.of(hole), y);
    }

    /** Ceiling below and boards on top of a slab, inside a room. */
    private static void lining(Mesh mesh, Mat m, double x0, double z0, double x1, double z1, double y, boolean up, @Nullable Stairs hole) {
        double[] cuts = hole == null ? new double[] {z0, z1} : new double[] {z0, hole.z0(), hole.z1(), z1};
        for (int i = 0; i + 1 < cuts.length; i++) {
            for (double[] s : spans(x0, x1, (cuts[i] + cuts[i + 1]) / 2, hole == null ? List.of() : List.of(Hole.of(hole)))) {
                for (double z = cuts[i]; z < cuts[i + 1] - 1e-6; ) {
                    double next = Math.min(cuts[i + 1], Math.floor(z / 2 + 1e-6) * 2 + 2);
                    strip(mesh, m, z, next, y, s, 20, 20, up);
                    z = next;
                }
            }
        }
    }

    // ---- superstructure: mess and stores, cabins, bridge ----

    private void buildHouse() {
        onto = house;
        double a = DECK, b = CABINS - PLATE, h = DOOR_TOP, p = AISLE + 0.1;
        Opening[] side1 = windows(-23.4, -11.6, a + 1.05, a + 1.75, 0.8, 1.3);
        wall(false, 4.4, 1, -24, -11, a, b, side1);
        wall(false, -4.4, -1, -24, -11, a, b, side1);
        Opening front = new Opening(-DOOR, DOOR, a, a + h, false);
        wall(true, -11, 1, -4.15, 4.15, a, b, with(front, windows(-4, 4, a + 1.05, a + 1.75, 0.8, 0.9)));
        wall(true, -24, -1, -4.15, 4.15, a, b, front);
        slab(-4.9, -24.5, 4.9, -10.5, CABINS, TO_CABINS);
        lining(house, Mat.CEILING, -4.15, -23.75, 4.15, -11.25, b - 0.03, false, TO_CABINS);
        lining(house, Mat.PLANK, -4.15, -23.75, 4.15, -11.25, a + 0.03, true, TO_ENGINES);   // lit by the lamps, not by the sky
        // One passage from door to door: stores and mess to port, stairs and galley to starboard
        partition(house, Mat.PANEL, false, p, -23.75, -11.25, a, b, new Opening(-17.3, -16.3, a, a + h, false), new Opening(-12.3, -11.35, a, a + h, false));
        partition(house, Mat.PANEL, false, -p, -23.75, -11.25, a, b, new Opening(HEAD_FROM, HEAD_TO, a, a + h, false), new Opening(-17.3, -16.3, a, a + h, false), new Opening(-14.3, -13.3, a, a + h, false));
        for (int side = -1; side <= 1; side += 2) partition(house, Mat.PANEL, true, -16.05, side > 0 ? p + 0.1 : -4.15, side > 0 ? 4.15 : -p - 0.1, a, b);
        for (double z : new double[] {-20, -13.5}) for (double x : new double[] {-2.2, 0, 2.2}) lamp(house, x, b, z);
        rafters(TO_CABINS, 4.15, b - 0.03, -22.9, -18.6, -14.9, -12.2);
        // Flashlights hanging head down on a board, in the passage right behind the front door
        house.box(Mat.WOOD, Mat.WOOD, -0.6, a + 1.22, -12.14, -0.56, a + 1.72, -11.42);
        for (double z : new double[] {-11.98, -11.78, -11.58}) {
            double x = -0.47;
            house.bar(Mat.STEEL, 0.012, 5, false, p(-0.56, a + 1.62, z), p(x, a + 1.62, z), p(x, a + 1.66, z));
            house.bar(Mat.BLACK, 0.01, 5, true, p(x, a + 1.6, z - 0.03), p(x, a + 1.64, z), p(x, a + 1.6, z + 0.03));
            house.lathe(Mat.ENGINE, Mat.ENGINE, p(x, a + 1.34, z), 10, new double[] {0, 0.045}, new double[] {0.24, 0.045}, new double[] {0.26, 0.035});
            house.lathe(Mat.ENGINE, Mat.GLASS, p(x, a + 1.27, z), 10, new double[] {0, 0.07}, new double[] {0.07, 0.07}, new double[] {0.11, 0.045});
        }
        solid(-0.6, a + 1.2, -12.14, -0.56, a + 1.72, -11.42);   // only the board: the passage is narrow, and there is a door across
        name("flashlights");
        // Mess: one table for everybody
        messTable(2, a, -15.6, 2.9, -12.6);
        for (int i = 0; i < 4; i++) {
            double z = -15.2 + i * 0.75;
            if (i != 2) chair(house, 1.625, a, z, 1, i);
            chair(house, 3.325, a, z, -1, 3 - i);
        }
        // Dinner nobody finished, and mugs
        house.box(Mat.CAP, Mat.FISH, 2.2, a + 0.986, -14.4, 2.6, a + 1.04, -14);
        for (double[] at : new double[][] {{2.68, -13.85}, {2.2, -12.95}, {2.62, -15.1}}) house.cylinder(Mat.METAL, Mat.BLACK, p(at[0], a + 0.986, at[1]), p(at[0], a + 1.09, at[1]), 0.045, 8, false);
        // One chair is gone: a crate with a blanket on it does the job
        block(house, Mat.WOOD, Mat.WOOD, 1.42, a, -13.91, 1.84, a + 0.44, -13.49);
        house.box(Mat.BLANKET, Mat.BLANKET, 1.45, a + 0.44, -13.88, 1.81, a + 0.5, -13.52);
        // Galley
        block(house, Mat.TIMBER, Mat.METAL, -4.1, a, -15.9, -3.4, a + 0.95, -12.6);
        name("stove");
        for (double z : new double[] {-14.4, -13.5}) front(Mat.COUNTER, -4.1, a, z, -3.4, a + 0.95, z + 0.9, 1);
        front(Mat.STOVE, -4.1, a, -15.4, -3.4, a + 0.95, -14.4, 1);
        house.box(Mat.BLACK, Mat.STOVE_TOP, -4.05, a + 0.95, -15.35, -3.45, a + 1, -14.45);
        block(house, Mat.PAINT, Mat.PAINT, -4.1, a, -12.5, -3.3, a + 2, -11.7);
        front(Mat.FRIDGE, -4.1, a, -12.5, -3.3, a + 2, -11.7, 1);
        block(house, Mat.TIMBER, Mat.TIMBER, -3.3, a, -15.9, -1.2, a + 0.95, -15.4);
        for (double x : new double[] {-3.3, -2.25}) front(Mat.COUNTER, x, a, -15.9, x + 1.05, a + 0.95, -15.4, 2);
        block(house, Mat.BIN, Mat.WOOD, -1.7, a, -12.3, -0.9, a + 0.7, -11.4);
        // Stores: spares on the shelves against the aft wall
        for (double y : new double[] {0.4, 1.2, 1.95}) {
            block(house, Mat.TIMBER, Mat.TIMBER, 0.85, a + y - 0.1, -23.7, 4.1, a + y, -23.1);
            if (y < 1) for (double x = 0.95; x < 3.5; x += 1.05) house.box(Mat.BIN, Mat.WOOD, x, a + y, -23.65, x + 0.85, a + y + 0.5, -23.15);
        }
        for (int i = 0; i < 3; i++) house.cylinder(Mat.FILTER, Mat.CAP, new P(1.2 + i * 0.5, a + 1.2, -23.4), new P(1.2 + i * 0.5, a + 1.75, -23.4), 0.2, 8, false);
        solid(0.95, a + 1.2, -23.65, 2.45, a + 1.75, -23.12);
        name("cartridges");
        for (int i = 0; i < 3; i++) {
            double x = 2.65 + i * 0.5;
            house.box(Mat.FIRE, Mat.BLACK, x, a + 1.2, -23.6, x + 0.36, a + 1.65, -23.2);
            house.box(Mat.YELLOW, Mat.YELLOW, x + 0.1, a + 1.65, -23.5, x + 0.26, a + 1.75, -23.3);
        }
        solid(2.6, a + 1.2, -23.65, 4.05, a + 1.75, -23.12);
        name("oil");
        for (double z : new double[] {-22.9, -22}) locker(3.5, a, z, 4.1, z + 0.8, -1);
        for (double z = -20.8; z < -17.8; z += 0.8) locker(0.85, a, z, 1.3, z + 0.75, 1);
        buildToilet();
        stairs(house, TO_CABINS);
        // Outer stairs to the cabin deck
        for (int i = 0; i < 5; i++) step(hull, 4.3 - i * 0.6, a + 0.5 * (i + 1), -10.5, 4.9 - i * 0.6, -9.6);
        for (double z : new double[] {-10.42, -9.68}) hull.beam(Mat.YELLOW, new P(4.9, a + 0.2, z), new P(2.05, CABINS - 0.14, z), 0.12);
        hull.beam(Mat.YELLOW, new P(1.95, a, -9.65), new P(1.95, CABINS - 0.13, -9.65), 0.17);

        // Cabins
        a = CABINS;
        b = BRIDGE - PLATE;
        Opening[] side2 = windows(-22.4, -12.6, a + 1.05, a + 1.65, 0.7, 1.5);
        wall(false, 3.9, 1, -23, -12, a, b, side2);
        wall(false, -3.9, -1, -23, -12, a, b, side2);
        front = new Opening(-DOOR, DOOR, a, a + h, false);
        wall(true, -12, 1, -3.65, 3.65, a, b, with(front, windows(-3.5, 3.5, a + 1.05, a + 1.65, 0.7, 0.9)));
        wall(true, -23, -1, -3.65, 3.65, a, b);
        slab(-4.4, -23.5, 4.4, -11.5, BRIDGE, TO_BRIDGE);
        lining(house, Mat.CEILING, -3.65, -22.75, 3.65, -12.25, b - 0.03, false, TO_BRIDGE);
        lining(house, Mat.PLANK, -3.65, -22.75, 3.65, -12.25, a + 0.03, true, TO_CABINS);
        partition(house, Mat.PANEL, false, p, -22.75, -12.25, a, b, new Opening(-20.8, -19.8, a, a + h, false), new Opening(-19, -18, a, a + h, false));
        partition(house, Mat.PANEL, false, -p, -22.75, -12.25, a, b, new Opening(-22.3, -21.3, a, a + h, false), new Opening(-15.7, -14.7, a, a + h, false));
        partition(house, Mat.PANEL, true, -19.4, p + 0.1, 3.65, a, b);
        partition(house, Mat.PANEL, true, -17, -3.65, -p - 0.1, a, b);
        rafters(TO_BRIDGE, 3.65, b - 0.03, -22.3, -18.4, -15.3, -12.6);
        // Bunks three high would not fit; two do, barely
        bunks(1.5, -22.7, 3.6, -21.8);
        bunks(1, -13.2, 3.6, -12.3);
        bunks(-3.6, -16.85, -1.6, -15.95);
        bunks(-3.6, -13.2, -1.6, -12.3);
        locker(3, a, -20.5, 3.6, -19.6, -1);
        locker(-3.6, a, -15, -3, -14.2, 1);
        for (double z : new double[] {-21, -14.5}) for (double x : new double[] {-1.9, 0, 1.4}) lamp(house, x, b, z);
        guard(house, TO_CABINS);
        stairs(house, TO_BRIDGE);
        railing(hull, new P(-4.8, a, -10.6), new P(1.75, a, -10.6));
        railing(hull, new P(2.65, a, -10.6), new P(4.8, a, -10.6));
        for (int side = -1; side <= 1; side += 2) railing(hull, new P(side * 4.8, a, -24.4), new P(side * 4.8, a, -10.6));
        railing(hull, new P(-4.8, a, -24.4), new P(4.8, a, -24.4), Mat.ROPE);
        for (double x : new double[] {-3.2, 1}) hull.copy(ring, o -> p(o.x, -o.z, o.y), p(x, a + 0.55, -10.3));

        // Bridge: windows all around, a door to starboard
        a = BRIDGE;
        b = ROOF_TOP - PLATE;
        double sill = a + 1, lintel = a + 1.95;
        Opening[] around = windows(-17.7, -12.8, sill, lintel, 1.3, 0.3);
        wall(false, 3.4, 1, -18, -12.5, a, b, around);
        wall(false, -3.4, -1, -18, -12.5, a, b, with(new Opening(-16.9, -15.9, a, a + h, false), around));
        wall(true, -12.5, 1, -3.15, 3.15, a, b, windows(-3.1, 3.1, sill, lintel, 1.8, 0.25));
        wall(true, -18, -1, -3.15, 3.15, a, b, windows(-3.1, 3.1, sill, lintel, 1.8, 0.25));
        for (int side = -1; side <= 1; side += 2) {
            // Wings to look down the hull from, on struts
            double in = side * 4.4, far = side * 5.85, w0 = -17, w1 = -13.4;
            railing(hull, new P(side * 4.3, a, -23.4), new P(side * 4.3, a, w0));
            railing(hull, new P(side * 4.3, a, w1), new P(side * 4.3, a, side < 0 ? -10.6 : -11.6));
            hull.box(Mat.ROOF, Mat.STEEL, Mat.CAP, Math.min(in, far), a - PLATE, w0, Math.max(in, far), a, w1);
            solid(in, a - PLATE, w0, far, a, w1);
            railing(hull, new P(side * 4.4, a, w0 + 0.05), new P(side * 5.75, a, w0 + 0.05));
            railing(hull, new P(side * 4.4, a, w1 - 0.05), new P(side * 5.75, a, w1 - 0.05));
            railing(hull, new P(side * 5.75, a, w0 + 0.05), new P(side * 5.75, a, w1 - 0.05));
            for (double z : new double[] {w0 + 0.4, w1 - 0.4}) hull.beam(Mat.CAP, new P(side * 5.6, a - PLATE, z), new P(side * 3.9, a - 1.75, z), 0.13);
        }
        railing(hull, new P(-3.3, a, -11.6), new P(4.3, a, -11.6));
        // Stairs outside, along the front of the house: from the bridge down to the cabin deck
        for (int i = 0; i < 5; i++) {
            double x = -1.8 - i * 0.6, top = CABINS + 0.5 * (i + 1);
            step(hull, x, top, -11.5, x + 0.6, -10.68);
            solid(x, CABINS, -10.66, x + 0.6, top + 1.1, -10.54);   // the handrail
        }
        solid(-4.3, a, -10.66, -4.2, a + 1.1, -10.54);
        for (double z : new double[] {-11.42, -10.74}) hull.beam(Mat.YELLOW, new P(-1.2, CABINS + 0.2, z), new P(-4.05, a - 0.14, z), 0.12);
        hull.beam(Mat.YELLOW, new P(-4.2, CABINS, -10.76), new P(-4.2, a, -10.76), 0.13);
        for (double y : new double[] {0.55, 1.05}) {
            hull.beam(Mat.CAP, new P(-1.2, CABINS + 0.5 + y, -10.6), new P(-3.6, a + y, -10.6), 0.07);
            hull.beam(Mat.CAP, new P(-3.6, a + y, -10.6), new P(-4.3, a + y, -10.6), 0.07);
        }
        for (int i = 1; i < 5; i++) hull.beam(Mat.CAP, new P(-1.2 - i * 0.6, CABINS + 1, -10.6), new P(-1.2 - i * 0.6, CABINS + 0.5 * (i + 1) + 1.05, -10.6), 0.1);
        railing(hull, new P(-4.3, a, -23.4), new P(4.3, a, -23.4));
        hull.box(Mat.ROOF, Mat.ROOF, Mat.CAP, -3.8, b, -18.4, 3.8, ROOF_TOP, -12);
        solid(-3.8, b, -18.4, 3.8, ROOF_TOP, -12);
        lining(house, Mat.CEILING, -3.15, -17.75, 3.15, -12.75, b - 0.03, false, null);
        lining(house, Mat.STEEL, -3.15, -17.75, 3.15, -12.75, a + 0.03, true, TO_BRIDGE);
        guard(house, TO_BRIDGE);
        lamp(house, 0, b, -15.5);
        solids.add(new Solid(-0.5, a, -14.25, 0.5, a + 1.7, -13.6, "helm"));
        throttle(a);
        furnishBridge(a, b - 0.03);
        // Roof: radar mast, searchlights, horn, aerials
        double t = ROOF_TOP;
        hull.cylinder(Mat.CAP, Mat.CAP, new P(0, t, -15.5), new P(0, 16.5, -15.5), 0.16, 8, false);
        hull.beam(Mat.CAP, new P(-1.4, 15.7, -15.5), new P(1.4, 15.7, -15.5), 0.1);
        for (double x : new double[] {-1.4, 1.4}) hull.beam(Mat.BLACK, new P(x, 15.6, -15.5), new P(x, 18.6, -15.5), 0.05);
        for (double x : new double[] {-2.8, 2.8}) {
            hull.beam(Mat.METAL, new P(x, t, -12.7), new P(x, t + 0.4, -12.7), 0.12);
            hull.cylinder(Mat.BLACK, Mat.LAMP, new P(x, t + 0.6, -13), new P(x, t + 0.48, -12.4), 0.3, 8, false);
        }
        hull.cylinder(Mat.YELLOW, Mat.BLACK, new P(1, t + 0.3, -13.2), new P(1, t + 0.3, -12.3), 0.16, 8, false);
        // Funnel and life rafts
        hull.cylinder(Mat.FUNNEL, Mat.BLACK, new P(0, a, -20.6), new P(0, 16, -21.1), 1.1, 12, false);
        hull.cylinder(Mat.BLACK, Mat.BLACK, new P(0, 16, -21.1), new P(0, 16.5, -21.15), 1.18, 12, false);
        solid(-1, a, -21.9, 1, 16.3, -19.6);
        for (double y : new double[] {0.03, 1.7, 3.4}) hull.cylinder(Mat.RUST, Mat.RUST, p(0, a + y, -20.6 - y * 0.1), p(0, a + y + 0.12, -20.6 - (y + 0.12) * 0.1), 1.18, 12, false);
        for (double x : new double[] {-0.45, 0.45}) {   // exhausts of both engines, out of the top
            hull.cylinder(Mat.RUST, Mat.BLACK, p(x, 16.3, -21.1), p(x, 17.1, -21.3), 0.24, 8, false);
        }
        for (double x : new double[] {-0.2, 0.2}) hull.beam(Mat.CAP, p(x, a, -19.42), p(x, 16.2, -19.93), 0.06);
        for (double y = 0.35; y < 5; y += 0.4) hull.beam(Mat.CAP, p(-0.2, a + y, -19.42 - y * 0.1), p(0.2, a + y, -19.42 - y * 0.1), 0.05);
        // Mushroom vents, and a gutter with its pipe down the back of the house
        for (double x : new double[] {-1.9, 1.9}) {
            hull.cylinder(Mat.CAP, Mat.CAP, p(x, a, -22.7), p(x, a + 0.5, -22.7), 0.16, 8, false);
            hull.cylinder(Mat.CAP, Mat.RUST, p(x, a + 0.5, -22.7), p(x, a + 0.66, -22.7), 0.32, 8, false);
            solid(x - 0.25, a, -22.95, x + 0.25, a + 0.66, -22.45);
        }
        for (double x : new double[] {-3.75, 3.75}) {
            hull.beam(Mat.RUST, p(x, DECK, -24.08), p(x, CABINS - PLATE, -24.08), 0.13);
            for (double y : new double[] {0.5, 1.7}) hull.box(Mat.METAL, Mat.METAL, x - 0.11, DECK + y, -24.17, x + 0.11, DECK + y + 0.07, -23.99);
        }
        // Lamps over the doors
        for (double[] l : new double[][] {{DECK, -11, 1}, {DECK, -24, -1}, {CABINS, -12, 1}}) {
            hull.box(Mat.METAL, Mat.METAL, -0.17, l[0] + 2.12, Math.min(l[1], l[1] + l[2] * 0.06), 0.17, l[0] + 2.2, Math.max(l[1], l[1] + l[2] * 0.24));
            hull.box(Mat.LAMP, Mat.LAMP, -0.12, l[0] + 2.05, Math.min(l[1] + l[2] * 0.06, l[1] + l[2] * 0.2), 0.12, l[0] + 2.12, Math.max(l[1] + l[2] * 0.06, l[1] + l[2] * 0.2));
        }
        for (int side = -1; side <= 1; side += 2) {
            hull.cylinder(Mat.RAFT, Mat.RAFT, new P(side * 2.9, a + 0.5, -21.8), new P(side * 2.9, a + 0.5, -20), 0.45, 10, false);
            solid(side * 2.45, a, -21.8, side * 3.35, a + 0.95, -20);
        }
        onto = below;
    }

    /** Desk under the front windows with its instruments, the compass, the captain's chair to starboard and the chart table aft. */
    private void furnishBridge(double a, double top) {
        P aft = p(0, 0, -1), up = p(0, 0.894, -0.447);
        // Desk: doors below, a sloping face to read from the wheel, a shelf along the windows
        solid(-3.15, a, -13.48, 3.15, a + 0.98, -12.75);
        house.box(Mat.BLACK, Mat.BLACK, -3.15, a + 0.03, -13.38, 3.15, a + 0.12, -12.75);
        house.face(Mat.METAL, p(3.15, a + 0.12, -13.46), p(-3.15, a + 0.12, -13.46), p(-3.15, a + 0.7, -13.46), p(3.15, a + 0.7, -13.46));
        house.face(Mat.METAL, p(-3.15, a + 0.12, -13.46), p(3.15, a + 0.12, -13.46), p(3.15, a + 0.12, -13.38), p(-3.15, a + 0.12, -13.38));
        for (double x : new double[] {-2.45, -1.35, 1.35, 2.45}) {
            house.box(Mat.CONSOLE, Mat.CONSOLE, x - 0.51, a + 0.16, -13.485, x + 0.51, a + 0.66, -13.46);
            house.bar(Mat.BRASS, 0.012, 5, false, p(x + 0.3, a + 0.5, -13.485), p(x + 0.3, a + 0.5, -13.52), p(x + 0.12, a + 0.5, -13.52), p(x + 0.12, a + 0.5, -13.485));
        }
        house.box(Mat.CONSOLE, Mat.CONSOLE, -0.6, a + 0.16, -13.48, 0.6, a + 0.66, -13.46);
        house.box(Mat.HELM, Mat.HELM, -3.15, a + 0.69, -13.53, 3.15, a + 0.745, -13.45);
        house.face(Mat.PAINT, p(3.15, a + 0.74, -13.5), p(-3.15, a + 0.74, -13.5), p(-3.15, a + 1, -12.98), p(3.15, a + 1, -12.98));
        house.box(Mat.HELM, Mat.HELM, -3.15, a + 0.96, -12.99, 3.15, a + 1.02, -12.75);
        // Instruments: turns of both engines, pressure, rudder
        for (double x : new double[] {0.42, 0.78}) dial(Mat.METER, slope(a, x, 0.5), up, 0.15);
        for (double x : new double[] {2.25, 2.55, 2.85}) dial(Mat.METER, slope(a, x, 0.6), up, 0.115);
        dial(Mat.METER, slope(a, -0.45, 0.5), up, 0.15);
        P[] q = {slope(a, -2.3, 0.12), slope(a, -3, 0.12), slope(a, -3, 0.88), slope(a, -2.3, 0.88)};
        for (int i = 0; i < 4; i++) q[i] = q[i].add(up.mul(0.012));
        house.fit(Mat.DIALS, q[0], q[1], q[2], q[3]);
        for (double x = 2.2; x < 2.95; x += 0.14) knob(slope(a, x, 0.17), up, ((int) (x * 50)) % 3 == 0 ? Mat.RED : Mat.PILLOW);
        for (double x : new double[] {0.36, 0.6, 0.84}) knob(slope(a, x, 0.12), up, Mat.BRASS);
        house.lathe(Mat.BRASS, Mat.BRASS, p(-0.85, a + 1.02, -12.87), 10, new double[] {0, 0.095}, new double[] {0.03, 0.095}, new double[] {0.05, 0.075});   // foot of the alarm
        // Where other ships have their screens: a sheet of the chart, held down by brass, and the log
        P[] sheet = {slope(a, 2.05, 0.1), slope(a, 1.2, 0.14), slope(a, 1.24, 0.9), slope(a, 2.08, 0.86)};
        for (int i = 0; i < 4; i++) sheet[i] = sheet[i].add(up.mul(0.008));
        house.fit(Mat.CHART, sheet[0], sheet[1], sheet[2], sheet[3]);
        for (double x : new double[] {1.32, 1.98}) knob(slope(a, x, 0.8), up, Mat.BRASS);
        Mesh log = new Mesh();
        log.box(Mat.HELM, Mat.HELM, -0.3, 0, -0.2, 0.3, 0.03, 0.2);
        for (int side = -1; side <= 1; side += 2) log.box(Mat.PILLOW, Mat.PILLOW, Math.min(side * 0.012, side * 0.27), 0.03, -0.18, Math.max(side * 0.012, side * 0.27), 0.055, 0.18);
        log.beam(Mat.RED, p(0, 0.05, -0.23), p(0, 0.05, 0.1), 0.012);
        house.copy(log, o -> p(o.x, o.y * 0.894 + o.z * 0.447, o.z * 0.894 - o.y * 0.447), slope(a, -1.65, 0.5).add(up.mul(0.004)));
        house.cylinder(Mat.PORCELAIN, Mat.BURNT, p(-2.7, a + 1.02, -12.87), p(-2.7, a + 1.12, -12.87), 0.045, 8, false);
        house.box(Mat.BLUE, Mat.BLUE, 0.35, a + 1.02, -12.97, 0.65, a + 1.05, -12.78);

        // Column of the wheel, with the compass on top and an iron ball to each side of it
        house.lathe(Mat.HELM, Mat.HELM, p(0, a + 0.03, -13.93), 12, new double[] {0, 0.25}, new double[] {0.07, 0.25}, new double[] {0.12, 0.17}, new double[] {0.35, 0.12}, new double[] {0.68, 0.12}, new double[] {0.9, 0.17}, new double[] {1.12, 0.19}, new double[] {1.17, 0.19});
        house.lathe(Mat.BRASS, Mat.BRASS, p(0, a + 0.1, -13.93), 12, new double[] {0, 0.255}, new double[] {0.025, 0.255});
        house.cylinder(Mat.BRASS, Mat.BRASS, p(0, a + 1.05, -14.24), p(0, a + 1.05, -13.9), 0.06, 8, false);
        double lean = Math.toRadians(CARD_TILT), c = Math.cos(lean), s = Math.sin(lean);
        Mesh bowl = new Mesh();
        bowl.lathe(Mat.BRASS, Mat.BLACK, p(0, -0.2, 0), 14, new double[] {0, 0.1}, new double[] {0.1, 0.18}, new double[] {0.19, 0.2});
        List<P> rim = new ArrayList<>();
        for (int i = 0; i < 14; i++) rim.add(p(Math.cos(i * Math.PI / 7) * 0.195, 0.005, Math.sin(i * Math.PI / 7) * 0.195));
        bowl.tube(Mat.BRASS, null, new double[] {0.018}, 5, true, 2, 0.1, rim);
        house.copy(bowl, o -> p(o.x, o.y * c - o.z * s, o.y * s + o.z * c), CARD_AT);
        house.bar(Mat.BRASS, 0.018, 5, false, p(-0.32, a + 1.22, -13.93), p(0.32, a + 1.22, -13.93));
        for (int side = -1; side <= 1; side += 2) ball(house, side < 0 ? Mat.ENGINE : Mat.RED, p(side * 0.32, a + 1.24, -13.93), 0.085, 6, 10);
        card.cylinder(Mat.BLACK, Mat.CARD, p(0, 0, 0), p(0, 0.012, 0), 0.175, 14, true);

        // Overhead: radio with its microphone, rail to hold on to, clock and barometer
        house.box(Mat.BLACK, Mat.BLACK, 0.3, a + 1.98, -13.6, 0.86, a + 2.2, -13.3);
        house.fit(Mat.RADIO, p(0.85, a + 1.99, -13.605), p(0.31, a + 1.99, -13.605), p(0.31, a + 2.19, -13.605), p(0.85, a + 2.19, -13.605));
        for (double x : new double[] {0.27, 0.89}) house.box(Mat.METAL, Mat.METAL, x - 0.02, a + 2.04, -13.5, x + 0.02, top, -13.4);
        house.box(Mat.BLACK, Mat.BLACK, 0.92, a + 1.93, -13.52, 0.98, a + 2.07, -13.44);
        List<P> cord = new ArrayList<>();
        for (int i = 0; i <= 30; i++) cord.add(p(0.95 - i * 0.012 + Math.cos(i * 1.6) * 0.012, a + 1.93 - Math.sin(i * Math.PI / 30) * 0.16, -13.48 + Math.sin(i * 1.6) * 0.012));
        house.tube(Mat.BLACK, null, new double[] {0.007}, 4, false, 2, 0.05, cord);
        house.bar(Mat.BRASS, 0.018, 6, false, p(-2.6, top, -14.5), p(-2.6, a + 2.14, -14.5), p(1.6, a + 2.14, -14.5), p(1.6, top, -14.5));
        house.bar(Mat.BRASS, 0.014, 5, false, p(-0.5, top, -14.5), p(-0.5, a + 2.14, -14.5));
        dial(Mat.CLOCK, p(-0.35, a + 2.1, -12.76), aft, 0.13);
        dial(Mat.METER, p(-0.72, a + 2.1, -12.76), aft, 0.1);

        // The captain's chair, looking ahead: built facing port, then turned
        Mesh chair = new Mesh();
        chair.lathe(Mat.METAL, Mat.METAL, p(0, 0.03, 0), 10, new double[] {0, 0.22}, new double[] {0.04, 0.21}, new double[] {0.08, 0.07}, new double[] {0.52, 0.07}, new double[] {0.57, 0.17}, new double[] {0.6, 0.17});
        List<P> foot = new ArrayList<>();
        for (int i = 0; i < 12; i++) foot.add(p(Math.cos(i * Math.PI / 6) * 0.23, 0.27, Math.sin(i * Math.PI / 6) * 0.23));
        chair.tube(Mat.BRASS, null, new double[] {0.016}, 5, true, 2, 0.1, foot);
        for (int i = 0; i < 3; i++) chair.beam(Mat.METAL, p(0, 0.27, 0), foot.get(i * 4), 0.025);
        chair.box(Mat.BLACK, Mat.BLACK, -0.26, 0.63, -0.25, 0.26, 0.67, 0.25);
        pad(chair, -0.27, 0.67, -0.26, 0.27, 0.77, 0.26, 0, 0);
        for (int side = -1; side <= 1; side += 2) {
            chair.beam(Mat.METAL, p(-0.3, 0.65, side * 0.16), p(-0.3, 1.25, side * 0.16), 0.045);
            chair.beam(Mat.METAL, p(0.08, 0.65, side * 0.3), p(0.08, 0.93, side * 0.3), 0.035);
            chair.beam(Mat.METAL, p(-0.24, 0.65, side * 0.3), p(-0.24, 0.93, side * 0.3), 0.035);
            chair.beam(Mat.METAL, p(-0.08, 0.65, side * 0.24), p(-0.08, 0.65, side * 0.31), 0.04);
            chair.box(Mat.HELM, Mat.HELM, -0.29, 0.93, side * 0.3 - 0.045, 0.2, 0.97, side * 0.3 + 0.045);
        }
        pad(chair, -0.29, 0.84, -0.24, -0.2, 1.34, 0.24, 1, 2);
        house.copy(chair, o -> p(-o.z, o.y, o.x), p(-2.35, a, -14.62));
        solid(-2.66, a, -14.9, -2.04, a + 0.77, -14.34);

        // Chart table: a chest of wide drawers, with a rim to keep things on it
        double t = a + 0.95;
        solid(-1.6, a, -17.7, 1.2, t, -16.97);
        name(ShipEntity.CHART);
        house.box(Mat.BLACK, Mat.BLACK, -1.52, a + 0.03, -17.7, 1.12, a + 0.1, -17.06);
        house.box(Mat.HELM, Mat.HELM, -1.57, a + 0.1, -17.72, 1.17, a + 0.9, -17);
        house.box(Mat.HELM, Mat.HELM, -1.6, a + 0.9, -17.74, 1.2, t, -16.96);
        for (double z : new double[] {-17.72, -17}) house.box(Mat.BEAM, Mat.BEAM, -1.6, t, z, 1.2, t + 0.035, z + 0.035);
        for (double x : new double[] {-1.6, 1.165}) house.box(Mat.BEAM, Mat.BEAM, x, t, -17.685, x + 0.035, t + 0.035, -17);
        for (int i = 0; i < 2; i++) for (int k = 0; k < 4; k++) {
            double x = -1.53 + i * 1.34, y = a + 0.13 + k * 0.19;
            house.box(Mat.BEAM, Mat.BEAM, x, y, -17, x + 1.32, y + 0.17, -16.98 + (i + k * 2 == 5 ? 0.12 : 0));   // one does not shut any more
            for (double h : new double[] {0.3, 1.02}) {
                double z = -16.98 + (i + k * 2 == 5 ? 0.12 : 0);
                house.bar(Mat.BRASS, 0.011, 5, false, p(x + h - 0.07, y + 0.09, z), p(x + h - 0.07, y + 0.07, z + 0.03), p(x + h + 0.07, y + 0.07, z + 0.03), p(x + h + 0.07, y + 0.09, z));
            }
        }
        house.fit(Mat.MAP, p(0.12, t + 0.005, -17.12), p(1.02, t + 0.005, -17.05), p(1.07, t + 0.005, -17.6), p(0.17, t + 0.005, -17.66));
        house.fit(Mat.CHART, p(-1.05, t + 0.01, -17.05), p(0.28, t + 0.01, -17.08), p(0.27, t + 0.01, -17.65), p(-1.06, t + 0.01, -17.62));
        house.cylinder(Mat.SHEET, Mat.SHEET, p(-1.08, t + 0.035, -17.62), p(-1.07, t + 0.035, -17.05), 0.028, 7, false);
        house.beam(Mat.BRASS, p(-0.42, t + 0.03, -17.26), p(-0.26, t + 0.03, -17.42), 0.014);
        house.beam(Mat.BRASS, p(-0.42, t + 0.03, -17.26), p(-0.2, t + 0.03, -17.32), 0.014);
        house.beam(Mat.HELM, p(-0.95, t + 0.025, -17.2), p(-0.45, t + 0.025, -17.5), 0.03);
        house.box(Mat.RED, Mat.RED, 0.72, t + 0.006, -17.3, 0.98, t + 0.05, -17.1);
        house.cylinder(Mat.PORCELAIN, Mat.BURNT, p(-1.35, t, -17.15), p(-1.35, t + 0.1, -17.15), 0.045, 8, false);
        house.cylinder(Mat.BRASS, Mat.BRASS, p(-1.4, t, -17.58), p(-1.4, t + 0.03, -17.58), 0.08, 10, false);
        house.bar(Mat.BRASS, 0.013, 5, false, p(-1.4, t + 0.02, -17.58), p(-1.4, t + 0.34, -17.58), p(-1.33, t + 0.43, -17.55), p(-1.18, t + 0.44, -17.48), p(-1.12, t + 0.38, -17.45));
        house.lathe(Mat.ENGINE, Mat.ENGINE, p(-1.12, t + 0.26, -17.45), 10, new double[] {0, 0.11}, new double[] {0.09, 0.05}, new double[] {0.13, 0.04});
        house.cylinder(Mat.LENS, Mat.LENS, p(-1.12, t + 0.245, -17.45), p(-1.12, t + 0.262, -17.45), 0.085, 8, false);
        // Rolled charts beside it
        solid(1.3, a, -17.65, 1.62, a + 0.45, -17.33);
        house.lathe(Mat.RUST, Mat.BLACK, p(1.46, a + 0.03, -17.49), 10, new double[] {0, 0.13}, new double[] {0.42, 0.155});
        double[][] rolls = {{-0.05, 0.03, 0.92, -0.07}, {0.05, 0.05, 1.02, 0.05}, {0.02, -0.06, 0.8, 0.09}, {-0.06, -0.05, 0.86, -0.04}};
        for (double[] r : rolls) house.cylinder(Mat.SHEET, Mat.PILLOW, p(1.46 + r[0], a + 0.1, -17.49 + r[1]), p(1.46 + r[0] + r[3], a + r[2], -17.49 + r[1]), 0.035, 7, false);

        // Signal flags in their pigeonholes, in the corner aft
        solid(-3.15, a, -17.75, -1.74, a + 1, -17.36);
        house.box(Mat.BLACK, Mat.BLACK, -3.15, a + 0.03, -17.75, -1.74, a + 0.96, -17.66);
        for (int i = 0; i <= 5; i++) house.box(Mat.HELM, Mat.HELM, -3.15 + i * 0.274, a + 0.03, -17.66, -3.11 + i * 0.274, a + 0.97, -17.37);
        for (int k = 0; k <= 4; k++) house.box(Mat.HELM, Mat.HELM, -3.15, a + 0.03 + k * 0.234, -17.66, -1.74, a + 0.065 + k * 0.234, k == 4 ? -17.35 : -17.375);
        Mat[] flags = {Mat.RED, Mat.BLUE, Mat.OILSKIN, Mat.PILLOW, Mat.BUOY};
        for (int i = 0; i < 5; i++) for (int k = 0; k < 4; k++) {
            if ((i * 7 + k * 3) % 6 == 1) continue;
            double x = -2.993 + i * 0.274, y = a + 0.16 + k * 0.234;
            Mat m = flags[(i * 3 + k * 2) % 5];
            house.cylinder(m, m, p(x, y - 0.005, -17.64), p(x, y - 0.005, -17.4 - (i + k) % 3 * 0.03), 0.083, 8, false);
        }

        // By the door: an oilskin with its hat, and a fire extinguisher
        double w = -3.15, z = -15.3;
        house.beam(Mat.BRASS, p(w, a + 1.72, z), p(w + 0.13, a + 1.72, z), 0.03);
        taper(house, Mat.OILSKIN, w + 0.01, a + 0.62, z - 0.27, w + 0.17, z + 0.27, w + 0.02, a + 1.5, z - 0.17, w + 0.15, z + 0.17);
        taper(house, Mat.OILSKIN, w + 0.02, a + 1.5, z - 0.17, w + 0.15, z + 0.17, w + 0.03, a + 1.62, z - 0.06, w + 0.11, z + 0.06);
        for (int side = -1; side <= 1; side += 2) house.beam(Mat.OILSKIN, p(w + 0.1, a + 1.5, z + side * 0.16), p(w + 0.13, a + 0.85, z + side * 0.27), 0.12);
        house.lathe(Mat.OILSKIN, Mat.OILSKIN, p(w + 0.15, a + 1.68, z), 10, new double[] {0, 0.16}, new double[] {0.02, 0.16}, new double[] {0.05, 0.1}, new double[] {0.15, 0.07});
        extinguisher.lathe(Mat.RED, Mat.RED, p(0, 0, 0), 10, new double[] {0, 0.085}, new double[] {0.4, 0.085}, new double[] {0.47, 0.035}, new double[] {0.52, 0.035});
        extinguisher.bar(Mat.BLACK, 0.013, 5, false, p(0, 0.51, 0), p(0.1, 0.53, 0), p(0.12, 0.35, 0.02), p(0.1, 0.15, 0.02));
        hook(house, 0, -3.15, -1);

        // The switch for all the lights: a red lever on a box
        solids.add(new Solid(w, a + 1.12, -14.62, w + 0.2, a + 1.62, -14.22, "lights"));
        house.box(Mat.METAL, Mat.METAL, w, a + 1.12, -14.62, w + 0.1, a + 1.62, -14.22);
        house.box(Mat.HAZARD, Mat.HAZARD, w + 0.1, a + 1.15, -14.59, w + 0.108, a + 1.59, -14.25);
        house.box(Mat.BLACK, Mat.BLACK, w + 0.108, a + 1.24, -14.47, w + 0.13, a + 1.5, -14.37);
        house.beam(Mat.METAL, p(w + 0.12, a + 1.36, -14.42), p(w + 0.22, a + 1.47, -14.42), 0.03);
        house.beam(Mat.RED, p(w + 0.2, a + 1.45, -14.42), p(w + 0.27, a + 1.525, -14.42), 0.055);
        house.bar(Mat.BLACK, 0.014, 5, false, p(w + 0.05, a + 1.62, -14.42), p(w + 0.05, a + 2.3, -14.42));
    }

    /** A point on the sloping face of the desk: 0 at its near edge, 1 at the windows. */
    private static P slope(double a, double x, double t) {
        return p(x, a + 0.74 + 0.26 * t, -13.5 + 0.52 * t);
    }

    /** A round instrument in a brass rim, that looks this way. */
    private void dial(Mat face, P at, P out, double r) {
        house.cylinder(Mat.BRASS, Mat.BRASS, at, at.add(out.mul(0.03)), r, 14, false);
        house.cylinder(Mat.BLACK, face, at.add(out.mul(0.028)), at.add(out.mul(0.036)), r * 0.86, 14, true);
    }

    private void knob(P at, P out, Mat m) {
        house.cylinder(Mat.BLACK, m, at, at.add(out.mul(0.03)), 0.025, 7, false);
    }

    /** A box whose top is of another size than its foot. */
    private static void taper(Mesh mesh, Mat m, double x0, double y0, double z0, double x1, double z1, double u0, double y1, double w0, double u1, double w1) {
        P[] a = {p(x0, y0, z0), p(x1, y0, z0), p(x1, y0, z1), p(x0, y0, z1)}, b = {p(u0, y1, w0), p(u1, y1, w0), p(u1, y1, w1), p(u0, y1, w1)};
        P inside = a[0].to(b[2], 0.5);
        for (int i = 0; i < 4; i++) facing(mesh, m, inside, a[i], a[(i + 1) % 4], b[(i + 1) % 4], b[i]);
        facing(mesh, m, inside, a[0], a[1], a[2], a[3]);
        facing(mesh, m, inside, b[0], b[1], b[2], b[3]);
    }

    /** Angle of the engine lever at a notch, in degrees from upright towards the bow. */
    public static float leverAngle(float notch) {
        return notch * 24 - 12;
    }

    /** Stand of the engine lever, beside the wheel: a round head with a mark for every notch, astern to full ahead. */
    private void throttle(double a) {
        P at = LEVER_AT;
        solids.add(new Solid(at.x - 0.21, a, at.z - 0.3, at.x + 0.21, a + 1.45, at.z + 0.3, "throttle"));
        house.box(Mat.CAP, Mat.CAP, at.x - 0.2, a, at.z - 0.24, at.x + 0.2, a + 0.07, at.z + 0.24);
        house.lathe(Mat.BRASS, Mat.BRASS, p(at.x, a + 0.07, at.z), 10, new double[] {0, 0.15}, new double[] {0.05, 0.14}, new double[] {0.12, 0.075}, new double[] {0.6, 0.065}, new double[] {0.72, 0.12}, new double[] {0.8, 0.12});
        for (int side = -1; side <= 1; side += 2) house.cylinder(Mat.BRASS, Mat.BLACK, p(at.x + side * 0.045, at.y, at.z), p(at.x + side * 0.15, at.y, at.z), 0.25, 14, false);
        Mat[] marks = {Mat.RED, Mat.PILLOW, Mat.YELLOW, Mat.YELLOW, Mat.HAZARD};
        for (int i = 0; i < marks.length; i++) {
            double turn = Math.toRadians(leverAngle(i - 1)), up = Math.cos(turn), fore = Math.sin(turn);
            for (int side = -1; side <= 1; side += 2) {
                double x = at.x + side * 0.1;
                house.beam(marks[i], p(x, at.y + up * 0.235, at.z + fore * 0.235), p(x, at.y + up * 0.285, at.z + fore * 0.285), i == 1 ? 0.075 : 0.05);
            }
        }
    }

    /** Beams under a ceiling of the house. */
    private void rafters(Stairs hole, double half, double top, double... at) {
        for (double z : at) for (double[] s : spans(-half, half, z, List.of(Hole.of(hole)))) house.box(Mat.BEAM, Mat.BEAM, s[0], top - 0.09, z - 0.07, s[1], top, z + 0.07);
    }

    /** One for the whole crew, behind the stairs. The door moves, see door. */
    private void buildToilet() {
        double a = DECK, x = BOWL.x, z = BOWL.z;
        partition(house, Mat.PANEL, true, HEAD_WALL + 0.1, -4.15, -0.8, a, CABINS - PLATE);
        lining(house, Mat.TILES, -4.15, -23.75, -0.8, HEAD_WALL, a + 0.045, true, null);
        // Foot, bowl, water, seat, tank
        house.cylinder(Mat.PORCELAIN, Mat.PORCELAIN, p(x, a + 0.04, z), p(x, a + 0.2, z), 0.17, 10, false);
        house.cylinder(Mat.PORCELAIN, Mat.WATER, p(x, a + 0.2, z), p(x, a + 0.43, z), 0.25, 10, false);
        for (int i = 0; i < 8; i++) {
            double t = i * Math.PI / 4, u = (i + 1) * Math.PI / 4;
            house.beam(Mat.BLACK, p(x + Math.cos(t) * 0.22, a + 0.45, z + Math.sin(t) * 0.22), p(x + Math.cos(u) * 0.22, a + 0.45, z + Math.sin(u) * 0.22), i % 2 == 0 ? 0.07 : 0.08);
        }
        house.box(Mat.PORCELAIN, Mat.PORCELAIN, x - 0.25, a + 0.45, z - 0.53, x + 0.25, a + 0.9, z - 0.31);
        house.beam(Mat.METAL, p(x + 0.27, a + 0.8, z - 0.42), p(x + 0.27, a + 0.8, z - 0.24), 0.04);
        solid(x - 0.27, a, z - 0.54, x + 0.27, a + 0.9, z + 0.26);
        name("toilet");
        onto = house;
        pipe(Mat.COPPER, 0.05, p(x - 0.4, a + 0.05, -23.68), p(x - 0.4, CABINS - PLATE - 0.05, -23.68));
        // Basin under the window, and paper
        block(house, Mat.PAINT, Mat.PORCELAIN, -4.1, a, -23.05, -3.65, a + 0.85, -22.45);
        house.box(Mat.BLACK, Mat.WATER, -4, a + 0.85, -22.95, -3.75, a + 0.865, -22.55);
        house.cylinder(Mat.SHEET, Mat.SHEET, p(-1.75, a + 0.8, -23.66), p(-1.6, a + 0.8, -23.66), 0.07, 8, false);
        lamp(house, -2.4, CABINS - PLATE, -22.5);
        sideSign(Mat.WC, -0.585, a + 1.1, -21.3, 0.7, 0.7, 1);
    }

    /** Table with a raised rim, so that the plates stay on it in a swell. */
    private void messTable(double x0, double a, double z0, double x1, double z1) {
        double mid = (x0 + x1) / 2;
        solid(x0, a + 0.85, z0, x1, a + 1, z1);
        house.box(Mat.TIMBER, Mat.TIMBER, x0 + 0.03, a + 0.93, z0 + 0.03, x1 - 0.03, a + 0.985, z1 - 0.03);
        for (double x : new double[] {x0, x1 - 0.05}) house.box(Mat.BEAM, Mat.BEAM, x, a + 0.9, z0, x + 0.05, a + 1.02, z1);
        for (double z : new double[] {z0, z1 - 0.05}) house.box(Mat.BEAM, Mat.BEAM, x0 + 0.05, a + 0.9, z, x1 - 0.05, a + 1.02, z + 0.05);
        for (double x : new double[] {x0 + 0.14, x1 - 0.19}) house.box(Mat.BEAM, Mat.BEAM, x, a + 0.82, z0 + 0.14, x + 0.05, a + 0.93, z1 - 0.14);
        // Two trestles bolted to the floor, a plank between them
        for (double z : new double[] {z0 + 0.45, z1 - 0.45}) {
            house.box(Mat.BEAM, Mat.BEAM, x0 + 0.19, a + 0.83, z - 0.05, x1 - 0.19, a + 0.93, z + 0.05);
            house.box(Mat.BEAM, Mat.BEAM, x0 + 0.15, a + 0.03, z - 0.06, x1 - 0.15, a + 0.11, z + 0.06);
            for (int side = -1; side <= 1; side += 2) {
                house.beam(Mat.BEAM, p(mid + side * 0.24, a + 0.1, z), p(mid + side * 0.12, a + 0.84, z), 0.075);
            }
        }
        house.box(Mat.BEAM, Mat.BEAM, mid - 0.06, a + 0.34, z0 + 0.45, mid + 0.06, a + 0.39, z1 - 0.45);
    }

    /** Steel chair with a padded seat and back, its feet welded to the floor. Facing 1 looks to port. */
    private void chair(Mesh mesh, double x, double y, double z, int facing, int look) {
        solid(x - 0.225, y, z - 0.21, x + 0.225, y + 0.5, z + 0.21);
        double back = x - facing * 0.17, front = x + facing * 0.17, top = x - facing * 0.2;
        for (int side = -1; side <= 1; side += 2) {
            double w = z + side * 0.205;
            mesh.beam(Mat.METAL, p(front, y + 0.03, w), p(front, y + 0.42, w), 0.04);
            mesh.beam(Mat.METAL, p(back, y + 0.03, w), p(back, y + 0.53, w), 0.04);
            mesh.beam(Mat.METAL, p(back, y + 0.52, w), p(top, y + 0.95, w), 0.04);
            mesh.beam(Mat.METAL, p(back, y + 0.16, w), p(front, y + 0.16, w), 0.028);
            for (double foot : new double[] {back, front}) mesh.box(Mat.RUST, Mat.RUST, foot - 0.045, y + 0.02, w - 0.045, foot + 0.045, y + 0.045, w + 0.045);
        }
        mesh.beam(Mat.METAL, p(front, y + 0.24, z - 0.2), p(front, y + 0.24, z + 0.2), 0.028);
        mesh.box(Mat.METAL, Mat.METAL, x - 0.2, y + 0.4, z - 0.195, x + 0.2, y + 0.43, z + 0.195);
        pad(mesh, x - 0.205, y + 0.43, z - 0.21, x + 0.205, y + 0.5, z + 0.21, 0, look);
        double b0 = x - facing * 0.195, b1 = x - facing * 0.135;
        if (look == 3) {   // the back pad is lost, two slats took its place
            for (double h : new double[] {0.66, 0.82}) mesh.box(Mat.BEAM, Mat.BEAM, Math.min(b0, b1), y + h, z - 0.21, Math.max(b0, b1), y + h + 0.09, z + 0.21);
        } else pad(mesh, Math.min(b0, b1), y + 0.64, z - 0.175, Math.max(b0, b1), y + 0.93, z + 0.175, facing, look + 1);
    }

    /** Long seat against a wall: timber frame, one pad per person. */
    private void bench(Mesh mesh, double x0, double y, double z0, double x1, double z1) {
        solid(x0, y, z0, x1, y + 0.5, z1);
        for (double z : new double[] {z0 + 0.06, (z0 + z1) / 2, z1 - 0.06}) for (double x : new double[] {x0 + 0.06, x1 - 0.06}) mesh.box(Mat.BEAM, Mat.BEAM, x - 0.04, y + 0.02, z - 0.04, x + 0.04, y + 0.34, z + 0.04);
        mesh.box(Mat.BEAM, Mat.BEAM, x0, y + 0.34, z0, x1, y + 0.43, z1);
        mesh.box(Mat.BEAM, Mat.BEAM, x0 + 0.1, y + 0.12, z0 + 0.03, x1 - 0.1, y + 0.15, z1 - 0.03);
        int n = (int) Math.round((z1 - z0) / 0.55);
        double wide = (z1 - z0) / n;
        for (int i = 0; i < n; i++) pad(mesh, x0 + 0.02, y + 0.43, z0 + i * wide + 0.015, x1 - 0.02, y + 0.5, z0 + (i + 1) * wide - 0.015, 0, i * 2 + 1);
    }

    /** Vinyl cushion. Each quarter of the tile is one whole cover; it goes on top, or on both sides of a chair back. */
    private static void pad(Mesh mesh, double x0, double y0, double z0, double x1, double y1, double z1, int facing, int look) {
        P a = p(x0, y0, z0), b = p(x1, y0, z0), c = p(x1, y0, z1), d = p(x0, y0, z1), e = p(x0, y1, z0), f = p(x1, y1, z0), g = p(x1, y1, z1), h = p(x0, y1, z1);
        P[][] faces = {{h, g, f, e}, {a, b, c, d}, {d, c, g, h}, {b, a, e, f}, {c, b, f, g}, {a, d, h, e}};
        for (int i = 0; i < 6; i++) {
            P[] q = faces[i];
            boolean cover = facing == 0 ? i == 0 : i > 3;
            int k = facing != 0 && (i == 4) != (facing > 0) ? 0 : Math.floorMod(look, 4);   // nobody tears the rear of a chair
            double u = k % 2 * 0.5, v = k / 2 * 0.5;
            if (cover) mesh.put(Mat.SEAT, Mat.SEAT.slot(), q[0], q[1], q[2], q[3], u, v, u + 0.5, v + 0.5);
            else {
                double w = q[1].sub(q[0]).length(), t = q[3].sub(q[0]).length();
                if (Math.min(w, t) > 0.1) mesh.put(Mat.SEAT, Mat.SEAT.slot(), q[0], q[1], q[2], q[3], 0, 0, 0.5, 0.5);
                else mesh.put(Mat.SEAT, Mat.SEAT.slot(), q[t > w ? 1 : 0], q[t > w ? 2 : 1], q[t > w ? 3 : 2], q[t > w ? 0 : 3], 0.03, 0, 0.47, 0.0625);   // the piping
            }
        }
    }

    private void bunks(double x0, double z0, double x1, double z1) {
        double a = CABINS;
        for (double h : new double[] {0.45, 1.45}) {
            double y = a + h;
            solid(x0, y - 0.2, z0, x1, y, z1);
            // Side boards, slats, mattress
            for (double z : new double[] {z0, z1 - 0.06}) house.box(Mat.BEAM, Mat.BEAM, x0 + 0.09, y - 0.2, z, x1 - 0.09, y - 0.02, z + 0.06);
            for (double x = x0 + 0.12; x < x1 - 0.2; x += 0.3) house.box(Mat.BEAM, Mat.BEAM, x, y - 0.15, z0 + 0.06, x + 0.14, y - 0.12, z1 - 0.06);
            house.box(Mat.MATTRESS, Mat.MATTRESS, x0 + 0.08, y - 0.12, z0 + 0.08, x1 - 0.08, y + 0.02, z1 - 0.08);
            // Head and foot
            house.box(Mat.TIMBER, Mat.BEAM, x1 - 0.075, y - 0.2, z0 + 0.09, x1 - 0.025, y + 0.32, z1 - 0.09);
            house.box(Mat.TIMBER, Mat.BEAM, x0 + 0.025, y - 0.2, z0 + 0.09, x0 + 0.075, y + 0.14, z1 - 0.09);
            // Pillow: thick in the middle
            house.box(Mat.PILLOW, Mat.PILLOW, x1 - 0.5, y + 0.02, z0 + 0.14, x1 - 0.1, y + 0.09, z1 - 0.14);
            house.box(Mat.PILLOW, Mat.PILLOW, x1 - 0.46, y + 0.09, z0 + 0.19, x1 - 0.14, y + 0.13, z1 - 0.19);
            if (Math.floorMod((int) (x0 * 10) + (int) (z0 * 10) + (int) (h * 2), 4) == 0) {   // nobody sleeps here anymore: the blanket is folded at the foot
                house.box(Mat.BLANKET, Mat.BLANKET, x0 + 0.12, y + 0.02, z0 + 0.12, x0 + 0.5, y + 0.16, z1 - 0.2);
                continue;
            }
            house.box(Mat.BLANKET, Mat.BLANKET, x0 + 0.1, y - 0.01, z0 + 0.062, x1 - 0.75, y + 0.06, z1 - 0.062);
            house.box(Mat.SHEET, Mat.SHEET, x1 - 0.75, y - 0.01, z0 + 0.062, x1 - 0.58, y + 0.075, z1 - 0.062);
        }
        for (double x : new double[] {x0 + 0.05, x1 - 0.05}) for (double z : new double[] {z0 + 0.04, z1 - 0.04}) house.box(Mat.BEAM, Mat.BEAM, x - 0.055, a + 0.03, z - 0.055, x + 0.055, a + 1.85, z + 0.055);
    }

    /** The leaves of the doors: painted steel with a frame around, hinges, and dogs around the edge of the watertight ones. */
    private void buildDoors() {
        for (int i = 0; i < DOORS.size(); i++) {
            Mesh m = leaves.get(i);
            boolean steel = DOORS.get(i).steel;
            double w = DOORS.get(i).width, top = 2.02, thick = steel ? 0.036 : 0.026;
            m.box(Mat.PAINT, Mat.PAINT, -thick, 0.05, 0.02, thick, top, w);
            for (int s = -1; s <= 1; s += 2) {
                double f = s * (thick + 0.002);
                if (s > 0) m.fit(Mat.DOOR, p(f, 0.05, w), p(f, 0.05, 0.02), p(f, top, 0.02), p(f, top, w));
                else m.fit(Mat.DOOR, p(f, 0.05, 0.02), p(f, 0.05, w), p(f, top, w), p(f, top, 0.02));
                for (double z : new double[] {0.05, w - 0.03}) m.beam(Mat.METAL, p(f, 0.06, z), p(f, top, z), 0.05);
                for (double y : new double[] {0.08, top - 0.02}) m.beam(Mat.METAL, p(f, y, 0.05), p(f, y, w - 0.03), 0.045);
                if (steel) {
                    // Rods from the wheel to the dogs on the edge, and a rib across above and below, clear of the window
                    for (double y : new double[] {0.45, 1.87}) m.beam(Mat.METAL, p(f, y, 0.08), p(f, y, w - 0.06), 0.05);
                    for (double y : new double[] {0.7, 1.34}) m.beam(Mat.YELLOW, p(s * (thick + 0.014), y, w - 0.17), p(s * (thick + 0.014), y, w - 0.01), 0.045);
                    m.cylinder(Mat.METAL, Mat.METAL, p(0, 1.02, w * 0.52), p(s * 0.075, 1.02, w * 0.52), 0.05, 8, false);
                }
            }
            for (double y : new double[] {0.3, 1.02, 1.74}) m.cylinder(Mat.METAL, Mat.METAL, p(0, y - 0.07, 0.01), p(0, y + 0.07, 0.01), 0.045, 8, false);
        }
        for (int s = -1; s <= 1; s += 2) {
            doorWheel.bar(Mat.METAL, 0.022, 6, false, p(0, 0, 0), p(s * 0.1, 0, 0));
            P[] rim = new P[10];
            for (int k = 0; k < 10; k++) rim[k] = p(s * 0.1, Math.cos(k * Math.PI / 5) * 0.15, Math.sin(k * Math.PI / 5) * 0.15);
            doorWheel.bar(Mat.YELLOW, 0.018, 5, true, rim);
            for (int k = 0; k < 2; k++) doorWheel.beam(Mat.YELLOW, rim[k * 3], rim[k * 3 + 5], 0.024);
            doorLever.bar(Mat.METAL, 0.022, 6, false, p(0, 0, 0), p(s * 0.07, 0, 0), p(s * 0.075, -0.01, -0.03), p(s * 0.075, -0.015, -0.17));
        }
    }

    /** A frame around an opening in the deck; its two covers are drawn apart, they open. What is solid here is the closed hatch. */
    private void hatch() {
        double y = DECK, x = HATCH_X, a = HATCH_FROM, b = HATCH_TO, t = 0.13;
        for (int s = -1; s <= 1; s += 2) {
            block(hull, Mat.STEEL, Mat.CAP, Math.min(s * x, s * (x + t)), y - 0.02, a, Math.max(s * x, s * (x + t)), y + 0.38, b);
            // Lugs for the hinges, and knees that hold the frame up
            double edge = s < 0 ? a : b;
            for (double d : new double[] {-1.1, 0, 1.1}) {
                hull.cylinder(Mat.METAL, Mat.METAL, p(d - 0.09, y + 0.41, edge + s * 0.04), p(d + 0.09, y + 0.41, edge + s * 0.04), 0.045, 8, false);
                knee(hull, Mat.STEEL, p(d, y, edge + s * t), p(d, y, edge + s * (t + 0.16)), p(d, y + 0.3, edge + s * t), p(0.02, 0, 0));
            }
        }
        for (double z : new double[] {a - t, b}) block(hull, Mat.STEEL, Mat.CAP, -x - t, y - 0.02, z, x + t, y + 0.38, z + t);
        P[] rim = {p(-x - t, y + 0.3, a - t), p(x + t, y + 0.3, a - t), p(x + t, y + 0.3, b + t), p(-x - t, y + 0.3, b + t)};
        for (int i = 0; i < 4; i++) {
            hull.bar(Mat.HAZARD, 0.05, 8, false, rim[i], rim[(i + 1) % 4]);
            ball(hull, Mat.YELLOW, rim[i], 0.065, 4, 8);
        }
        // Down through the deck
        for (int s = -1; s <= 1; s += 2) facing(below, Mat.HAZARD, p(s * 9, y - 0.1, -2.7), p(s * x, y - PLATE, a), p(s * x, y - PLATE, b), p(s * x, y, b), p(s * x, y, a));
        solid(-x, y - PLATE, a, x, HATCH_TOP, b);
        name(Doors.HATCH);
        // One cover, its hinge at the origin and the other edge at -x (they open fore and aft): boards in a steel frame, with a ring to pull at
        double w = (b - a) / 2 - 0.015, h = x - 0.02;
        for (int i = 0; i < 7; i++) {
            double z = -h + 0.05 + i * (2 * h - 0.1) / 7;
            hatch.box(Mat.BEAM, Mat.BEAM, -w + 0.05, -0.02, z + 0.008, -0.05, 0.055, z + (2 * h - 0.1) / 7 - 0.008);
        }
        for (double z : new double[] {-h, h - 0.05}) hatch.box(Mat.METAL, Mat.METAL, -w, -0.03, z, 0, 0.065, z + 0.05);
        for (double e : new double[] {-w, -0.05}) hatch.box(Mat.METAL, Mat.METAL, e, -0.03, -h + 0.05, e + 0.05, 0.065, h - 0.05);
        for (double z : new double[] {-0.92, 0.8}) hatch.box(Mat.HAZARD, Mat.HAZARD, -w + 0.02, 0.055, z, -0.02, 0.078, z + 0.12);
        P[] pull = new P[10];
        for (int k = 0; k < 10; k++) pull[k] = p(-w + 0.24 + Math.cos(k * Math.PI / 5) * 0.09, 0.08, Math.sin(k * Math.PI / 5) * 0.09);
        hatch.bar(Mat.RUST, 0.016, 5, true, pull);
    }

    /** Boards on edge in iron sockets, a ramp up to the hatch, and the rakes to push the fish there. */
    private void pen() {
        double y = DECK, t = 0.06, high = 0.45;
        double[][] sides = {{PEN_X0, PEN_Z0, PEN_X0, PEN_Z1}, {PEN_X0, PEN_Z1, PEN_X1, PEN_Z1}, {PEN_X1, HATCH_TO + 0.14, PEN_X1, PEN_Z1}, {PEN_X0, PEN_Z0, PEN_X1, PEN_Z0}};
        for (double[] s : sides) {
            boolean along = s[0] == s[2];
            double length = along ? s[3] - s[1] : s[2] - s[0];
            int n = (int) Math.round(length / 1.6);
            for (int k = 0; k < 2; k++) for (int i = 0; i < n; i++) {
                // Every board a little out of line with the next
                double a = length * i / n + 0.012, b = length * (i + 1) / n - 0.012, off = ((i * 7 + k * 3) % 3 - 1) * 0.006, low = y + 0.015 + k * 0.215, top = low + 0.2;
                if (along) hull.box(k == 0 ? Mat.WOOD : Mat.BEAM, Mat.BEAM, s[0] - t / 2 + off, low, s[1] + a, s[0] + t / 2 + off, top, s[1] + b);
                else hull.box(k == 0 ? Mat.WOOD : Mat.BEAM, Mat.BEAM, s[0] + a, low, s[1] - t / 2 + off, s[0] + b, top, s[1] + t / 2 + off);
            }
            for (int i = 0; i <= n; i++) {
                double x = along ? s[0] : s[0] + length * i / n, z = along ? s[1] + length * i / n : s[1];
                if (!along && (i == 0 || i == n)) continue;   // the corner has one already
                hull.box(Mat.YELLOW, Mat.HAZARD, x - 0.055, y, z - 0.055, x + 0.055, y + 0.5, z + 0.055);
                hull.box(Mat.STEEL, Mat.STEEL, x - 0.11, y, z - 0.11, x + 0.11, y + 0.03, z + 0.11);
            }
            solid(Math.min(s[0], s[2]) - 0.05, y, Math.min(s[1], s[3]) - 0.05, Math.max(s[0], s[2]) + 0.05, y + high, Math.max(s[1], s[3]) + 0.05);
            name(Cooler.PEN);
        }
        double r = -HATCH_X - 0.135;
        hull.face(Mat.STEEL, p(-2.45, y + 0.012, HATCH_TO + 0.1), p(r, y + 0.36, HATCH_TO + 0.1), p(r, y + 0.36, HATCH_FROM - 0.1), p(-2.45, y + 0.012, HATCH_FROM - 0.1));
        for (double z : new double[] {HATCH_TO + 0.1, HATCH_FROM - 0.1}) facing(hull, Mat.HAZARD, p(-2, y, (HATCH_FROM + HATCH_TO) / 2), p(-2.45, y, z), p(r, y, z), p(r, y + 0.36, z), p(-2.45, y + 0.012, z));
        // Rakes: a broad board on a long handle
        for (double z : new double[] {1.25, 1.85}) hull.box(Mat.STEEL, Mat.CAP, -1.5, y, z - 0.03, -1.42, y + 1.05, z + 0.03);
        hull.box(Mat.STEEL, Mat.CAP, -1.5, y + 0.9, 1.25, -1.44, y + 0.98, 1.85);
        for (double z : new double[] {1.42, 1.68}) {
            hull.bar(Mat.BEAM, 0.022, 6, false, p(-1.3, y + 0.06, z), p(-1.42, y + 1.5, z + 0.02));
            hull.box(Mat.WOOD, Mat.WOOD, -1.32, y, z - 0.11, -1.28, y + 0.16, z + 0.11);
            hull.box(Mat.BLACK, Mat.BLACK, -1.315, y, z - 0.115, -1.27, y + 0.035, z + 0.115);
        }
        solid(-1.52, y, 1.2, -1.25, y + 1.4, 1.9);
        name("rake");
    }

    /** Height of a pile of fish, from -1 to 1 both ways. */
    private static double piled(int k, double u, double v) {
        double[] high = {0.14, 0.22, 0.32, 0.42};
        // A few make a round heap; a full third is level up to the boards and to the next one
        double edge = 2.4 + k * 1.4, r = Math.pow(Math.abs(u), edge) + Math.pow(Math.abs(v), edge);
        return -0.03 + Math.max(0, 1 - r) * high[k] * (1 + 0.16 * Math.sin(u * 6 + k) * Math.cos(v * 5 + 1)) + (r > 1 ? -0.02 : 0.03);
    }

    private void buildPiles() {
        double[] wide = {0.6, 0.8, 0.97, 1};
        for (int k = 0; k < 4; k++) {
            Mesh mesh = piles.get(k);
            double hx = 1.53 * wide[k], hz = (k == 3 ? 1.39 : 1.34) * wide[k];
            for (int i = 0; i < 8; i++) for (int j = 0; j < 8; j++) {
                P[] c = new P[4];
                for (int q = 0; q < 4; q++) {
                    double u = (i + (q == 1 || q == 2 ? 1 : 0)) / 4.0 - 1, v = (j + (q < 2 ? 1 : 0)) / 4.0 - 1;
                    c[q] = p(u * hx, piled(k, u, v), v * hz);
                }
                mesh.face(Mat.FISH, c[0], c[1], c[2], c[3]);
            }
            java.util.Random random = new java.util.Random(31 + k);
            for (int i = 0; i < 9 + k * 7; i++) {
                double u = random.nextDouble() * 1.7 - 0.85, v = random.nextDouble() * 1.7 - 0.85, a = random.nextDouble() * 2 * Math.PI, c = Math.cos(a), s = Math.sin(a), size = 0.85 + random.nextDouble() * 0.45;
                double h = Math.max(0.03, piled(k, u, v) + 0.02), lean = (piled(k, u + s * 0.1 / hx, v + c * 0.1 / hz) - piled(k, u - s * 0.1 / hx, v - c * 0.1 / hz)) / 0.2;
                mesh.copy(minnow, o -> new P((o.y * c + o.z * s) * size, (o.x + o.z * lean) * size, (-o.y * s + o.z * c) * size), p(u * hx, h, v * hz));
            }
        }
    }

    /** An open box for fish: walls that lean out, a rounded rim, and a rope at each end to carry it by. */
    private void fishBox(Mesh mesh, P at, double hx, double hz, Mat m) {
        double high = 0.72, c = 0.1;
        double[][] out = corners(hx - 0.05, hz - 0.05, c), up = corners(hx - 0.01, hz - 0.01, c), in = corners(hx - 0.09, hz - 0.09, c), low = corners(hx - 0.11, hz - 0.11, c);
        P mid = at.add(p(0, high / 2, 0));
        P[] rim = new P[8];
        for (int i = 0; i < 8; i++) {
            int k = (i + 1) % 8;
            facing(mesh, m, mid, at.add(p(out[i][0], 0, out[i][1])), at.add(p(out[k][0], 0, out[k][1])), at.add(p(up[k][0], high - 0.03, up[k][1])), at.add(p(up[i][0], high - 0.03, up[i][1])));
            // Seen from within: it looks at the middle
            P far = at.add(p((in[i][0] + in[k][0]) * 2, high / 2, (in[i][1] + in[k][1]) * 2));
            facing(mesh, m, far, at.add(p(low[i][0], 0.06, low[i][1])), at.add(p(low[k][0], 0.06, low[k][1])), at.add(p(in[k][0], high - 0.03, in[k][1])), at.add(p(in[i][0], high - 0.03, in[i][1])));
            rim[i] = at.add(p((up[i][0] + in[i][0]) / 2, high - 0.035, (up[i][1] + in[i][1]) / 2));
        }
        mesh.bar(Mat.CAP, 0.055, 6, true, rim);
        mesh.face(Mat.BLACK, at.add(p(-hx + 0.12, 0.06, hz - 0.12)), at.add(p(hx - 0.12, 0.06, hz - 0.12)), at.add(p(hx - 0.12, 0.06, -hz + 0.12)), at.add(p(-hx + 0.12, 0.06, -hz + 0.12)));
        boolean wide = hx > hz;
        for (int s = -1; s <= 1; s += 2) {
            List<P> hold = new ArrayList<>();
            for (int k = 0; k <= 6; k++) {
                double t = k / 3.0 - 1, sag = 0.52 - 0.14 * (1 - t * t), off = (wide ? hx : hz) + 0.01 + 0.03 * (1 - t * t);
                hold.add(at.add(wide ? p(s * off, sag, t * 0.2) : p(t * 0.2, sag, s * off)));
            }
            mesh.rope(0.024, false, hold);
        }
        solid(at.x - hx, at.y, at.z - hz, at.x + hx, at.y + high, at.z + hz);
    }

    /** A rectangle around the origin with its corners cut off. */
    private static double[][] corners(double x, double z, double c) {
        return new double[][] {{x - c, -z}, {x, -z + c}, {x, z - c}, {x - c, z}, {-x + c, z}, {-x, z - c}, {-x, -z + c}, {-x + c, -z}};
    }

    /** What a box is full of: a layer of fish with some whole ones on top, every which way. */
    private void heap(Mesh mesh, double hx, double hz, int n, long seed) {
        mesh.face(Mat.FISH, p(-hx, 0, hz), p(hx, 0, hz), p(hx, 0, -hz), p(-hx, 0, -hz));
        java.util.Random random = new java.util.Random(seed);
        for (int i = 0; i < n; i++) {
            double a = random.nextDouble() * 2 * Math.PI, size = 0.8 + random.nextDouble() * 0.35, tilt = random.nextDouble() * 0.3 - 0.15, reach = 0.26;
            double x = (random.nextDouble() * 2 - 1) * (hx - reach), z = ((i + random.nextDouble()) / n * 2 - 1) * (hz - reach), c = Math.cos(a), s = Math.sin(a);
            // On its side
            mesh.copy(minnow, o -> new P((o.y * c + o.z * s) * size, (o.x + o.z * tilt) * size, (-o.y * s + o.z * c) * size), p(x, 0.03 + 0.03 * random.nextDouble(), z));
        }
    }

    /** One small fish, along z. */
    private void buildMinnow() {
        body(minnow, new double[][] {{-0.2, 0.012, 0.02}, {-0.08, 0.035, 0.06}, {0.08, 0.042, 0.07}, {0.19, 0.022, 0.035}, {0.23, 0.004, 0.006}}, 6);
        for (int s = -1; s <= 1; s += 2) knee(minnow, Mat.BLACK, p(0, 0, -0.18), p(0, s * 0.075, -0.29), p(0, 0, -0.25), p(0.005, 0, 0));
    }

    // ---- work deck ----

    private void buildWorkDeck() {
        double y = DECK, mz = MAST_HEAD.z;
        // Mast, boom and rigging
        block(hull, Mat.STEEL, Mat.STEEL, -0.7, y, mz - 0.7, 0.7, y + 0.3, mz + 0.7);
        hull.cylinder(Mat.YELLOW, Mat.YELLOW, new P(0, y, mz), new P(0, 19.8, mz), 0.36, 12, false);
        solid(-0.33, y, mz - 0.33, 0.33, 19.8, mz + 0.33);
        hull.beam(Mat.YELLOW, new P(0, y + 2.6, mz), BOOM_TIP, 0.36);
        // Bands around the mast, rungs up to the lights, the hinge of the boom and the bars that stiffen it
        for (double h : new double[] {2.2, 2.9, 5.5, 9.6, 12.9}) hull.cylinder(Mat.RUST, Mat.RUST, p(0, y + h, mz), p(0, y + h + 0.14, mz), 0.41, 12, false);
        for (double h = 2.3; h < 9.6; h += 0.45) {
            hull.beam(Mat.METAL, p(-0.2, y + h, mz - 0.5), p(0.2, y + h, mz - 0.5), 0.05);
            for (double x : new double[] {-0.2, 0.2}) hull.beam(Mat.METAL, p(x, y + h, mz - 0.5), p(x, y + h, mz - 0.28), 0.05);
        }
        for (double z : new double[] {-0.24, 0.18}) hull.box(Mat.STEEL, Mat.STEEL, -0.75, y + 2.45, mz + z, -0.2, y + 3.1, mz + z + 0.06);
        P root = p(-0.5, y + 2.95, mz), along = BOOM_TIP.sub(root), above = p(0.62, 1, 0).unit().mul(0.62);
        for (double z : new double[] {-0.16, 0.16}) hull.beam(Mat.YELLOW, root.add(along.mul(0.12)).add(above).add(p(0, 0, z)), root.add(along.mul(0.86)).add(above).add(p(0, 0, z)), 0.1);
        for (int i = 0; i < 8; i++) for (double z : new double[] {-0.16, 0.16}) {
            double t0 = 0.12 + i * 0.0925, t1 = t0 + 0.0925;
            hull.beam(Mat.YELLOW, root.add(along.mul(t0)).add(i % 2 == 0 ? above : p(0, 0, 0)).add(p(0, 0, z)), root.add(along.mul(t1)).add(i % 2 == 0 ? p(0, 0, 0) : above).add(p(0, 0, z)), 0.07);
        }
        for (double z : new double[] {-2, 2}) knee(hull, Mat.YELLOW, p(0, 15.95, mz), p(z * 0.6, 15.95, mz), p(0, 14.9, mz), p(0, 0, 0.04));
        hull.beam(Mat.METAL, BOOM_TIP.add(new P(0, -0.35, 0)), BOOM_TIP.add(new P(0, 0.2, 0)), 0.5);
        hull.slack(0.04, 0.12, MAST_HEAD, BOOM_TIP);
        hull.slack(0.04, 0.1, new P(2, y + 1.2, mz), MAST_HEAD);
        hull.beam(Mat.YELLOW, new P(-2.2, 16, mz), new P(2.2, 16, mz), 0.2);
        for (double x : new double[] {-2, 2}) hull.box(Mat.LAMP, Mat.BLACK, x - 0.28, 15.5, mz - 0.24, x + 0.28, 15.9, mz + 0.24);
        hull.slack(0.035, 0.5, MAST_HEAD, new P(0, FORE_DECK + 1.6, 30.9));
        hull.slack(0.035, 0.5, MAST_HEAD, new P(0, 16.2, -15.5));
        for (int side = -1; side <= 1; side += 2) for (double z : new double[] {-2, 8}) {
            // Shrouds: a rigging screw at the foot, and a clamp above it
            P foot = p(side * 5.85, y + 1, z), up = MAST_HEAD.sub(foot).unit();
            hull.slack(0.035, 0.12, MAST_HEAD, foot.add(up.mul(0.55)));
            hull.bar(Mat.METAL, 0.045, 6, false, foot.add(up.mul(0.12)), foot.add(up.mul(0.6)));
            hull.bar(Mat.RUST, 0.022, 5, false, foot.sub(up.mul(0.05)), foot.add(up.mul(0.8)));
        }
        // Winch (the drum turns, see drum)
        solids.add(new Solid(1.3, y, mz - 1.1, 2.7, y + 1.35, mz + 1.1, "winch"));
        for (double z : new double[] {mz - 1.05, mz + 0.85}) {
            // Cheeks that get narrower upwards, and a bearing where the axle goes through
            P mid = p(2, y + 0.6, z + 0.1);
            P[] cheek = {p(1.35, y, 0), p(2.65, y, 0), p(2.65, y + 0.2, 0), p(2.3, y + 1.1, 0), p(2.15, y + 1.22, 0), p(1.85, y + 1.22, 0), p(1.7, y + 1.1, 0), p(1.35, y + 0.2, 0)};
            for (int i = 0; i < 8; i++) {
                P a = cheek[i], b = cheek[(i + 1) % 8];
                if (i > 0) facing(hull, Mat.CAP, mid, a.add(p(0, 0, z)), b.add(p(0, 0, z)), b.add(p(0, 0, z + 0.2)), a.add(p(0, 0, z + 0.2)));
            }
            for (double f : new double[] {z, z + 0.2}) for (int[] q : new int[][] {{0, 1, 2, 7}, {7, 2, 3, 6}, {6, 3, 4, 5}}) facing(hull, Mat.STEEL, mid, cheek[q[0]].add(p(0, 0, f)), cheek[q[1]].add(p(0, 0, f)), cheek[q[2]].add(p(0, 0, f)), cheek[q[3]].add(p(0, 0, f)));
            hull.cylinder(Mat.METAL, Mat.RUST, p(2, y + 0.75, z - 0.05), p(2, y + 0.75, z + 0.25), 0.17, 10, false);
        }
        hull.box(Mat.HAZARD, Mat.HAZARD, 1.35, y, mz - 0.85, 2.65, y + 0.1, mz + 0.85);
        hull.bar(Mat.METAL, 0.035, 6, false, new P(2.5, y + 0.35, mz + 1.1), new P(2.8, y + 1.25, mz + 1.1));
        ball(hull, Mat.BUOY, new P(2.82, y + 1.3, mz + 1.1), 0.085, 5, 8);
        hatch();
        pen();
        // The rope of the net runs over the deck to the opening, with a coil to spare
        coil(Mat.ROPE, -4.3, y, 5.1, 0.1);
        hull.rope(0.05, p(-3.36, y + 0.05, 4.5), p(-3.1, y + 0.05, 5), p(-2.6, y + 0.05, 5.3), p(-1.9, y + 0.05, 5.32), p(-1.1, y + 0.05, 5.1), p(-0.3, y + 0.05, 5.0), p(0.4, y + 0.05, 4.75), p(1, y + 0.05, 4.2), p(1.42, y + 0.1, 3.7), p(1.75, y + 0.36, 3.3));
        hull.rope(0.05, p(-4.9, y + 0.13, 4.6), p(-5.15, y + 0.06, 4.3), p(-5.5, y + 0.05, 4.1), p(-5.8, y + 0.06, 3.8), p(-6.05, y + 0.08, 3.5));
        // Latch of the net, on a post beside the opening
        block(hull, Mat.HAZARD, Mat.STEEL, -5.65, y, 6.2, -5.2, y + 1.15, 6.65);
        name("latch");
        hull.beam(Mat.METAL, new P(-5.43, y + 1.1, 6.25), new P(-5.43, y + 1.6, 5.95), 0.12);
        ball(hull, Mat.BUOY, new P(-5.43, y + 1.64, 5.93), 0.12, 6, 10);
        hull.slack(0.04, 0.2, new P(-5.45, y + 0.9, 6.15), new P(-6, y + 0.06, 5.6));
        // Lifebuoys: a board on the bulwark with two hooks, and their rope in a coil below
        for (int i = 0; i < 2; i++) {
            P at = buoyAt(i);
            double s0 = Math.signum(at.x), back = at.x + s0 * 0.14;
            hull.box(Mat.CAP, Mat.CAP, Math.min(back, back + s0 * 0.08), y, at.z - 0.62, Math.max(back, back + s0 * 0.08), y + 1.3, at.z + 0.62);
            hull.box(Mat.CRATE_RED, Mat.CRATE_RED, Math.min(back - s0 * 0.02, back + s0 * 0.1), y + 1.24, at.z - 0.66, Math.max(back - s0 * 0.02, back + s0 * 0.1), y + 1.36, at.z + 0.66);
            for (int k = -1; k <= 1; k += 2) hull.beam(Mat.METAL, new P(back, at.y + 0.22, at.z + k * 0.16), new P(at.x - s0 * 0.16, at.y + 0.26, at.z + k * 0.16), 0.05);
            // To starboard there is only a narrow way between it and the pen
            hull.rope(0.028, false, i == 0 ? spiral(p(at.x - s0 * 0.16, y, at.z), 0.24, 5, 0.056, 0.03) : spiral(p(at.x - s0 * 0.46, y, at.z), 0.3, 5, 0.056, 0.035));
            solid(at.x - s0 * 0.16, y, at.z - 0.62, back + s0 * 0.08, y + 1.3, at.z + 0.62);
            name(Lifebuoy.PART + i);
        }
        // Net reel in front of the house
        for (double x : new double[] {-3.4, 0.8}) {
            block(hull, Mat.YELLOW, Mat.YELLOW, x, y, -7.6, x + 0.25, y + 0.7, -6);
            hull.box(Mat.YELLOW, Mat.YELLOW, x, y + 0.7, -7.1, x + 0.25, y + 1.3, -6.5);
        }
        // Rolled up by hand: thicker here, thinner there, with its ropes and floats in between
        for (int layer = 0; layer < 2; layer++) {
            double[] r = new double[13];
            List<P> way = new ArrayList<>();
            for (int i = 0; i < 13; i++) {
                r[i] = (layer == 0 ? 0.66 : 0.73) + 0.05 * Math.sin(i * 2.1) + 0.03 * Math.sin(i * 3.7);
                way.add(p(-2.97 + i * 0.3, y + 1.15, -6.8));
            }
            hull.tube(layer == 0 ? Mat.BLACK : Mat.NET, null, r, 14, false, 2, 14 / 6.0, way);
        }
        for (double x : new double[] {-2.55, -1.95, -1.05, -0.2, 0.35}) {
            P[] turn = new P[14];
            for (int i = 0; i < 14; i++) turn[i] = p(x + 0.07 * Math.sin(i * Math.PI / 7 + x), y + 1.15 + Math.cos(i * Math.PI / 7) * 0.8, -6.8 + Math.sin(i * Math.PI / 7) * 0.8);
            hull.rope(0.032, true, List.of(turn));
        }
        for (int i = 0; i < 6; i++) {
            double a = 0.3 + i * 0.36;
            ball(hull, Mat.BUOY, p(-2.3 + i * 0.46, y + 1.15 + Math.cos(a) * 0.84, -6.8 + Math.sin(a) * 0.84), 0.13, 5, 8);
        }
        for (double x : new double[] {-3.15, 0.62}) hull.cylinder(Mat.YELLOW, Mat.HAZARD, new P(x, y + 1.15, -6.8), new P(x + 0.18, y + 1.15, -6.8), 0.95, 12, false);
        solid(-3.15, y + 0.2, -7.6, 0.8, y + 2, -6);
        // Companionway to the fish factory: a steel box one person wide
        Stairs s = TO_FACTORY;
        double z0 = s.z0(), z1 = s.z1() + 0.2;
        for (double x : new double[] {s.x0 - 0.15, s.x1}) block(hull, Mat.HOUSE, Mat.HOUSE, x, y, z0 - 0.1, x + 0.15, y + 2.1, z1);
        block(hull, Mat.HOUSE, Mat.HOUSE, s.x0, y, z1 - 0.15, s.x1, y + 2.1, z1);
        block(hull, Mat.ROOF, Mat.ROOF, s.x0 - 0.3, y + 2.1, z0 - 0.25, s.x1 + 0.3, y + 2.25, z1 + 0.12);
        block(hull, Mat.HOUSE, Mat.HOUSE, s.x0, y + 2.03, z0 - 0.1, s.x1, y + 2.1, z0 + 0.05);   // over the door
        hull.box(Mat.LAMP, Mat.LAMP, -2.05, y + 2, z0 + 0.3, -1.65, y + 2.1, z0 + 0.6);
        // Workboat on its cradle, to port
        workboat(3.7, y + 0.5, 12.5);
        // Clutter
        for (double[] c : new double[][] {{4.05, 0, -8, 1.1}, {4.05, 0, -6.85, 1.05}, {4.1, 1.1, -7.4, 0.9}, {-4.6, 0, 16.15, 1}}) {
            crate(hull, c[0], y + c[1], c[2], c[3]);
        }
        for (int i = 0; i < 4; i++) tub(hull, i % 2 == 0 ? Mat.BIN : Mat.CRATE_RED, -5.5, y + i * 0.4, -7.4, -4.4, y + i * 0.4 + 0.36, -6.4);
        // Spare net in a heap, its rope over it
        for (int layer = 0; layer < 2; layer++) for (int i = 0; i < 8; i++) for (int k = 0; k < 9; k++) {
            double g = layer * 0.05;
            P[] c = new P[4];
            for (int j = 0; j < 4; j++) c[j] = heaped((i + (j == 1 || j == 2 ? 1 : 0)) / 4.0 - 1, (k + (j < 2 ? 1 : 0)) / 4.5 - 1, g);
            hull.face(layer == 0 ? Mat.BLACK : Mat.NET, c[0], c[1], c[2], c[3]);
        }
        List<P> headline = new ArrayList<>();
        for (int i = 0; i <= 22; i++) headline.add(heaped(0.72 * Math.sin(i * 0.33), i / 11.5 - 0.95, 0.09));
        hull.rope(0.035, false, headline);
        solid(-5.3, y, 8.2, -3.3, y + 0.45, 10.8);
        for (double[] v : new double[][] {{-3.8, 11.4, 0.34}, {-4.5, 11.6, 0.3}, {-5, 11.3, 0.3}, {-4, 9, 0.3}, {-4.7, 10, 0.3}}) {
            // Floats: a seam around the middle, and an eye with a bit of rope in it
            P c = new P(v[0], (v[1] < 11 ? y + 0.42 : y) + v[2], v[1]), up = p(Math.sin(v[1] * 9) * 0.5, 0.8, Math.cos(v[1] * 9) * 0.4).unit(), side = up.cross(p(0, 0, 1)).unit(), across = side.cross(up);
            ball(hull, Mat.BUOY, c, v[2], 8, 14);
            P[] seam = new P[14], eye = new P[8];
            for (int i = 0; i < 14; i++) seam[i] = c.add(side.mul(Math.cos(i * Math.PI / 7) * v[2])).add(across.mul(Math.sin(i * Math.PI / 7) * v[2]));
            hull.bar(Mat.BUOY, 0.02, 5, true, seam);
            for (int i = 0; i < 8; i++) eye[i] = c.add(up.mul(v[2] + 0.05 + Math.cos(i * Math.PI / 4) * 0.06)).add(side.mul(Math.sin(i * Math.PI / 4) * 0.06));
            hull.bar(Mat.BUOY, 0.022, 5, true, eye);
            P knot = c.add(up.mul(v[2] + 0.08));
            hull.rope(0.022, knot.add(across.mul(-0.12)), knot, knot.add(across.mul(0.14)).add(p(0, 0.02, 0)), knot.add(across.mul(0.26)).add(p(0, -0.12, 0)));
        }
        // Mop and bucket, by the front door
        hull.lathe(Mat.METAL, Mat.WATER, p(-2.7, y, -10.62), 12, new double[] {0, 0.14}, new double[] {0.3, 0.19}, new double[] {0.32, 0.21}, new double[] {0.35, 0.21});
        hull.bar(Mat.METAL, 0.012, 5, false, p(-2.9, y + 0.32, -10.62), p(-2.88, y + 0.45, -10.56), p(-2.7, y + 0.53, -10.52), p(-2.52, y + 0.45, -10.56), p(-2.5, y + 0.32, -10.62));
        hull.beam(Mat.BEAM, p(-2.7, y + 0.2, -10.6), p(-2.55, y + 1.45, -10.9), 0.05);
        solid(-2.92, y, -10.95, -2.45, y + 1.3, -10.4);
        name("mop");
        // Trawl doors leaning on the bulwark
        for (double z : new double[] {-4.6, -2.6}) block(hull, Mat.RUST, Mat.RUST, 5.4, y, z, 5.65, y + 1.6, z + 1.7);
        for (double z : new double[] {-26.6, 18}) for (int side = -1; side <= 1; side += 2) bollard(side * 4, y, z);
        coil(new P(-2, y, -26.4));
        coil(new P(2.6, y, 7.4));
    }

    /** A point on the heap of net, from -1 to 1 both ways. */
    private static P heaped(double u, double v, double over) {
        double edge = (1 - Math.pow(Math.abs(u), 3)) * (1 - Math.pow(Math.abs(v), 3)), h = edge * (0.5 + 0.1 * Math.sin(u * 5 + 1) * Math.cos(v * 4) + 0.06 * Math.sin(v * 9 + u * 3));
        return p(-4.3 + u * 1.1 * (1 + 0.06 * Math.sin(v * 6)), DECK + 0.02 + h + over, 9.5 + v * 1.4 * (1 + 0.05 * Math.sin(u * 5)));
    }

    /** Of planks that overlap, with a rope for a fender all around, seats and oars. */
    private void workboat(double x, double y, double z) {
        int n = 10, strakes = 4;
        P[][] rib = new P[n + 1][strakes + 1];   // of the port side, seen from the middle
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, wide = i == n ? 0.03 : Math.min(1, 0.76 + t * 0.9) * Math.sqrt(1 - Math.pow(Math.max(0, t - 0.35) / 0.65, 2.6)), keel = 0.5 * Math.pow(Math.max(0, t - 0.7) / 0.3, 2), sheer = 1 + 0.22 * Math.pow(t, 3) + 0.05 * (1 - t);
            for (int k = 0; k <= strakes; k++) {
                double a = k * Math.PI / 2 / strakes;
                rib[i][k] = p(wide * Math.pow(Math.sin(a), 0.7), keel + (sheer - keel) * (1 - Math.pow(Math.cos(a), 0.9)), -2.8 + 5.8 * t);
            }
        }
        P mid = p(x, y + 0.7, z - 0.4);
        for (int side = -1; side <= 1; side += 2) {
            List<P> gunwale = new ArrayList<>();
            for (int i = 0; i < n; i++) for (int k = 0; k < strakes; k++) {
                P[] c = {rib[i][k], rib[i + 1][k], rib[i + 1][k + 1], rib[i][k + 1]};
                P[] out = new P[4], in = new P[4];
                for (int j = 0; j < 4; j++) {
                    // The lower edge of a plank lies over the one below
                    double lap = j < 2 && k > 0 ? 0.035 : 0;
                    out[j] = p(x + side * (c[j].x + lap), y + c[j].y - lap * 0.6, z + c[j].z);
                    in[j] = p(x + side * Math.max(0, c[j].x - 0.03), y + c[j].y + 0.03, z + c[j].z);
                }
                facing(hull, k == strakes - 1 ? Mat.BUOY : Mat.CAP, mid, out[0], out[1], out[2], out[3]);
                P m = in[0].to(in[2], 0.5);
                facing(hull, Mat.WOOD, m.add(m.sub(mid).mul(3)), in[0], in[1], in[2], in[3]);
            }
            for (int i = 0; i <= n; i++) gunwale.add(p(x + side * (rib[i][strakes].x + 0.01), y + rib[i][strakes].y + 0.02, z + rib[i][strakes].z));
            hull.rope(0.05, false, gunwale);
            // An oar along each side
            P a = p(x + side * 0.42, y + 0.8, z - 2.3), b = p(x + side * 0.34, y + 0.86, z + 1);
            hull.bar(Mat.BEAM, 0.03, 6, false, a, b);
            hull.beam(Mat.WOOD, b, p(x + side * 0.32, y + 0.88, z + 1.75), 0.05);
            hull.box(Mat.WOOD, Mat.WOOD, x + side * 0.32 - 0.08, y + 0.87, z + 1.1, x + side * 0.32 + 0.08, y + 0.9, z + 1.75);
        }
        // Flat stern
        for (int k = 0; k < strakes; k++) {
            P a = rib[0][k], b = rib[0][k + 1];
            for (int s = 0; s < 2; s++) facing(hull, s == 0 ? Mat.BUOY : Mat.WOOD, p(x, y + 0.5, z + (s == 0 ? 0 : -9)), p(x - a.x, y + a.y, z - 2.8 + s * 0.03), p(x + a.x, y + a.y, z - 2.8 + s * 0.03), p(x + b.x, y + b.y, z - 2.8 + s * 0.03), p(x - b.x, y + b.y, z - 2.8 + s * 0.03));
        }
        for (double d : new double[] {-1.9, -0.6, 0.9}) hull.box(Mat.WOOD, Mat.BEAM, x - (d > 0 ? 0.88 : 0.9), y + 0.68, z + d, x + (d > 0 ? 0.88 : 0.9), y + 0.74, z + d + 0.32);
        for (double d : new double[] {-1.8, 1.0}) block(hull, Mat.YELLOW, Mat.YELLOW, x - 0.9, y - 0.5, z + d, x + 0.9, y + 0.02, z + d + 0.25);
        for (double d : new double[] {-1.8, 1.0}) for (int side = -1; side <= 1; side += 2) knee(hull, Mat.YELLOW, p(x + side * 0.9, y, z + d + 0.12), p(x + side * 0.5, y, z + d + 0.12), p(x + side * 0.9, y + 0.4, z + d + 0.12), p(0, 0, 0.06));
        solid(x - 1, y, z - 2.85, x + 1, y + 1, z + 2.6);
    }

    private void bollard(double x, double y, double z) {
        hull.box(Mat.STEEL, Mat.STEEL, x - 0.26, y, z - 0.68, x + 0.26, y + 0.05, z + 0.68);
        for (double d : new double[] {-0.4, 0.4}) hull.lathe(Mat.BLACK, Mat.METAL, p(x, y + 0.05, z + d), 12, new double[] {0, 0.21}, new double[] {0.05, 0.17}, new double[] {0.48, 0.16}, new double[] {0.52, 0.22}, new double[] {0.62, 0.22}, new double[] {0.67, 0.17});
        // A mooring rope, laid in figures of eight around both
        List<P> way = new ArrayList<>();
        for (int i = 0; i <= 44; i++) {
            double t = i / 16.0, a = i * Math.PI / 8;
            way.add(p(x + Math.sin(a * 2) * 0.215 * (1 + 0.06 * Math.sin(i)), y + 0.13 + t * 0.11 + 0.02 * Math.cos(a * 3), z + Math.sin(a) * 0.62));
        }
        way.add(p(x + 0.16, y + 0.3, z - 0.74));
        way.add(p(x + 0.3, y + 0.12, z - 0.84));
        way.add(p(x + 0.48, y + 0.035, z - 0.82));
        way.add(p(x + 0.68, y + 0.035, z - 0.66));
        hull.rope(0.035, false, way);
        solid(x - 0.2, y, z - 0.6, x + 0.2, y + 0.7, z + 0.6);
    }

    /** Wooden crate: boards behind a frame. */
    private void crate(Mesh mesh, double x, double y, double z, double size) {
        double e = 0.05, t = 0.13, f = x + size, h = y + size, g = z + size;
        mesh.box(Mat.WOOD, Mat.WOOD, x + e, y + e, z + e, f - e, h - e, g - e);
        for (double a : new double[] {x, f - t}) for (double b : new double[] {z, g - t}) mesh.box(Mat.BEAM, Mat.BEAM, a, y, b, a + t, h, b + t);
        for (double v : new double[] {y, h - t}) {
            for (double b : new double[] {z + 0.01, g - t + 0.01}) mesh.box(Mat.BEAM, Mat.BEAM, x + t, v + 0.01, b, f - t, v + t - 0.01, b + t - 0.02);
            for (double a : new double[] {x + 0.01, f - t + 0.01}) mesh.box(Mat.BEAM, Mat.BEAM, a, v + 0.01, z + t, a + t - 0.02, v + t - 0.01, g - t);
        }
        solid(x, y, z, f, h, g);
    }

    /** Fish tub with a rim to lift it by, and room inside. */
    private void tub(Mesh mesh, Mat m, double x0, double y0, double z0, double x1, double y1, double z1) {
        double hx = (x1 - x0) / 2, hz = (z1 - z0) / 2, r = 0.075;
        P at = p((x0 + x1) / 2, 0, (z0 + z1) / 2), mid = at.add(p(0, (y0 + y1) / 2, 0));
        double[][] low = corners(hx - 0.085, hz - 0.085, 0.1), high = corners(hx - 0.04, hz - 0.04, 0.1), out = corners(hx, hz, 0.11), in = corners(hx - 0.09, hz - 0.09, 0.08);
        for (int i = 0; i < 8; i++) {
            int k = (i + 1) % 8;
            facing(mesh, m, mid, at.add(p(low[i][0], y0, low[i][1])), at.add(p(low[k][0], y0, low[k][1])), at.add(p(high[k][0], y1 - r, high[k][1])), at.add(p(high[i][0], y1 - r, high[i][1])));
            facing(mesh, m, mid, at.add(p(out[i][0], y1 - r, out[i][1])), at.add(p(out[k][0], y1 - r, out[k][1])), at.add(p(out[k][0], y1 - 0.015, out[k][1])), at.add(p(out[i][0], y1 - 0.015, out[i][1])));
            facing(mesh, Mat.CAP, mid.add(p(0, -50, 0)), at.add(p(out[i][0], y1 - 0.015, out[i][1])), at.add(p(out[k][0], y1 - 0.015, out[k][1])), at.add(p(in[k][0], y1, in[k][1])), at.add(p(in[i][0], y1, in[i][1])));
            P far = at.add(p((in[i][0] + in[k][0]) * 3, y1, (in[i][1] + in[k][1]) * 3));
            facing(mesh, m, far, at.add(p(in[i][0], y1 - 0.12, in[i][1])), at.add(p(in[k][0], y1 - 0.12, in[k][1])), at.add(p(in[k][0], y1, in[k][1])), at.add(p(in[i][0], y1, in[i][1])));
        }
        mesh.face(Mat.BLACK, p(x0 + 0.09, y1 - 0.12, z1 - 0.09), p(x1 - 0.09, y1 - 0.12, z1 - 0.09), p(x1 - 0.09, y1 - 0.12, z0 + 0.09), p(x0 + 0.09, y1 - 0.12, z0 + 0.09));
        solid(x0, y0, z0, x1, y1, z1);
    }

    private void coil(P at) {
        hull.rope(0.045, false, spiral(at, 0.6, 6, 0.09, 0.045));
    }

    private static void ball(Mesh mesh, Mat m, P c, double r) {
        ball(mesh, m, c, r, 4, 8);
    }

    private static void ball(Mesh mesh, Mat m, P c, double r, int rings, int n) {
        for (int j = 0; j < rings; j++) {
            double p0 = Math.PI * j / rings - Math.PI / 2, p1 = Math.PI * (j + 1) / rings - Math.PI / 2;
            for (int i = 0; i < n; i++) {
                double a = -i * 2 * Math.PI / n, b = -(i + 1) * 2 * Math.PI / n;
                mesh.face(m, c.add(sphere(a, p0).mul(r)), c.add(sphere(b, p0).mul(r)), c.add(sphere(b, p1).mul(r)), c.add(sphere(a, p1).mul(r)));
            }
        }
    }

    private static P sphere(double a, double p) {
        return new P(Math.cos(a) * Math.cos(p), Math.sin(p), Math.sin(a) * Math.cos(p));
    }

    // ---- forecastle ----

    private void buildForecastle() {
        double w = halfWidth(FORE, DECK), y = FORE_DECK, high = halfWidth(FORE, y);
        hull.face(Mat.HOUSE, new P(w, DECK, FORE), new P(-w, DECK, FORE), new P(-w, y, FORE), new P(w, y, FORE));
        // The hull flares out on the way up: without these one sees the sea past the ends of the wall
        for (int side = -1; side <= 1; side += 2) facing(hull, Mat.HOUSE, p(side * w, DECK + 1, FORE + 1), p(side * (w - 0.01), DECK, FORE), p(side * w, DECK, FORE), p(side * high, y, FORE), p(side * (w - 0.01), y, FORE));
        for (int i = 0; i < 4; i++) step(hull, 1.5, DECK + 0.5 * (i + 1), FORE - 2.4 + i * 0.6, 2.4, FORE - 1.8 + i * 0.6);
        for (double x : new double[] {1.46, 2.44}) hull.beam(Mat.YELLOW, new P(x, DECK + 0.1, FORE - 2.4), new P(x, y - 0.1, FORE), 0.11);
        railing(hull, new P(-w + 0.4, y, FORE + 0.1), new P(1.4, y, FORE + 0.1));
        railing(hull, new P(2.5, y, FORE + 0.1), new P(w - 0.4, y, FORE + 0.1));
        // Spare ropes on the wall
        for (double x : new double[] {-0.75, 0, 0.7}) hank(p(x, DECK + 1.6, FORE - 0.02), p(0, 0, -1));
        // Anchor windlass and its chains
        block(hull, Mat.STEEL, Mat.STEEL, -1.3, y, 23.8, 1.3, y + 0.25, 25.2);
        buildAnchor();
        for (double x : new double[] {-0.8, 0.6}) hull.box(Mat.YELLOW, Mat.YELLOW, x, y + 0.25, 24.05, x + 0.2, y + 1.25, 24.95);
        solid(-1.4, y, 24, 1.4, y + 1.2, 25);
        name("windlass");
        for (int side = -1; side <= 1; side += 2) {
            hull.links(0.27, 0.036, List.of(p(side * 1.1, y + 0.45, 24.95), p(side * 1.5, y + 0.12, 25.3), p(side * (halfWidth(26, y) - 0.3), y + 0.1, 26)));
            bollard(side * 3.2, y, 21.8);
            coil(Mat.RUST, side * 1.9, y, 26, 0.12);
            // Ventilators
            double vx = side * 1.9;
            hull.lathe(Mat.STEEL, Mat.STEEL, p(vx, y, 22.55), 12, new double[] {0, 0.27}, new double[] {0.06, 0.27}, new double[] {0.1, 0.21});
            hull.tube(Mat.CAP, Mat.BLACK, new double[] {0.19, 0.19, 0.2, 0.23, 0.29, 0.34, 0.36}, 12, false, 2, 0.75, List.of(p(vx, y + 0.02, 22.55), p(vx, y + 0.7, 22.55), p(vx, y + 0.86, 22.57), p(vx, y + 1.01, 22.65), p(vx, y + 1.1, 22.78), p(vx, y + 1.13, 22.93), p(vx, y + 1.13, 23.02)));
            P[] mouth = new P[12];
            for (int i = 0; i < 12; i++) mouth[i] = p(vx + Math.cos(i * Math.PI / 6) * 0.36, y + 1.13 + Math.sin(i * Math.PI / 6) * 0.36, 23.02);
            hull.bar(Mat.BUOY, 0.03, 5, true, mouth);
            solid(side * 1.65, y, 22.35, side * 2.15, y + 1.4, 23);
        }
        hull.beam(Mat.CAP, new P(0, y, 29), new P(0, y + 2.6, 29), 0.15);
        hull.box(Mat.LAMP, Mat.BLACK, -0.2, y + 2.6, 28.8, 0.2, y + 3, 29.2);
    }

    // ---- inside the hull ----

    /** Where pipes and signs go. */
    private Mesh onto = below;

    /** Metal locker, its door towards x (1 port, -1 starboard) or z (2 forward, -2 aft). */
    private void locker(double x0, double y, double z0, double x1, double z1, int facing) {
        block(onto, Mat.PAINT, Mat.PAINT, x0, y, z0, x1, y + 1.9, z1);
        front(Mat.LOCKER, x0, y, z0, x1, y + 1.9, z1, facing);
    }

    /** Picture over one whole side of a box. */
    private void front(Mat m, double x0, double y0, double z0, double x1, double y1, double z1, int facing) {
        // The door is a plate of its own, a finger thick, and its handle stands out
        boolean alongX = Math.abs(facing) == 2;
        int s = facing > 0 ? 1 : -1;
        double at = alongX ? s > 0 ? z1 : z0 : s > 0 ? x1 : x0, from = (alongX ? x0 : z0) + 0.03, to = (alongX ? x1 : z1) - 0.03, low = y0 + 0.05, high = y1 - 0.04, out = at + s * 0.045;
        proud(onto, Mat.PAINT, alongX, at, s * 0.04, from, to, low, high);
        if (alongX) sign(m, (from + to) / 2, low, out, to - from, high - low, facing);
        else sideSign(m, out, low, (from + to) / 2, to - from, high - low, facing);
        if (m != Mat.LOCKER) return;
        double h = (low + high) / 2 + 0.05, w = to - 0.09;
        proud(onto, Mat.METAL, alongX, out, s * 0.05, w - 0.025, w + 0.025, h - 0.11, h + 0.11);
        for (double y : new double[] {low + 0.2, high - 0.3}) proud(onto, Mat.METAL, alongX, out, s * 0.02, from - 0.02, from + 0.03, y, y + 0.12);
    }

    private void pipe(Mat m, double r, P... points) {
        for (int i = 0; i + 1 < points.length; i++) {
            P a = points[i], b = points[i + 1];
            double length = b.sub(a).length();
            onto.cylinder(m, m, a, b, r, 8, false);
            if (i > 0) ball(onto, m, a, r * 1.12);
            // A flange where the lengths of pipe are bolted together
            for (double d = i == 0 ? 0.06 : r * 2; length > 0.5 && d < length - 0.1; d = d < 1 ? 2 : d + 2) {
                onto.cylinder(d % 4 == 0 ? Mat.RUST : Mat.METAL, Mat.METAL, a.to(b, (d - 0.035) / length), a.to(b, (d + 0.035) / length), r * 1.3 + 0.012, 8, false);
            }
        }
    }

    private static P p(double x, double y, double z) {
        return new P(x, y, z);
    }

    /** Picture on a face that looks aft (-1) or forward (1). */
    private void sign(Mat m, double x, double y, double z, double w, double h, int facing) {
        P a = p(x - w / 2, y, z), b = p(x + w / 2, y, z), c = p(x + w / 2, y + h, z), d = p(x - w / 2, y + h, z);
        if (facing > 0) onto.fit(m, a, b, c, d);
        else onto.fit(m, b, a, d, c);
    }

    /** Turns the NUMBERS sign just made into one number: the tile holds 1 to 10, four per row. */
    private void number(int n) {
        Quad q = onto.quads.removeLast();
        float[] uv = q.uv.clone();
        for (int i = 0; i < 8; i++) {
            double tile = Math.floor(uv[i] * 16) / 16;
            uv[i] = (float) (tile + (uv[i] - tile) / 4 + (i % 2 == 0 ? (n - 1) % 4 : (n - 1) / 4) / 64.0);
        }
        onto.quads.add(new Quad(q.a, q.b, q.c, q.d, uv, q.normal, false));
    }

    /** The same on a face that looks to port (1) or starboard (-1). */
    private void sideSign(Mat m, double x, double y, double z, double w, double h, int facing) {
        P a = p(x, y, z - w / 2), b = p(x, y, z + w / 2), c = p(x, y + h, z + w / 2), d = p(x, y + h, z - w / 2);
        if (facing < 0) onto.fit(m, a, b, c, d);
        else onto.fit(m, b, a, d, c);
    }

    /** Small electric pump: motor, body and flange. */
    private void pump(double x, double y, double z) {
        block(below, Mat.STEEL, Mat.STEEL, x - 0.5, y, z - 0.9, x + 0.5, y + 0.2, z + 0.9);
        below.cylinder(Mat.BIN, Mat.BLACK, p(x, y + 0.6, z - 0.8), p(x, y + 0.6, z + 0.15), 0.36, 8, false);
        below.cylinder(Mat.BUOY, Mat.METAL, p(x, y + 0.6, z + 0.2), p(x, y + 0.6, z + 0.7), 0.46, 8, false);
        solid(x - 0.45, y, z - 0.85, x + 0.45, y + 1.05, z + 0.75);
    }

    private void buildEngineRoom() {
        double y = LOWER;
        for (int side = -1; side <= 1; side += 2) {
            double x = side * 1.45;
            // Main engines, as tall as a man and one step apart: bed, crankcase, six cylinders
            block(below, Mat.STEEL, Mat.STEEL, x - 0.95, y, -20.6, x + 0.95, y + 0.2, -12.4);
            block(below, Mat.ENGINE, Mat.ENGINE, x - 0.9, y + 0.2, -20.5, x + 0.9, y + 1.4, -12.6);
            name("engine" + (side > 0 ? 0 : 1));
            for (int i = 0; i < 6; i++) {
                double z = -19.8 + i * 1.2;
                below.box(Mat.ENGINE, Mat.METAL, x - 0.55, y + 1.4, z - 0.45, x + 0.55, y + 1.85, z + 0.45);
                below.cylinder(Mat.METAL, Mat.BUOY, p(x, y + 1.85, z), p(x, y + 2, z), 0.28, 8, false);
                below.beam(Mat.COPPER, p(x + side * 0.55, y + 1.7, z), p(x + side * 0.85, y + 1.85, z), 0.12);
                below.box(Mat.METAL, Mat.METAL, x - side * 0.9 - 0.03, y + 0.45, z - 0.35, x - side * 0.9 + 0.03, y + 1.05, z + 0.35);
                double face = x - side * 0.93;   // crankcase door: four clamps and a grip
                for (double dz : new double[] {-0.31, 0.25}) for (double dy : new double[] {0.5, 0.94}) proud(below, Mat.RUST, false, face, -side * 0.03, z + dz, z + dz + 0.06, y + dy, y + dy + 0.06);
                proud(below, Mat.BLACK, false, face, -side * 0.04, z - 0.1, z + 0.1, y + 0.74, y + 0.78);
                // Injector with its pipe, bolts on the head, a rib between cylinders
                below.beam(Mat.COPPER, p(x - side * 0.12, y + 2, z), p(x - side * 0.5, y + 1.95, z), 0.05);
                below.beam(Mat.COPPER, p(x - side * 0.5, y + 1.95, z), p(x - side * 0.62, y + 1.42, z), 0.05);
                for (double dx : new double[] {-0.44, 0.36}) for (double dz : new double[] {-0.38, 0.3}) below.box(Mat.METAL, Mat.METAL, x + dx, y + 1.85, z + dz, x + dx + 0.08, y + 1.9, z + dz + 0.08);
                proud(below, Mat.ENGINE, false, x - side * 0.9, -side * 0.05, z + 0.56, z + 0.64, y + 0.2, y + 1.38);
            }
            solid(x - 0.6, y + 1.4, -20.3, x + 0.6, y + 2, -13.3);
            below.beam(Mat.COPPER, p(x - side * 0.66, y + 1.46, -20.3), p(x - side * 0.66, y + 1.46, -13), 0.09);   // fuel rail
            pipe(Mat.LAGGING, 0.2, p(x + side * 0.85, y + 1.9, -13.4), p(x + side * 0.85, y + 1.9, -20.4), p(x, y + 2.05, -21.2));
            below.cylinder(Mat.HAZARD, Mat.METAL, p(x, y + 0.8, -12.6), p(x, y + 0.8, -12.4), 0.6, 12, false);
            sideSign(Mat.GAUGES, x - side * 0.94, y + 0.75, -13.05, 0.6, 0.45, -side);
            // Gearbox, and the shaft under a cover one has to step over
            block(below, Mat.ENGINE, Mat.STEEL, x - 0.55, y, -21.3, x + 0.55, y + 1.2, -20.6);
            block(below, Mat.RUST, Mat.HAZARD, x - 0.3, y, -24, x + 0.3, y + 0.2, -21.3);
            // Generators and fuel against the hull
            double g = side * 4.2;
            block(below, Mat.YELLOW, Mat.YELLOW, g - 0.6, y, -15.6, g + 0.6, y + 1.4, -14);
            below.cylinder(Mat.BIN, Mat.BLACK, p(g, y + 0.75, -14), p(g, y + 0.75, -12.7), 0.5, 10, false);
            solid(g - 0.5, y, -14, g + 0.5, y + 1.25, -12.7);
            sideSign(Mat.HIGH_VOLTAGE, g - side * 0.62, y + 0.6, -14.8, 0.5, 0.5, -side);
            for (double z : new double[] {-23.1, -18.2, -16.9}) {
                if (side < 0 && z < -17) continue;   // foot of the stairs
                below.cylinder(Mat.FIRE, Mat.CAP, p(side * 4.2, y, z), p(side * 4.2, y + 2, z), 0.58, 10, false);
                solid(side * 4.2 - 0.5, y, z - 0.5, side * 4.2 + 0.5, y + 2, z + 0.5);
            }
            // Pipes at head height
            for (double x1 : new double[] {3, 3.3}) pipe(x1 > 3.1 ? Mat.COPPER : Mat.PIPE, 0.09, p(side * x1, y + 2.05, side < 0 ? -17.3 : -23.9), p(side * x1, y + 2.05, -10.05));
            pipe(Mat.COPPER, 0.08, p(side * 0.42, y + 2.1, -23.9), p(side * 0.42, y + 2.1, -10.05));
        }
        pump(-4, y, -11.4);
        name("pump");
        // The handle everybody hates
        below.beam(Mat.YELLOW, p(-3.6, y + 0.9, -11), p(-3.2, y + 1.5, -11), 0.08);
        below.beam(Mat.YELLOW, p(-3.2, y + 1.5, -11.3), p(-3.2, y + 1.5, -10.7), 0.09);
        // Air under pressure, for whoever goes down to look at the hull: a bottle, its valve, and a socket for the hose
        below.cylinder(Mat.YELLOW, Mat.METAL, p(1.76, y, -10.4), p(1.76, y + 1.45, -10.4), 0.23, 10, false);
        below.cylinder(Mat.HAZARD, Mat.HAZARD, p(1.76, y + 1.02, -10.4), p(1.76, y + 1.2, -10.4), 0.236, 10, false);
        below.cylinder(Mat.METAL, Mat.METAL, p(1.76, y + 1.45, -10.4), p(1.76, y + 1.6, -10.4), 0.09, 8, false);
        for (P[] l : new P[][] {{p(1.76, y + 1.56, -10.4), p(1.2, y + 1.56, -10.26)}, {p(1.2, y + 1.6, -10.26), p(1.2, y + 1.06, -10.26)}}) below.cylinder(Mat.COPPER, Mat.COPPER, l[0], l[1], 0.045, 8, false);
        below.cylinder(Mat.METAL, Mat.BLACK, p(1.2, y + 1.12, -10.42), p(1.2, y + 1.12, -10.2), 0.075, 8, false);
        below.cylinder(Mat.METAL, Mat.METAL, p(1.2, y + 1.4, -10.4), p(1.2, y + 1.4, -10.26), 0.025, 6, false);
        below.cylinder(Mat.FIRE, Mat.FIRE, p(1.2, y + 1.4, -10.43), p(1.2, y + 1.4, -10.39), 0.14, 10, false);
        block(below, Mat.STEEL, Mat.STEEL, 1.02, y + 0.9, -10.2, 1.38, y + 1.72, ENGINE_BULKHEAD - 0.1);
        sign(Mat.GAUGES, 1.42, y + 1.75, ENGINE_BULKHEAD - 0.125, 0.55, 0.3, -1);
        solid(0.98, y, -10.62, 2, y + 1.72, -10.12);
        name(Mergulhador.VALVE);
        // Control room above: the desk
        double t = TWEEN;
        block(below, Mat.CONSOLE, Mat.DIALS, 3.2, t, -15.2, 4.05, t + 1, -11.4);
        name("desk");
        for (double z : new double[] {-14.5, -13.3, -12.1}) sideSign(Mat.GAUGES, 3.18, t + 0.15, z, 1.1, 0.75, -1);
        for (double z : new double[] {-14.6, -12}) sideSign(z < -13 ? Mat.ACCIDENTS : Mat.SWITCHES, 4.08, t + 1.1, z, 0.95, 0.95, -1);
        chair(below, 2.15, t, -13.3, 1, 2);
        locker(0.85, t, -16.35, 1.5, -15.7, 1);
        // Workshop at the foot of the stairs, lockers across the passage
        block(below, Mat.TIMBER, Mat.TIMBER, 0.85, t, -23.95, 4.05, t + 0.95, -23.3);
        below.box(Mat.BLACK, Mat.METAL, 1.6, t + 0.95, -23.8, 2.1, t + 1.2, -23.45);
        for (double x = -4.05; x < -1.5; x += 0.8) locker(x, t, -23.95, x + 0.75, -23.4, 2);
        for (double h : new double[] {0, 0.45, 0.9}) block(below, Mat.CRATE_RED, Mat.CRATE_RED, -2.2, t + h, -20, -1.1, t + h + 0.42, -19);
        // The passage: pipes and cables at the ceiling, a fire extinguisher
        pipe(Mat.COPPER, 0.08, p(0.45, t + 2.1, -23.9), p(0.45, t + 2.1, -10.05));
        pipe(Mat.PIPE, 0.1, p(-0.45, t + 2.08, -23.9), p(-0.45, t + 2.08, -10.05));
        sign(Mat.HIGH_VOLTAGE, -2.3, t + 1, ENGINE_BULKHEAD - 0.12, 0.7, 0.7, -1);
        hook(below, 1, -23.97, 0);
    }

    /** What an extinguisher hangs from, on the wall there: across x, or, with a side, across z. */
    private void hook(Mesh mesh, int i, double wall, int side) {
        P at = EXTINGUISHERS.get(i);
        solid(at.x - 0.12, at.y - 0.05, at.z - 0.12, at.x + 0.12, at.y + 0.6, at.z + 0.12);
        name(Fogo.HOOK + i);
        // A pale board with a shelf, so that the place is found when it is empty, too
        if (side != 0) {
            mesh.box(Mat.PILLOW, Mat.PILLOW, wall, at.y - 0.1, at.z - 0.16, wall + 0.02, at.y + 0.72, at.z + 0.16);
            mesh.box(Mat.METAL, Mat.METAL, wall, at.y - 0.04, at.z - 0.1, at.x + 0.09, at.y - 0.005, at.z + 0.1);
        } else {
            mesh.box(Mat.PILLOW, Mat.PILLOW, at.x - 0.16, at.y - 0.1, wall, at.x + 0.16, at.y + 0.72, wall + 0.02);
            mesh.box(Mat.METAL, Mat.METAL, at.x - 0.1, at.y - 0.04, wall, at.x + 0.1, at.y - 0.005, at.z + 0.09);
        }
    }

    private void buildWaterRoom() {
        double y = LOWER;
        // Four sand filters in a row, shoulder to shoulder
        for (int i = 0; i < 4; i++) {
            double z = -9.1 + i * 1.35, x = 1.35;
            below.cylinder(Mat.FILTER, Mat.PAINT, p(x, y + 0.2, z), p(x, y + 1.7, z), 0.56, 12, false);
            below.cylinder(Mat.CAP, Mat.METAL, p(x, y + 1.7, z), p(x, y + 1.82, z), 0.3, 8, false);
            for (double d : new double[] {-0.35, 0.35}) below.beam(Mat.METAL, p(x + d, y, z), p(x + d, y + 0.3, z), 0.12);
            solid(x - 0.53, y, z - 0.53, x + 0.53, y + 1.85, z + 0.53);
            name("filter" + i);
            sideSign(Mat.NUMBERS, x - 0.58, y + 1.2, z, 0.38, 0.38, -1);
            number(i + 1);
            sideSign(Mat.GAUGES, x - 0.58, y + 0.75, z, 0.4, 0.32, -1);
            pipe(Mat.COPPER, 0.08, p(x + 0.3, y + 1.75, z), p(x + 0.3, y + 2.05, z), p(2.1, y + 2.05, z));
        }
        pipe(Mat.COPPER, 0.12, p(2.05, y + 2.03, -9.9), p(2.05, y + 2.03, -4.1));
        // Desalinator: membranes in white tubes on a rack
        for (double z : new double[] {-9.6, -6.6}) below.beam(Mat.RUST, p(-1.45, y, z), p(-1.45, y + 2.15, z), 0.14);
        for (int row = 0; row < 5; row++) for (double x : new double[] {-1.75, -1.15}) {
            pipe(Mat.PIPE, 0.16, p(x, y + 0.3 + row * 0.42, -9.8), p(x, y + 0.3 + row * 0.42, -6.4));
        }
        solid(-2.15, y, -9.8, -0.95, y + 2.2, -6.4);
        block(below, Mat.PAINT, Mat.PAINT, -2.15, y, -6.2, -0.95, y + 1.9, -4.2);   // fresh water tank
        sideSign(Mat.WATER_SIGN, -0.93, y + 0.6, -5.2, 0.9, 0.9, 1);
        sign(Mat.WATER_SIGN, -1.5, y + 0.9, ENGINE_BULKHEAD - 0.12, 0.7, 0.7, -1);
    }

    private void buildElectrical() {
        double y = TWEEN;
        // The way forward leads between the switchboards, up to the ceiling on both sides
        for (int i = 0; i < 10; i++) {
            int side = i < 5 ? 1 : -1;
            double z = ENGINE_BULKHEAD + 0.1 + i % 5 * 1.16, x = side * 0.7;
            block(below, Mat.PAINT, Mat.METAL, Math.min(x, side * 1.5), y, z, Math.max(x, side * 1.5), y + 2.19, z + 1.15);
            name("breaker" + (i + 1));
            sideSign(Mat.SWITCHES, x - side * 0.02, y + 0.1, z + 0.575, 1, 1.5, -side);
            sideSign(Mat.NUMBERS, x - side * 0.02, y + 1.66, z + 0.575, 0.44, 0.44, -side);
            number(i + 1);
            // Frame around the switches, a hood over them, and the big lever
            double lip = x - side * 0.04;
            for (double e : new double[] {z + 0.02, z + 1.08}) below.box(Mat.METAL, Mat.METAL, Math.min(x, lip), y + 0.05, e, Math.max(x, lip), y + 2.15, e + 0.05);
            for (double h : new double[] {0.04, 1.6, 2.13}) below.box(Mat.METAL, Mat.METAL, Math.min(x, lip), y + h, z + 0.07, Math.max(x, lip), y + h + 0.05, z + 1.08);
            below.box(Mat.BLACK, Mat.BLACK, Math.min(x, x - side * 0.05), y + 1.72, z + 0.84, Math.max(x, x - side * 0.05), y + 2.02, z + 0.98);
            below.beam(Mat.BUOY, p(x - side * 0.04, y + 1.85, z + 0.91), p(x - side * 0.09, y + 1.99, z + 0.91), 0.045);
        }
        below.box(Mat.BLACK, Mat.BLACK, -0.55, y, -9.8, 0.55, y + 0.03, -4.2);   // rubber mat
        for (double x : new double[] {-0.4, 0.4}) below.beam(x > 0 ? Mat.BUOY : Mat.BLACK, p(x, y + 2.135, -9.95), p(x, y + 2.135, -4.05), 0.12);
        // Transformer with cooling fins, in its own closet over the engines
        block(below, Mat.ENGINE, Mat.STEEL, -3.8, y, -15.2, -2.4, y + 1.35, -13.3);
        name("transformer");
        for (double z = -15; z < -13.4; z += 0.3) below.box(Mat.METAL, Mat.METAL, -4, y + 0.2, z, -2.25, y + 1.15, z + 0.1);
        for (double z : new double[] {-14.9, -14.4, -13.9}) below.cylinder(Mat.BUOY, Mat.COPPER, p(-3.3, y + 1.35, z), p(-3.3, y + 1.75, z), 0.11, 6, false);
        sign(Mat.HIGH_VOLTAGE, -3.1, y + 0.4, -13.28, 0.7, 0.7, 1);
        // Batteries
        for (double h : new double[] {0.1, 0.85}) {
            block(below, Mat.METAL, Mat.METAL, -4.05, y + h - 0.1, -12.8, -3.2, y + h, -10.2);
            for (int i = 0; i < 5; i++) below.box(Mat.BATTERY, Mat.BLACK, -4, y + h, -12.75 + i * 0.52, -3.25, y + h + 0.5, -12.32 + i * 0.52);
        }
        solid(-4.05, y, -12.8, -3.2, y + 1.35, -10.2);
        sign(Mat.HIGH_VOLTAGE, 1.6, y + 1, FISH_BULKHEAD + 0.12, 0.7, 0.7, 1);
    }

    private void buildFactory() {
        double y = TWEEN;
        // Conveyor to port, gutting tables to starboard, one lane between them
        for (double z = -3.4; z < 8; z += 2.2) for (double x : new double[] {0.9, 1.7}) below.beam(Mat.METAL, p(x, y, z), p(x, y + 0.8, z), 0.1);
        // It begins under the hatch, where it can be reached into, and ends at a chute that goes through the floor into the tank
        block(below, Mat.METAL, Mat.BELT, 0.75, y + 0.7, -3.8, 1.85, y + 0.92, -1.4);
        name(Cooler.BOX + 3);
        block(below, Mat.METAL, Mat.BELT, 0.75, y + 0.7, -1.4, 1.85, y + 0.92, BELT_END);
        for (double x : new double[] {0.72, 1.8}) {
            below.box(Mat.CAP, Mat.CAP, x, y + 0.92, -1.4, x + 0.07, y + 1.08, BELT_END);
            below.box(Mat.STEEL, Mat.HAZARD, x, y + 0.92, -3.8, x + 0.07, y + 1.22, -1.4);
            for (double z = -3.5; z < BELT_END; z += 0.7) below.cylinder(Mat.METAL, Mat.METAL, p(x < 1 ? 0.7 : 1.83, y + 0.8, z), p(x < 1 ? 0.76 : 1.89, y + 0.8, z), 0.05, 6, false);
        }
        for (double z : new double[] {-3.8, BELT_END}) below.cylinder(Mat.BLACK, Mat.METAL, p(0.78, y + 0.81, z), p(1.82, y + 0.81, z), 0.11, 10, false);
        P hopper = p(1.3, y + 0.3, 9.25);
        double[][] foot = corners(0.32, 0.27, 0.08), mouth = corners(0.62, 0.42, 0.1);
        for (int i = 0; i < 8; i++) {
            int k = (i + 1) % 8;
            P a = p(1.3 + foot[i][0], y, 9.25 + foot[i][1]), b = p(1.3 + foot[k][0], y, 9.25 + foot[k][1]), c = p(1.3 + mouth[k][0], y + 0.78, 9.25 + mouth[k][1]), d = p(1.3 + mouth[i][0], y + 0.78, 9.25 + mouth[i][1]);
            facing(below, Mat.STEEL, hopper, a, b, c, d);
            P far = p(1.3 + (mouth[i][0] + mouth[k][0]) * 3, y + 0.5, 9.25 + (mouth[i][1] + mouth[k][1]) * 3);
            facing(below, Mat.METAL, far, a, b, c, d);
        }
        below.face(Mat.BLACK, p(0.95, y + 0.03, 9.55), p(1.65, y + 0.03, 9.55), p(1.65, y + 0.03, 8.95), p(0.95, y + 0.03, 8.95));
        P[] lip = new P[8];
        for (int i = 0; i < 8; i++) lip[i] = p(1.3 + mouth[i][0], y + 0.78, 9.25 + mouth[i][1]);
        below.bar(Mat.HAZARD, 0.045, 6, true, lip);
        solid(0.68, y, 8.83, 1.92, y + 0.82, 9.67);
        for (double z : new double[] {-3.6, 0.2, 4}) {
            block(below, Mat.METAL, Mat.STEEL, -2, y + 0.75, z, -0.75, y + 0.9, z + 3);
            for (double x : new double[] {-2, -0.85}) for (double d : new double[] {0.15, 2.85}) below.beam(Mat.METAL, p(x, y, z + d), p(x, y + 0.8, z + d), 0.1);
            below.box(Mat.FISH, Mat.FISH, -1.9, y + 0.9, z + 0.3, -1.2, y + 1, z + 1.3);
            below.box(Mat.TIMBER, Mat.TIMBER, -1.5, y + 0.9, z + 1.7, -0.9, y + 0.95, z + 2.5);
        }
        // Bins to the ceiling behind both
        for (int side = -1; side <= 1; side += 2) for (double z = -3.7; z < (side > 0 ? 8.4 : 7.4); z += 1.1) {
            int high = 3 + (int) Math.floorMod(Math.round(z * 7), 3L);
            double x0 = side > 0 ? 2.05 : -3.05;
            for (int i = 0; i < high; i++) tub(below, (i + side) % 2 == 0 ? Mat.BIN : Mat.CRATE_RED, x0, y + i * 0.42, z, x0 + 1, y + i * 0.42 + 0.38, z + 1);
            solid(x0, y, z, x0 + 1, y + high * 0.42, z + 1);
        }
        block(below, Mat.PAINT, Mat.PAINT, -3.05, y, 8.6, -1.2, y + 1.9, 10);   // the freezer of the tank below
        name(Cooler.FREEZER);
        for (int i = 0; i < 5; i++) below.box(Mat.METAL, Mat.METAL, -1.2, y + 0.2 + i * 0.12, 8.75, -1.15, y + 0.26 + i * 0.12, 9.85);   // vents
        for (double z : new double[] {8.75, 8.95}) below.beam(Mat.COPPER, p(-1.5, y + 1.9, z), p(-1.5, y + 2.19, z), 0.09);
        sideSign(Mat.GAUGES, -1.18, y + 1, 9.3, 0.9, 0.5, 1);
        pipe(Mat.COPPER, 0.09, p(0.45, y + 2.19, HATCH_TO + 0.2), p(0.45, y + 2.08, HATCH_TO + 0.2), p(0.45, y + 2.08, 19.8));
        pipe(Mat.PIPE, 0.1, p(-0.45, y + 2.19, HATCH_TO + 0.2), p(-0.45, y + 2.08, HATCH_TO + 0.2), p(-0.45, y + 2.08, 10.8));
        for (int i = 0; i < 4; i++) tub(below, i % 2 == 0 ? Mat.BIN : Mat.CRATE_RED, 1.2, y + i * 0.42, 17.6, 2.8, y + i * 0.42 + 0.38, 19.4);
        for (int side = -1; side <= 1; side += 2) sideSign(Mat.PORTHOLE, side * 3.08, y + 1, 16.3, 0.7, 0.7, -side);
    }

    private void buildHold() {
        double y = LOWER;
        // Pens of boards full of fish on ice up to the chest, and a crawl of a passage in the middle
        for (int side = -1; side <= 1; side += 2) {
            for (double z : new double[] {-3.8, 0.4, 4.6}) {
                if (side > 0 && z > 4) continue;   // the tank
                double x0 = side * 0.65, x1 = side * 3.1, a = Math.min(x0, x1), b = Math.max(x0, x1), h = z < 0 ? 1.3 : z < 2 ? 1 : 0.7;
                block(below, Mat.TIMBER, Mat.TIMBER, side > 0 ? a : b - 0.15, y, z, side > 0 ? a + 0.15 : b, y + 1.45, z + 4);
                for (double w : new double[] {z, z + 3.85}) block(below, Mat.TIMBER, Mat.TIMBER, side > 0 ? a + 0.15 : a, y, w, side > 0 ? b : b - 0.15, y + 2.15, w + 0.15);
                block(below, Mat.ICE, z > 3 ? Mat.ICE : Mat.FISH, a + (side > 0 ? 0.15 : 0), y, z + 0.15, b - (side > 0 ? 0 : 0.15), y + h, z + 3.85);
            }
            for (double z : new double[] {9.2, 14.6, 16, 17.4}) {
                if (side > 0 && z < 17) continue;   // stairs
                for (int i = 0; i < 4; i++) tub(below, i % 2 == 0 ? Mat.BIN : Mat.CRATE_RED, side > 0 ? 1 : -3.05, y + i * 0.5, z, side > 0 ? 3.05 : -1, y + i * 0.5 + 0.46, z + 1.3);
            }
            pipe(Mat.PIPE, 0.09, p(side * 0.5, y + 2.08, -3.8), p(side * 0.5, y + 2.08, 19.8));
        }
        // Where the catch is kept: a cold tank against the wall, its front half open under a lid, the fish inside rise with the cargo
        double x0 = 0.76, x1 = 3.1, z0 = 4.65, z1 = 8.55, top = y + 1.15;
        solid(x0, y, z0, x1, top, z1);
        name("crate");
        below.box(Mat.COLD, Mat.CAP, x0, y, z0, x0 + 0.12, top, z1);
        for (double z : new double[] {z0, z1 - 0.12}) below.box(Mat.COLD, Mat.CAP, x0 + 0.12, y, z, x1, top, z + 0.12);
        below.box(Mat.COLD, Mat.CAP, 1.8, y + 0.1, z0 + 0.12, x1, top, z1 - 0.12);
        below.box(Mat.ICE, Mat.ICE, x0 + 0.12, y, z0 + 0.12, x1, y + 0.1, z1 - 0.12);
        for (double h : new double[] {0.1, 0.98}) below.box(Mat.METAL, Mat.METAL, x0 - 0.035, y + h, z0 - 0.03, x0, y + h + 0.08, z1 + 0.03);
        for (double z : new double[] {z0 + 0.02, (z0 + z1) / 2, z1 - 0.02}) below.bar(Mat.METAL, 0.045, 8, false, p(x0 - 0.02, y, z), p(x0 - 0.02, top - 0.05, z));
        sideSign(Mat.GAUGES, x0 - 0.045, y + 0.42, 5.5, 0.9, 0.46, -1);
        for (double z : new double[] {5.3, 6.6, 7.9}) below.cylinder(Mat.METAL, Mat.METAL, p(1.8, top + 0.02, z - 0.12), p(1.8, top + 0.02, z + 0.12), 0.045, 8, false);
        // The cold comes down from the freezer in the factory
        for (double d : new double[] {0, 0.22}) {
            pipe(Mat.COPPER, 0.06, p(-1.5, y + 2.19, 8.72 + d), p(-1.5, y + 1.98, 8.72 + d), p(2.3 + d, y + 1.98, 8.72 + d), p(2.3 + d, y + 1.98, 8.2), p(2.3 + d, top, 8.2));
        }
        below.box(Mat.CAP, Mat.CAP, 2.1, top, 7.95, 2.75, top + 0.16, 8.4);
        // The chute from the conveyor: down behind the cold pipes and into the end of the tank
        below.tube(Mat.STEEL, null, new double[] {0.27}, 10, false, 2, 0.8, List.of(p(1.3, y + 2.25, 9.3), p(1.3, y + 1.15, 9.3), p(1.3, y + 0.9, 9.22), p(1.3, y + 0.72, 9.02), p(1.3, y + 0.66, 8.8), p(1.3, y + 0.66, z1 - 0.02)));
        for (double h : new double[] {1.25, 2.08}) below.cylinder(Mat.RUST, Mat.RUST, p(1.3, y + h, 9.3), p(1.3, y + h + 0.08, 9.3), 0.33, 10, false);
        below.cylinder(Mat.RUST, Mat.RUST, p(1.3, y + 0.66, z1), p(1.3, y + 0.66, z1 + 0.08), 0.35, 10, false);
        solid(1.0, y + 0.35, z1, 1.6, y + 2.2, 9.6);
    }

    private void buildPlumbing() {
        onto = below;
        // Worn valves, one per part of the hull, on pipes that bring sea water in
        double y = LOWER;
        for (int i = 0; i < LEAKS.size(); i++) {
            P at = LEAKS.get(i).at, out = LEAKS.get(i).out, back = at.sub(out.mul(0.26)), wide = new P(Math.abs(out.z), 0, Math.abs(out.x));
            below.cylinder(Mat.RUST, Mat.METAL, back, at.sub(out.mul(0.05)), 0.24, 8, false);
            below.cylinder(Mat.METAL, Mat.RUST, at.sub(out.mul(0.12)), at, 0.31, 8, false);
            pipe(Mat.PIPE, 0.12, p(back.x, y, back.z).add(out.mul(0.1)), p(back.x, y + 0.95, back.z).add(out.mul(0.1)));
            solid(at.x - 0.13 * Math.abs(out.x) - wide.x * 0.35, at.y - 0.35, at.z - 0.13 * Math.abs(out.z) - wide.z * 0.35,
                at.x + 0.13 * Math.abs(out.x) + wide.x * 0.35, at.y + 0.35, at.z + 0.13 * Math.abs(out.z) + wide.z * 0.35);
            name("leak" + i);
        }
        // Plates against the wall of the stores, waiting for the next hole
        double a = DECK;
        solid(0.8, a, -22.8, 1.06, a + 1.15, -21.05);
        name("plates");
        for (int i = 0; i < 3; i++) house.box(Mat.PATCH, Mat.RUST, 0.81 + i * 0.08, a + 0.03, -22.75 + i * 0.05, 0.87 + i * 0.08, a + 1.15 - i * 0.04, -21.1 + i * 0.03);
        // The plate in someone's hands, along z; and one block of jet, along z too
        plate.box(Mat.PATCH, Mat.RUST, -0.04, -0.5, -0.85, 0.04, 0.5, 0.85);
        for (double z : new double[] {-0.75, 0.75}) plate.box(Mat.HAZARD, Mat.HAZARD, -0.05, -0.51, z - 0.1 + Math.signum(z) * 0.01, 0.05, 0.51, z + 0.1 + Math.signum(z) * 0.01);
        jet.prism(Mat.JET, Mat.JET, p(0, 0, 0), p(0, 0, 1), 0.13, 6, false, 0);
        jet.quads.subList(6, jet.quads.size()).clear();   // open at both ends
    }

    /** The water in the lowest rooms, so high above their floor. It is thick with oil and rust: nothing shows through. */
    public static Mesh flood(double level, double time) {
        Mesh mesh = new Mesh();
        int frame = (int) Math.floorMod((long) (time / 5), 4L);
        for (int z = (int) HOLD_AFT; z < HOLD_FORE; z++) {
            double w = Math.min(inner(z, LOWER), inner(z + 1, LOWER));
            for (int x = (int) -Math.ceil(w); x < w; x++) {
                double x0 = Math.max(x, -w), x1 = Math.min(x + 1, w), u = (x & 1) / 2.0, v = (z & 1) / 2.0;
                mesh.put(Mat.FLOOD, Mat.FLOOD.slot() + frame, swell(x0, z + 1, level, time), swell(x1, z + 1, level, time), swell(x1, z, level, time), swell(x0, z, level, time), u + (x0 - x) / 2, v, u + (x1 - x) / 2, v + 0.5);
            }
        }
        return mesh;
    }

    private static P swell(double x, double z, double level, double time) {
        double slosh = Math.min(level * 0.3, 0.05);
        return new P(x, LOWER + level + slosh * (Math.sin(time * 0.09 + z * 0.8) * 0.6 + Math.sin(time * 0.13 + x * 1.7 - z * 0.5) * 0.4), z);
    }

    // ---- everything that should have been repaired years ago ----

    /** Stain lying on a floor. */
    private static void spill(Mesh mesh, Mat m, double x, double y, double z, double size) {
        double h = size / 2, t = y + 0.02;
        mesh.fit(m, p(x - h, t, z + h), p(x + h, t, z + h), p(x + h, t, z - h), p(x - h, t, z - h));
    }

    /** Paper pinned to a wall of the house: a whole one, so no door or corner cuts it. */
    private void note(int n, boolean alongX, double wall, double at, double y, int facing) {
        double t = wall + facing * 0.012, u = n % 2 / 2.0, v = n / 2 / 2.0, l = alongX == facing > 0 ? at - 0.5 : at + 0.5, r = 2 * at - l;
        P a = alongX ? p(l, y, t) : p(t, y, l), b = alongX ? p(r, y, t) : p(t, y, r);
        house.put(Mat.NOTES, Mat.NOTES.slot(), a, b, p(b.x, y + 1, b.z), p(a.x, y + 1, a.z), u, v, u + 0.5, v + 0.5);
    }

    private static void bucket(Mesh mesh, double x, double y, double z) {
        mesh.cylinder(Mat.METAL, Mat.WATER, p(x, y, z), p(x, y + 0.28, z), 0.15, 8, false);
    }

    /** Timbers wedged under a ceiling that gives way. Against the walls: nobody has to go around them. */
    private static void prop(Mesh mesh, double half, double y, double top, double z) {
        for (int side = -1; side <= 1; side += 2) mesh.beam(Mat.TIMBER, p(side * half, y, z), p(side * half, top - 0.1, z), 0.13);
        mesh.box(Mat.TIMBER, Mat.TIMBER, -half - 0.05, top - 0.13, z - 0.09, half + 0.05, top - 0.04, z + 0.09);
    }

    private static void wire(Mesh mesh, Mat m, P... points) {
        for (int i = 0; i + 1 < points.length; i++) mesh.beam(m, points[i], points[i + 1], 0.035);
    }

    private void buildWear() {
        double low = TWEEN - PLATE, high = DECK - PLATE;
        // Plates welded over the holes in the hull
        for (double[] w : new double[][] {{1, -16.4, 3.9, 1.5, 1}, {1, -6.4, 4, 1.1, 0.9}, {1, 1.2, 3.8, 1.8, 1.2}, {1, 5.6, 4.2, 0.9, 0.8}, {-1, -17, 4, 1.2, 1}, {-1, -11.4, 3.8, 1.7, 1.2}, {-1, -2.2, 4.1, 1.2, 0.8}, {-1, 5, 3.9, 1.4, 1.1}}) {
            double x = w[0] * WIDTH;
            hull.box(Mat.PATCH, Mat.RUST, Math.min(x, x + w[0] * 0.05) - 0.01, w[2], w[1], Math.max(x, x + w[0] * 0.05) + 0.01, w[2] + w[4], w[1] + w[3]);
        }
        // The name on both bows and across the stern
        for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 6; k++) {
            double z0 = 20.6 + (side < 0 ? k : 5 - k) * 0.85, z1 = z0 + 0.85, off = 0.05, u = k % 2 / 2.0;
            P a = p(side * (halfWidth(z0, 6.2) + off), 6.2, z0), b = p(side * (halfWidth(z1, 6.2) + off), 6.2, z1), c = p(side * (halfWidth(z1, 7.9) + off), 7.9, z1), d = p(side * (halfWidth(z0, 7.9) + off), 7.9, z0);
            if (side < 0) hull.put(Mat.NAME, Mat.NAME.slot() + k / 2, a, b, c, d, u, 0, u + 0.5, 1);
            else hull.put(Mat.NAME, Mat.NAME.slot() + k / 2, b, a, d, c, u, 0, u + 0.5, 1);
        }
        for (int k = 0; k < 3; k++) {
            double x = 2.4 - k * 1.6;
            hull.put(Mat.NAME, Mat.NAME.slot() + k, p(x, 4.2, transom(4.2) - 0.04), p(x - 1.6, 4.2, transom(4.2) - 0.04), p(x - 1.6, 5.8, transom(5.8) - 0.04), p(x, 5.8, transom(5.8) - 0.04), 0, 0, 1, 1);
        }
        // Deck
        spill(hull, Mat.OIL, 3.6, DECK, 3, 1.5);
        spill(hull, Mat.OIL, 0.9, DECK, 5.4, 1.1);
        spill(hull, Mat.PUDDLE, -3.2, DECK, 1.2, 1.9);
        spill(hull, Mat.PUDDLE, 0.4, DECK, 9, 1.5);
        spill(hull, Mat.PUDDLE, -1.2, DECK, 17.6, 1.7);
        hull.cylinder(Mat.TAPE, Mat.TAPE, p(0, DECK + 1.2, 3), p(0, DECK + 1.75, 3), 0.4, 12, false);   // tape around the mast
        for (double z : new double[] {-0.6, 0.6}) hull.beam(Mat.TIMBER, p(1.35, DECK, 3 + z * 0.3), p(0.3, DECK + 2.1, 3 + z * 0.3), 0.14);
        // House
        note(0, true, -15.95, 2.5, DECK + 1.05, 1);
        note(1, false, 0.6, -18.6, DECK + 1, -1);
        note(2, false, -0.6, -20.2, DECK + 1, 1);
        note(3, true, -19.5, 1.9, CABINS + 1, -1);
        note(2, true, -17.1, -2.3, CABINS + 1, -1);
        note(0, false, 0.6, -15, CABINS + 1, -1);
        spill(house, Mat.PUDDLE, 0, DECK + 0.03, -20.6, 1);
        bucket(house, 0.4, DECK, -20.6);
        spill(house, Mat.OIL, -2.7, DECK + 0.03, -14.4, 0.9);
        spill(house, Mat.PUDDLE, 1.5, CABINS + 0.03, -16.3, 1);
        bucket(house, 1.4, CABINS + 0.03, -16.3);
        prop(house, 0.52, CABINS + 0.03, BRIDGE - PLATE - 0.03, -17);
        wire(house, Mat.BLACK, p(1.1, BRIDGE + 2.17, -12.95), p(1.12, BRIDGE + 1.75, -12.95), p(1.4, BRIDGE + 1.6, -13), p(1.6, BRIDGE + 1.42, -13.05));
        // Passage over the engines: propped up, dripping, wires hanging out
        prop(below, 0.52, TWEEN, high, -19.4);
        prop(below, 0.52, TWEEN, high, -15.4);
        spill(below, Mat.PUDDLE, 0, TWEEN, -16.8, 1.05);
        bucket(below, -0.4, TWEEN, -16.8);
        below.cylinder(Mat.TAPE, Mat.TAPE, p(0.45, TWEEN + 2.1, -17.1), p(0.45, TWEEN + 2.1, -16.6), 0.105, 8, false);
        below.cylinder(Mat.TAPE, Mat.TAPE, p(-0.45, TWEEN + 2.08, -13.2), p(-0.45, TWEEN + 2.08, -12.8), 0.125, 8, false);
        wire(below, Mat.BLACK, p(-0.3, high, -11.4), p(-0.42, high - 0.3, -11.3), p(-0.38, high - 0.55, -11.15), p(-0.5, high - 0.75, -11.2));
        wire(below, Mat.COPPER, p(-0.36, high, -11.5), p(-0.5, high - 0.25, -11.5), p(-0.46, high - 0.5, -11.45));
        for (double z : new double[] {-9, -6.8}) wire(below, z < -8 ? Mat.BLACK : Mat.BUOY, p(-0.6, high - 0.06, z), p(-0.2, high - 0.24, z + 0.3), p(0.25, high - 0.2, z + 0.5), p(0.6, high - 0.05, z + 0.9));
        sideSign(Mat.WARNING, -0.575, TWEEN + 1.05, -10.7, 0.6, 0.6, 1);
        // Engine room
        for (double[] w : new double[][] {{0, -19, 0.9}, {0, -14.2, 1}, {3, -11.6, 1.5}, {-2.4, -11.4, 1.3}, {0, -22.6, 1.4}, {3.1, -17.4, 0.9}}) spill(below, Mat.OIL, w[0], LOWER, w[1], w[2]);
        spill(below, Mat.PUDDLE, 0.1, LOWER, -11.2, 1.2);
        for (int side = -1; side <= 1; side += 2) below.cylinder(Mat.TAPE, Mat.TAPE, p(side * 2.3, LOWER + 1.9, side < 0 ? -18 : -15.8), p(side * 2.3, LOWER + 1.9, side < 0 ? -17.4 : -15.4), 0.225, 8, false);
        sideSign(Mat.WARNING, 0.495, LOWER + 0.6, -17.35, 0.5, 0.5, -1);
        // Water room
        spill(below, Mat.PUDDLE, 0.1, LOWER, -7.6, 1.4);
        spill(below, Mat.PUDDLE, -0.2, LOWER, -5, 1);
        bucket(below, 0.62, LOWER, -8.4);
        below.cylinder(Mat.TAPE, Mat.TAPE, p(-1.15, LOWER + 1.14, -8.6), p(-1.15, LOWER + 1.14, -8), 0.205, 8, false);
        // Factory and hold
        spill(below, Mat.PUDDLE, 0, TWEEN, 0.6, 1.3);
        spill(below, Mat.PUDDLE, 0.2, TWEEN, 7.5, 1.2);
        prop(below, 0.55, TWEEN, high, 9.6);
        for (double z : new double[] {0.28, 9.0}) prop(below, 0.53, LOWER, low, z);
        spill(below, Mat.PUDDLE, 0, LOWER, 10.6, 1.2);
        spill(below, Mat.PUDDLE, 0.1, LOWER, 3, 1);
        bucket(below, -0.8, LOWER, 10.9);
    }

    // ---- moving parts ----

    private void buildParts() {
        buildCatch();
        buildAntics();
        buildCarranca();
        buildNight();
        buildDoors();
        ball(redLamp, Mat.RED_LAMP, new P(0, 0, 0), 0.16, 6, 10);
        ball(alarmLamp, Mat.RED_LAMP, new P(0, 0, 0), 0.075, 6, 10);
        ball(greenLamp, Mat.GREEN_LAMP, new P(0, 0, 0), 0.16, 6, 10);
        // Helm wheel, in the xy plane: a wooden rim with a brass ring let into it, eight turned spokes. The one with the rope on it is on top when the rudder is straight
        List<P> rim = new ArrayList<>(), inlay = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            double t = i * Math.PI / 12;
            rim.add(p(Math.cos(t) * 0.45, Math.sin(t) * 0.45, 0));
            inlay.add(p(Math.cos(t) * 0.45, Math.sin(t) * 0.45, -0.042));
        }
        wheel.tube(Mat.HELM, null, new double[] {0.05}, 6, true, 2, 0.2, rim);
        wheel.tube(Mat.BRASS, null, new double[] {0.014}, 4, true, 2, 0.06, inlay);
        double[] out = {0.06, 0.16, 0.22, 0.3, 0.45, 0.5, 0.53, 0.6, 0.66, 0.69}, thick = {0.022, 0.024, 0.034, 0.022, 0.022, 0.018, 0.024, 0.031, 0.027, 0.012};
        for (int i = 0; i < 8; i++) {
            double t = i * Math.PI / 4;
            List<P> way = new ArrayList<>();
            for (double r : out) way.add(p(Math.cos(t) * r, Math.sin(t) * r, 0));
            wheel.tube(Mat.HELM, Mat.HELM, thick, 6, false, 2, 0.1, way);
            if (i == 2) {
                List<P> wound = new ArrayList<>();
                for (int k = 0; k <= 24; k++) wound.add(p(Math.cos(k * Math.PI / 3) * 0.036, 0.55 + k * 0.004, Math.sin(k * Math.PI / 3) * 0.036));
                wheel.rope(0.012, false, wound);
            }
        }
        wheel.cylinder(Mat.HELM, Mat.HELM, p(0, 0, -0.035), p(0, 0, 0.05), 0.12, 12, false);
        wheel.cylinder(Mat.BRASS, Mat.BRASS, p(0, 0, -0.06), p(0, 0, 0.06), 0.075, 10, false);
        // Engine lever, upright
        lever.cylinder(Mat.BRASS, Mat.BRASS, p(-0.165, 0, 0), p(0.165, 0, 0), 0.06, 8, false);
        lever.beam(Mat.METAL, p(0, 0, 0), p(0, 0.4, 0), 0.05);
        lever.cylinder(Mat.RED, Mat.RED, p(-0.13, 0.42, 0), p(0.13, 0.42, 0), 0.05, 10, false);
        // Drum, along z
        drum.cylinder(Mat.BLACK, Mat.METAL, new P(0, 0, -0.75), new P(0, 0, 0.75), 0.34, 10, false);
        List<P> wound = new ArrayList<>();
        for (int i = 0; i <= 110; i++) wound.add(p(Math.cos(i * Math.PI / 5) * 0.385, Math.sin(i * Math.PI / 5) * 0.385, -0.64 + i * 1.28 / 110));
        drum.rope(0.05, false, wound);
        for (double z : new double[] {-0.8, 0.7}) drum.cylinder(Mat.YELLOW, Mat.HAZARD, new P(0, 0, z), new P(0, 0, z + 0.1), 0.56, 14, false);
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI / 7, c = Math.cos(a), s = Math.sin(a);
            drum.beam(Mat.METAL, p(c * 0.54, s * 0.54, -0.75), p(c * 0.62, s * 0.62, -0.75), 0.08);
        }
        radar.box(Mat.CAP, Mat.CAP, -2, 0, -0.15, 2, 0.3, 0.15);
        radar.box(Mat.BUOY, Mat.BUOY, -2, 0.08, 0.15, 2, 0.22, 0.17);
        // One block of rope, hanging down
        thread.tube(Mat.METAL, null, new double[] {0.012}, 3, false, 0.5, 0.5, List.of(p(0, -1, 0), p(0, 0, 0)));
        hose.tube(Mat.BLACK, null, new double[] {0.034}, 5, false, 0.5, 0.5, List.of(p(0, -1, 0), p(0, 0, 0)));
        rope.tube(Mat.ROPE, null, new double[] {0.045}, 6, false, 0.5, 0.5, List.of(p(0, -1, 0), p(0, 0, 0)));
        // Net bag: tied at the top, 2.4 wide, 3 long
        double[][] rings = {{0, 0.08}, {-0.6, 0.55}, {-1.5, 1.15}, {-2.4, 1.2}, {-3, 0.65}};
        for (int r = 0; r + 1 < rings.length; r++) ring(net, Mat.NET, rings[r], rings[r + 1]);
        net.beam(Mat.YELLOW, new P(-1.1, -0.05, 0), new P(1.1, -0.05, 0), 0.15);
        // What is inside of it, scaled by the catch
        double[][] load = {{0, 0.1}, {-0.35, 0.7}, {-1.1, 1.08}, {-1.6, 0.6}, {-1.62, 0.01}};
        for (int r = 0; r + 1 < load.length; r++) ring(catchBall, Mat.FISH, load[r], load[r + 1]);
        ring(catchBall, Mat.FISH, new double[] {0.02, 0.01}, load[0]);
        heap(binFish, 0.46, 1.83, 16, 5);
        heap(boxFish, 0.63, 0.38, 7, 8);
        buildPiles();
    }

    private void buildAntics() {
        Mat[] dirt = {Mat.PUDDLE, Mat.SLIME, Mat.VOMIT};
        for (int i = 0; i < dirt.length; i++) spill(stains.get(i), dirt[i], 0, -0.02, 0, 1);
        // The pan, standing on its origin, and what one sees in it
        pan.cylinder(Mat.METAL, Mat.BLACK, p(0, 0, 0), p(0, 0.3, 0), 0.22, 10, false);
        pan.beam(Mat.BLACK, p(0, 0.24, -0.2), p(0, 0.27, -0.48), 0.05);
        pan.beam(Mat.BLACK, p(0, 0.24, 0.2), p(0, 0.25, 0.3), 0.05);
        Mesh[] dinners = {raw, stew, burnt};
        Mat[] looks = {Mat.FISH, Mat.STEW, Mat.BURNT};
        for (int i = 0; i < 3; i++) dinners[i].cylinder(looks[i], looks[i], p(0, 0.29, 0), p(0, 0.315, 0), 0.19, 10, false);
        // Door leaf, hinged at its origin, shut towards -z
        door.box(Mat.PAINT, Mat.PAINT, -0.03, 0.03, -0.98, 0.03, 2.03, -0.02);
        door.fit(Mat.DOOR, p(0.034, 0.03, -0.02), p(0.034, 0.03, -0.98), p(0.034, 2.03, -0.98), p(0.034, 2.03, -0.02));
        door.fit(Mat.DOOR, p(-0.034, 0.03, -0.98), p(-0.034, 0.03, -0.02), p(-0.034, 2.03, -0.02), p(-0.034, 2.03, -0.98));
        // Gull on its feet, looking to +z; one wing, spread to +x
        gull.box(Mat.FEATHER, Mat.WING, -0.12, 0.15, -0.26, 0.12, 0.36, 0.2);
        gull.box(Mat.FEATHER, Mat.FEATHER, -0.09, 0.2, 0.2, 0.09, 0.34, 0.27);
        gull.box(Mat.FEATHER, Mat.FEATHER, -0.075, 0.33, 0.14, 0.075, 0.5, 0.32);
        gull.box(Mat.YELLOW, Mat.YELLOW, -0.025, 0.37, 0.32, 0.025, 0.425, 0.47);
        gull.box(Mat.WING, Mat.WING, -0.08, 0.28, -0.44, 0.08, 0.32, -0.26);
        for (int s = -1; s <= 1; s += 2) {
            gull.box(Mat.BLACK, Mat.BLACK, s * 0.075 - 0.008, 0.42, 0.23, s * 0.075 + 0.008, 0.455, 0.265);
            gull.beam(Mat.YELLOW, p(s * 0.05, 0, 0.02), p(s * 0.05, 0.16, 0), 0.03);
            gull.box(Mat.YELLOW, Mat.YELLOW, s * 0.05 - 0.035, 0, 0, s * 0.05 + 0.035, 0.015, 0.1);
        }
        wing.box(Mat.FEATHER, Mat.WING, 0, -0.015, -0.14, 0.38, 0.02, 0.13);
        wing.box(Mat.WING, Mat.WING, 0.38, -0.01, -0.13, 0.68, 0.01, 0.07);
    }

    /** Along z, its head at +z, as long as the plate. And the lid of the crate, which hangs on hinges at the rail side. */
    /** A lifebuoy lying flat around its origin: white, with four orange bands. */
    private void buildRing() {
        int n = 16, m = 8;
        double wide = 0.36, thick = 0.12;
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
            P[] p = new P[4];
            for (int k = 0; k < 4; k++) {
                double a = (i + (k == 1 || k == 2 ? 1 : 0)) * 2 * Math.PI / n, b = (j + (k > 1 ? 1 : 0)) * 2 * Math.PI / m, r = wide + thick * Math.cos(b);
                p[k] = new P(-Math.cos(a) * r, thick * Math.sin(b), Math.sin(a) * r);
            }
            ring.fit(i % 4 == 0 ? Mat.BUOY : Mat.PILLOW, p[0], p[1], p[2], p[3]);
        }
        // The line around it to hold on to
        List<P> line = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            double a = (i * 22.5 + 11.25) * Math.PI / 180, r = wide + thick + (i % 4 == 0 ? 0.005 : i % 4 == 2 ? 0.065 : 0.045);
            line.add(new P(-Math.cos(a) * r, 0, Math.sin(a) * r));
        }
        ring.rope(0.018, true, line);
    }

    /** Nearly a door like the others: but it has hinges on both sides, and a seam down the middle. The wall is at z 0. */
    private void buildMimic() {
        double top = ImitadorBody.HIGH, w = ImitadorBody.WIDE;
        for (int i = 0; i < 4; i++) {
            Mesh m = mimic.get(i);
            int side = i % 2 == 0 ? 1 : -1;
            boolean steel = i > 1;
            double free = -side * w, f = 0.092;
            m.box(Mat.PAINT, Mat.PAINT, Math.min(0, free), 0.05, 0.05, Math.max(0, free), top, 0.09);
            P[] q = side > 0 ? new P[] {p(free, 0.05, f), p(0, 0.05, f), p(0, top, f), p(free, top, f)} : new P[] {p(0, 0.05, f), p(free, 0.05, f), p(free, top, f), p(0, top, f)};
            double u = side > 0 ? 0.5 : 0;
            m.put(Mat.DOOR, Mat.DOOR.slot(), q[3], q[2], q[1], q[0], u, 0, u + 0.5, 1);
            m.beam(Mat.METAL, p(-side * 0.03, 0.06, f), p(-side * 0.03, top, f), 0.05);
            for (double y : new double[] {0.08, top - 0.02}) m.beam(Mat.METAL, p(-side * 0.05, y, f), p(free, y, f), 0.045);
            if (steel) for (double y : new double[] {0.45, 1.87}) m.beam(Mat.METAL, p(-side * 0.05, y, f), p(free, y, f), 0.05);
            for (double y : new double[] {0.3, 1.02, 1.74}) m.cylinder(Mat.METAL, Mat.METAL, p(0, y - 0.07, 0.08), p(0, y + 0.07, 0.08), 0.045, 8, false);
        }
        for (int s = -1; s <= 1; s += 2) mimicFrame.box(Mat.BEAM, Mat.BEAM, s > 0 ? w : -w - 0.09, 0, 0, s > 0 ? w + 0.09 : -w, top + 0.1, 0.07);
        mimicFrame.box(Mat.BEAM, Mat.BEAM, -w, top + 0.01, 0, w, top + 0.1, 0.07);
    }

    private void buildFreight() {
        crate(box, -0.5, 0, -0.5, 1);
        solids.removeLast();
        // Straps with a buckle over it, hooked to the deck
        for (int s = -1; s <= 1; s += 2) {
            double z = s * 0.24;
            boxTies.box(Mat.YELLOW, Mat.YELLOW, -0.515, 0, z - 0.045, 0.515, 1.015, z + 0.045);
            boxTies.box(Mat.METAL, Mat.METAL, 0.51, 0.55, z - 0.07, 0.55, 0.72, z + 0.07);
            for (int k = -1; k <= 1; k += 2) boxTies.box(Mat.METAL, Mat.METAL, k * 0.56 - 0.05, 0, z - 0.06, k * 0.56 + 0.05, 0.05, z + 0.06);
        }
        P low = new P(0, 0.02, 0), high = new P(0, 0.93, 0);
        barrel.cylinder(Mat.BIN, Mat.METAL, low, high, 0.335, 9, false);
        // Rims and hoops, and the bung
        for (double y : new double[] {0, 0.3, 0.6, 0.9}) barrel.cylinder(y == 0.3 || y == 0.6 ? Mat.BIN : Mat.RUST, Mat.RUST, new P(0, y, 0), new P(0, y + 0.05, 0), 0.36, 9, false);
        barrel.box(Mat.YELLOW, Mat.YELLOW, 0.12, 0.93, -0.05, 0.22, 0.975, 0.05);
        for (int s = -1; s <= 1; s += 2) {
            barrelTies.rope(0.022, p(-0.5, 0.02, s * 0.3), p(-0.36, 0.4, s * 0.2), p(-0.25, 0.97, s * 0.1), p(0, 0.99, 0), p(0.25, 0.97, -s * 0.1), p(0.36, 0.4, -s * 0.2), p(0.5, 0.02, -s * 0.3));
            for (int k = -1; k <= 1; k += 2) barrelTies.box(Mat.METAL, Mat.METAL, k * 0.5 - 0.05, 0, s * 0.3 - 0.05, k * 0.5 + 0.05, 0.05, s * 0.3 + 0.05);
        }
    }

    /** Standing on its origin, looking along +z: a carved post with a beast's head, off the bow of some river boat. */
    private void buildCarranca() {
        Mesh m = carranca;
        m.box(Mat.BEAM, Mat.BEAM, -0.3, 0, -0.3, 0.3, 0.14, 0.3);
        m.box(Mat.TIMBER, Mat.TIMBER, -0.2, 0.14, -0.2, 0.2, 1, 0.16);
        m.box(Mat.CRATE_RED, Mat.CRATE_RED, -0.23, 0.5, -0.23, 0.23, 0.62, 0.19);
        // Hair down the back and around the head
        m.box(Mat.MANE, Mat.MANE, -0.27, 0.62, -0.36, 0.27, 1.82, -0.14);
        for (int s = -1; s <= 1; s += 2) {
            m.box(Mat.MANE, Mat.MANE, Math.min(s * 0.32, s * 0.42), 0.8, -0.3, Math.max(s * 0.32, s * 0.42), 1.74, 0.08);
            m.beam(Mat.BEAM, new P(s * 0.24, 1.7, 0), new P(s * 0.36, 1.98, -0.06), 0.1);   // ears
            m.beam(Mat.MANE, new P(s * 0.05, 1.53, 0.35), new P(s * 0.31, 1.64, 0.33), 0.07);   // brows
            m.beam(Mat.CAP, new P(s * 0.13, 1.08, 0.4), new P(s * 0.13, 1.2, 0.42), 0.05);   // fangs
        }
        m.box(Mat.WOOD, Mat.MANE, -0.32, 0.96, -0.26, 0.32, 1.74, 0.3);
        m.fit(Mat.CARRANCA, new P(-0.32, 0.96, 0.303), new P(0.32, 0.96, 0.303), new P(0.32, 1.74, 0.303), new P(-0.32, 1.74, 0.303));
        m.box(Mat.TIMBER, Mat.TIMBER, -0.09, 1.24, 0.3, 0.09, 1.46, 0.43);   // nose
        m.box(Mat.CRATE_RED, Mat.CRATE_RED, -0.07, 1, 0.3, 0.07, 1.06, 0.47);   // tongue
        for (int s = -1; s <= 1; s += 2) stare.box(Mat.RED_LAMP, Mat.RED_LAMP, s * 0.17 - 0.035, 1.445, 0.3, s * 0.17 + 0.035, 1.515, 0.335);
    }

    /** A long body along z, out of cross-sections: z, half width, half height, height of its middle. */
    private static void hulk(Mesh mesh, Mat m, double[][] cuts, int n) {
        P[][] rings = new P[cuts.length][n];
        for (int c = 0; c < cuts.length; c++) for (int i = 0; i < n; i++) {
            double a = i * 2 * Math.PI / n;
            rings[c][i] = new P(Math.sin(a) * cuts[c][1], cuts[c][3] + Math.cos(a) * cuts[c][2], cuts[c][0]);
        }
        for (int c = 0; c + 1 < cuts.length; c++) for (int i = 0; i < n; i++) {
            int k = (i + 1) % n;
            mesh.face(m, rings[c][i], rings[c + 1][i], rings[c + 1][k], rings[c][k]);
        }
    }

    /** What comes at night, all looking along +z. */
    private void buildNight() {
        // Over the face of the drowned man: where his eyes were
        for (int s = -1; s <= 1; s += 2) gaze.box(Mat.LAMP, Mat.LAMP, s * 0.115 - 0.022, 1.6, 0.236, s * 0.115 + 0.022, 1.645, 0.246);
    }

    /** A fish along z, out of cross-sections, with n sides. */
    private static void body(Mesh mesh, double[][] cuts, int n) {
        double tail = cuts[0][0], nose = cuts[cuts.length - 1][0], long_ = nose - tail;
        for (int c = 0; c + 1 < cuts.length; c++) for (int i = 0; i < n / 2; i++) {
            double[] back = cuts[c], front = cuts[c + 1];
            double u0 = (nose - back[0]) / long_, u1 = (nose - front[0]) / long_;
            for (int side = -1; side <= 1; side += 2) {
                double t0 = i * 2 * Math.PI / n, t1 = (i + 1) * 2 * Math.PI / n, v0 = i * 2.0 / n, v1 = (i + 1) * 2.0 / n;
                P a = around(back, t1, side), b = around(front, t1, side), d = around(back, t0, side), e = around(front, t0, side);
                if (side > 0) mesh.put(Mat.TUNA, Mat.TUNA.slot(), b, a, d, e, u1, v0, u0, v1);
                else mesh.put(Mat.TUNA, Mat.TUNA.slot(), a, b, e, d, u0, v0, u1, v1);
            }
        }
    }

    private void buildCatch() {
        // z, half width, half height
        double[][] cuts = {{-0.78, 0.03, 0.035}, {-0.6, 0.06, 0.08}, {-0.2, 0.16, 0.22}, {0.2, 0.2, 0.27}, {0.55, 0.16, 0.21}, {0.8, 0.08, 0.1}, {0.9, 0.015, 0.02}};
        body(tuna, cuts, 10);
        for (int s = -1; s <= 1; s += 2) {
            tuna.beam(Mat.BLACK, new P(0, 0, -0.74), new P(0, s * 0.3, -0.98), 0.055);
            tuna.beam(Mat.BLACK, new P(s * 0.15, -0.06, 0.4), new P(s * 0.3, -0.12, 0.1), 0.045);
            tuna.beam(Mat.YELLOW, new P(0, s * 0.2, -0.12), new P(0, s * 0.38, -0.3), 0.05);
        }
        tuna.beam(Mat.BLACK, new P(0, 0.24, 0.3), new P(0, 0.36, 0.12), 0.05);
        lid.box(Mat.COLD, Mat.CAP, -1.03, 0.01, -1.92, 0, 0.08, 1.92);
        for (double z : new double[] {-1.3, 0, 1.3}) lid.box(Mat.METAL, Mat.METAL, -1.0, 0.08, z - 0.04, 0.02, 0.095, z + 0.04);
        lid.bar(Mat.METAL, 0.025, 6, false, p(-1.02, 0.05, -0.35), p(-1.1, 0.06, -0.33), p(-1.1, 0.06, 0.33), p(-1.02, 0.05, 0.35));
    }

    private static P around(double[] cut, double angle, int side) {
        return new P(side * Math.sin(angle) * cut[1], Math.cos(angle) * cut[2], cut[0]);
    }

    private static void ring(Mesh mesh, Mat m, double[] high, double[] low) {
        int n = 8;
        for (int i = 0; i < n; i++) {
            double a = -i * 2 * Math.PI / n, b = -(i + 1) * 2 * Math.PI / n;
            mesh.face(m, new P(Math.cos(a) * low[1], low[0], Math.sin(a) * low[1]), new P(Math.cos(b) * low[1], low[0], Math.sin(b) * low[1]),
                new P(Math.cos(b) * high[1], high[0], Math.sin(b) * high[1]), new P(Math.cos(a) * high[1], high[0], Math.sin(a) * high[1]));
        }
    }
}
