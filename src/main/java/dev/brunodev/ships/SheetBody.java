package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * Water thrown up along the hull: a curtain that rises, bends outwards, tears and falls. Every bit of it flies like a thrown stone; the
 * curtain is all that left the hull at the same place, one after the other. Painted by tools/SheetTexture. Plain Java.
 */
public final class SheetBody {
    /** Blocks per tick, every tick: how fast thrown water falls back. */
    public static final double GRAVITY = 0.03;
    /** Pictures of moving water in the texture: two beside each other, four rows. */
    private static final int FRAMES = 8;
    private static final int COLUMNS = 24, ROWS = 8;

    /**
     * @param side 1 or -1
     * @param front where it begins along the hull, and {@code back} where it ends
     * @param high blocks up from the water
     * @param out blocks per tick away from the hull
     * @param lag blocks per tick that it stays behind the ship
     * @param age ticks since the first water flew
     * @param emit ticks during which more follows; 0: for ever
     * @param base height of the water there
     */
    public record Sheet(int side, double front, double back, double high, double out, double lag, double age, double emit, double base, int seed) {}

    private SheetBody() {}

    /** Ticks until water thrown so high is down again. */
    static double flight(double high) {
        return 2 * Math.sqrt(2 * high / GRAVITY);
    }

    /** Blocks per tick upwards, to get so high. */
    public static double launch(double high) {
        return Math.sqrt(2 * high * GRAVITY);
    }

    /** @param time ticks, for the pattern in the water */
    public static ShipModel.Mesh pose(Sheet s, double time) {
        ShipModel.Mesh mesh = new ShipModel.Mesh();
        P[][] at = new P[COLUMNS + 1][ROWS + 1];
        double[][] torn = new double[COLUMNS + 1][ROWS + 1];
        boolean always = s.emit == 0;
        double old = always ? 0 : Math.clamp(s.age / (s.emit + flight(s.high)), 0, 1);
        for (int c = 0; c <= COLUMNS; c++) {
            double u = c / (double) COLUMNS;
            // Highest near the stem while it runs, in the middle when it bursts; never quite even
            double lump = 0.5 + 0.3 * Math.sin(u * 9 + s.seed * 2.3) + 0.2 * Math.sin(u * 17 + s.seed * 4.1);
            double shape = always ? Math.pow(Math.sin(Math.PI * Math.pow(u, 0.6)), 0.8) : Math.pow(Math.sin(Math.PI * Math.pow(u, 0.75)), 0.6) * (0.7 + 0.3 * lump);
            if (always) shape *= 0.9 + 0.1 * Math.sin(time * 0.35 + c * 1.9);
            double z0 = s.front + (s.back - s.front) * u, up = launch(s.high * Math.max(shape, 0.001));
            for (int r = 0; r <= ROWS; r++) {
                double w = r / (double) ROWS, flown, speed = up;
                if (always) flown = w * 2 * up / GRAVITY;
                else {
                    double left = (1 - w) * Math.min(s.age, s.emit);   // the last row is the first water: the tip
                    flown = s.age - left;
                    speed = up * (1 - 0.55 * left / s.emit);
                }
                double y = Math.max(speed * flown - GRAVITY * flown * flown / 2, -0.5), z = z0 - s.lag * flown;
                // Up along the plates where the bow leans out over it
                double x = Math.max(ShipModel.halfWidth(z0, ShipModel.DRAFT) + s.out * flown * (0.75 + 0.5 * lump), ShipModel.halfWidth(z, s.base + y)) + 0.15;
                at[c][r] = new P(s.side * x, s.base + y, z);
                // Ragged at the tip and at both ends, and all of it falls to pieces in the end
                torn[c][r] = Math.clamp(w * (0.6 + 0.4 * old) + 0.7 * Math.max(old - 0.35, 0) + 0.45 * Math.pow(Math.abs(2 * u - 1), 4), 0, 1);
            }
        }
        int frame = Math.floorMod((int) (time / 1.5) + s.seed * 3, FRAMES);
        double fu = frame % 2 * 0.5, fv = frame / 2 * 0.25;
        for (int c = 0; c < COLUMNS; c++) for (int r = 0; r < ROWS; r++) {
            P a = at[c][r], b = at[c + 1][r], d = at[c][r + 1], e = at[c + 1][r + 1];
            double sea = s.base - 0.49;
            if (a.y() < sea && b.y() < sea && d.y() < sea && e.y() < sea) continue;
            P n = e.sub(a).cross(d.sub(b));
            if (n.length() < 1e-9) continue;
            // Lit from above, whichever side is seen
            n = n.mul((n.y() < 0 ? -1 : 1) / n.length());
            float[] uv = new float[8];
            int[][] corner = {{c, r}, {c + 1, r}, {c + 1, r + 1}, {c, r + 1}};
            for (int k = 0; k < 4; k++) {
                uv[k * 2] = (float) (fu + 0.5 * Math.clamp(corner[k][0] / (double) COLUMNS, 0.004, 0.996));
                uv[k * 2 + 1] = (float) (fv + 0.25 * Math.clamp(1 - torn[corner[k][0]][corner[k][1]], 0.01, 0.99));
            }
            mesh.quads.add(new ShipModel.Quad(a, b, e, d, uv, n, false));
        }
        return mesh;
    }
}
