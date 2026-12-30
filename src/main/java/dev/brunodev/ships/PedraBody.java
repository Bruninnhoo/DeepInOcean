package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * A rock of the fog, see {@link Nevoeiro}: three of them are cut in Blender, by tools/blender/pedra.py, and every rock in the sea is one of those three,
 * turned and sized by its number. The waterline is at y = 0, and x and z are those of the world. Its skin is painted by tools/PedraTexture.
 *
 * <p>What is drawn and what a ship runs into come from the same model: {@link #edge} reads the shape of the file, so the two cannot drift apart. Plain Java.
 */
public final class PedraBody {
    /** How far below the water it still has a shape. */
    private static final double DEEP = 7;
    private static final String[] KINDS = {"pedra_1", "pedra_2", "pedra_3"};
    /** How many ways round the rock {@link #edge} knows it. */
    private static final int WAYS = 32;

    /** One of the three, with how far it reaches every way at the waterline and how tall it stands. */
    private record Kind(ObjModel model, double[] edge, double high) {}

    private static final Kind[] KIND = new Kind[KINDS.length];

    static {
        for (int i = 0; i < KINDS.length; i++) KIND[i] = read(KINDS[i]);
    }

    private PedraBody() {}

    private static Kind read(String name) {
        ObjModel model = ObjModel.of(name);
        double[] edge = new double[WAYS];
        double high = 0;
        for (ObjModel.Face f : model.faces()) for (ObjModel.Vert v : f.corners()) {
            P at = v.at();
            high = Math.max(high, at.y());
            // What a ship meets: the widest of the rock about the water
            if (at.y() < -1.5 || at.y() > 2.5) continue;
            int way = Math.floorMod((int) Math.round(Math.atan2(at.z(), at.x()) / (2 * Math.PI) * WAYS), WAYS);
            edge[way] = Math.max(edge[way], Math.hypot(at.x(), at.z()));
        }
        // No gaps, and no corner sharper than the one next to it
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < WAYS; i++) edge[i] = Math.max(edge[i], 0.9 * Math.max(edge[(i + 1) % WAYS], edge[(i + WAYS - 1) % WAYS]));
        return new Kind(model, edge, high);
    }

    private static double part(int seed, int n) {
        int h = seed * 374761393 + n * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }

    private static Kind kind(int seed) {
        return KIND[(int) (part(seed, 1) * KINDS.length) % KINDS.length];
    }

    /** How much bigger or smaller than the one in the file. */
    private static double size(int seed) {
        return 0.82 + 0.5 * part(seed, 2);
    }

    /** Which way round it stands. */
    private static double turn(int seed) {
        return part(seed, 3) * 2 * Math.PI;
    }

    public static double radius(int seed) {
        double most = 0;
        for (double r : kind(seed).edge) most = Math.max(most, r);
        return most * size(seed);
    }

    /** Blocks over the calm water: more than the highest waves. */
    public static double height(int seed) {
        return kind(seed).high * size(seed);
    }

    /** Radius at the waterline that way, in radians from +X towards +Z. */
    public static double edge(int seed, double a) {
        double[] table = kind(seed).edge;
        double at = (a - turn(seed)) / (2 * Math.PI) * WAYS;
        int i = Math.floorMod((int) Math.floor(at), WAYS);
        double f = at - Math.floor(at);
        return (table[i] * (1 - f) + table[(i + 1) % WAYS] * f) * size(seed);
    }

    public static ShipModel.Mesh mesh(int seed) {
        double s = size(seed), a = turn(seed), c = Math.cos(a), sn = Math.sin(a);
        return kind(seed).model.pose(v -> {
            P p = v.at();
            return new P((p.x() * c - p.z() * sn) * s, p.y() * s, (p.x() * sn + p.z() * c) * s);
        });
    }
}
