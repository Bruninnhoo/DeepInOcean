package dev.brunodev.ships;

/**
 * The shape of the sea. The game's water stays flat; this is what gets drawn, by assets/ships/shaders/include/waves.glsl with the same
 * numbers, and what the ship rides on. Everything repeats every {@link #TILE} blocks and every {@link #DAY} ticks, so it stays exact far
 * from the origin. Plain Java: the preview tool uses it too.
 */
public final class Waves {
    public static final int TILE = 1024, DAY = 24000;
    /**
     * Cycles per tile along X and Z, cycles per day, height in blocks in the worst sea, phase. Long waves run faster, as at sea; the
     * longest is one that a ship climbs instead of lying across. As a whole they go towards +X.
     */
    public static final double[][] WAVES = {
        {8, 1, 133, 1.1, 3}, {20, 8, 216, 0.25, 0}, {30, -26, 294, 0.38, 1.3}, {64, 25, 387, 0.2, 4.1}, {60, -97, 500, 0.1, 2.2}, {170, 75, 640, 0.05, 5.5}};
    /** The same an eighth of a turn further, towards +X +Z, still whole cycles. Quarter turns are exact. */
    public static final double[][] DIAGONAL = {
        {5, 6, 133, 1.1, 3}, {8, 20, 216, 0.25, 0}, {40, 3, 294, 0.38, 1.3}, {28, 63, 387, 0.2, 4.1}, {111, -26, 500, 0.1, 2.2}, {67, 173, 640, 0.05, 5.5}};
    /** The sea where no ship says otherwise. */
    public static final float CALM = 0.1f;
    /** The big wave: height in a middling sea, and blocks it comes closer per tick. */
    public static final double SWELL = 5.5, SWELL_SPEED = 0.8;
    /** Time to grab hold of something before it hits, in ticks. */
    public static final int WARNING = 70;
    /** Ticks after hitting the ship until it is gone. */
    public static final int SWELL_GONE = 70;

    /** What the ship does to the water at full speed in a calm: height of the mound at the bow, of the crests, blocks until those fade,
     * how fast they spread, depth of the hollow along the hull, height of the water astern, blocks until that fades. */
    public static final double[] WAKE = {0.55, 0.9, 50, 0.36, 0.15, 0.5, 50};

    private Waves() {}

    /** The tide in eighths of a turn, 0 to 8. The waves between two of those are a mix of both, so nothing jumps while it turns. */
    public static double eighths(double tide) {
        double e = tide / 45 % 8;
        return e < 0 ? e + 8 : e;
    }

    /** Where the water that rests at (x, z) is now: how far it moved along X, Y and Z. Crests are pointed because it also moves sideways. */
    public static double[] move(double x, double z, double time, double sea, double tide) {
        double[] d = new double[3];
        double e = eighths(tide), t = e - Math.floor(e), all = Math.hypot(1 - t, t);
        for (int j = 0; j < 2; j++) {
            int way = ((int) e + j) % 8;
            double part = (j == 0 ? 1 - t : t) / all;
            if (part < 0.001) continue;
            for (double[] w : way % 2 == 0 ? WAVES : DIAGONAL) {
                double kx = w[0], kz = w[1];
                for (int q = way / 2; q > 0; q--) {
                    double old = kx;
                    kx = -kz;
                    kz = old;
                }
                double p = 2 * Math.PI * ((kx * x + kz * z) / TILE - w[2] * time / DAY) + w[4], a = w[3] * sea * part, k = Math.hypot(kx, kz);
                d[0] += kx / k * a * 0.7 * Math.cos(p);
                d[1] += a * Math.sin(p);
                d[2] += kz / k * a * 0.7 * Math.cos(p);
            }
        }
        return d;
    }

    public static double height(double x, double z, double time, double sea, double tide) {
        return move(x, z, time, sea, tide)[1];
    }

    /** Height of the water above the point (x, z): the water found there now came from a little aside. */
    public static double surface(double x, double z, double time, double sea, double tide) {
        double qx = x, qz = z;
        double[] d = move(qx, qz, time, sea, tide);
        for (int i = 0; i < 3; i++) {
            qx = x - d[0];
            qz = z - d[2];
            d = move(qx, qz, time, sea, tide);
        }
        return d[1];
    }

    /** How far away the crest of the big wave is, this many ticks after hitting (before: negative).
     * @param reach from the middle of the ship to where the hull meets it: 6 from the side, 31 from ahead */
    public static double crest(double age, double reach) {
        return reach - age * SWELL_SPEED;
    }

    /** Ticks after hitting until it is gone: from ahead it has the whole hull to pass. */
    public static double gone(double reach) {
        return SWELL_GONE + (reach - 6) * 1.6;
    }

    /** It rises out of the sea far away and dies down behind the ship. The rougher the sea, the higher. */
    public static double swellHeight(double age, double sea, double reach) {
        return SWELL * (0.8 + 0.9 * sea) * smooth((age + WARNING) / 20) * (1 - smooth((age - gone(reach) + 40) / 40));
    }

    /**
     * The big wave at a point.
     * @param along blocks from the ship towards where it comes from
     * @param across blocks to the side of that
     * @param hull blocks from the hull, where it breaks instead of going through the rooms
     */
    public static double swell(double along, double across, double hull, double crest, double height) {
        double d = along - crest;
        return height * (Math.exp(-d * d / 50) - 0.3 * Math.exp(-(d + 13) * (d + 13) / 50)) * Math.exp(-across * across / 2500) * (0.1 + 0.9 * smooth(hull / 10));
    }

    /**
     * How far the ship itself lifts the water, in blocks: a mound at the bow, two crests that spread from it, a hollow along the hull and
     * rolling water astern. Grows with the square of the speed, and up to twice as high in the worst sea.
     * @param x blocks to the side of the ship
     * @param z blocks ahead of its middle
     * @param speed blocks per tick; going astern makes none
     * @param bend how much its course bends, see {@link ShipEntity#bend}
     */
    public static double wake(double x, double z, double speed, double bend, double sea) {
        double go = Math.clamp(speed / 0.35, 0, 1);
        if (go < 0.02 || x * x + z * z > 22500) return 0;
        // Off the hull at the waterline; inside it the water stays where it is, the rooms are there
        double u = Math.clamp((z - 10) / 18.33, 0, 1), back = Math.max(0, (-20 - z) / 8);
        double side = Math.abs(x) - 6 * (1 - Math.pow(u, 2.3)) * (1 - 0.14 * back * back);
        double outside = smooth((Math.max(side, Math.abs(z - 0.5) - 27.5) + 0.5) / 2);
        if (outside == 0) return 0;

        double s = 28 - z, aft = Math.max(-26.5 - z, 0);
        double h = WAKE[0] * Math.exp(-(x * x + (z - 29) * (z - 29)) / 14);
        x += 0.5 * bend * aft * aft;   // along the way the ship came
        if (s > 0) {
            double middle = 1.2 + s * WAKE[3], wide = 1.6 + s * 0.045;
            h += WAKE[1] * smooth(s / 24) * Math.exp(-s / WAKE[2]) * (crest((x - middle) / wide) + crest((-x - middle) / wide));
        }
        h -= WAKE[4] * smooth((s - 8) / 12) * (1 - smooth((s - 45) / 13)) * Math.exp(-x * x / 100);
        double fan = x / (5 + aft * 0.3);
        h += WAKE[5] * smooth(aft / 6) * Math.exp(-aft / WAKE[6]) * Math.exp(-fan * fan) * Math.sin(2 * Math.PI * aft / (8 + 22 * go * go));
        return h * outside * go * go * (1 + sea);
    }

    /** One of the two crests, across: with a hollow on the inner side. */
    private static double crest(double a) {
        return Math.exp(-a * a) - 0.4 * Math.exp(-(a + 1.7) * (a + 1.7));
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
