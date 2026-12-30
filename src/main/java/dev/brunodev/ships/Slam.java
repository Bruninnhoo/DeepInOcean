package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;

/**
 * Where the sea hits the hull, and how hard: the bow digging into a wave, or a wave breaking against the side it comes from. What counts
 * is how fast the water rises there as seen from the ship. Both sides work it out by themselves from the synced clock of the waves:
 * the server slows the ship down and wets the deck, the client draws the water that is thrown up, see {@link SheetBody}.
 */
public final class Slam {
    /** From this strength on the whole ship feels it. */
    public static final float HARD = 0.55f;
    /** Blocks per tick that the water has to rise at the bow, and at the side, to be thrown up at all; and how much more makes the hardest hit. */
    static final double BOW = 0.02, SIDE = 0.045, RANGE = 0.12;
    /** Ticks until the same place is hit again. */
    private static final int REST = 25;
    /** Along the side, where waves are felt. */
    private static final double[] STATIONS = {-18, -8, 2, 12};
    private static final double STEM = 28.5;

    /** Water thrown up. @param side 1 or -1; 0: on both sides of the bow @param z where along the ship */
    public static final class Burst {
        public final int side, seed;
        public final double z;
        public final float strength;
        private int age;

        Burst(int side, double z, float strength, int seed) {
            this.side = side;
            this.z = z;
            this.strength = strength;
            this.seed = seed;
        }

        /** Ticks since it was hit. */
        public int age() {
            return age;
        }

        /** Blocks that it rises; the last of them are little more than drops. */
        public double high() {
            return side == 0 ? 1.8 + 7.7 * strength : 1.5 + 5.5 * strength;
        }

        /** Ticks during which water keeps being thrown up. */
        public double emit() {
            return 9 + 8 * strength;
        }

        /** Blocks per tick away from the hull. */
        public double out() {
            return 0.06 + 0.06 * strength;
        }

        private boolean isOver() {
            return age > emit() + SheetBody.flight(high());
        }
    }

    private final List<Burst> bursts = new ArrayList<>();
    /** How far the water is above the waterline: at the bow, then at the stations of the side that the waves come to; and how fast it rose. */
    private final double[] gap = new double[STATIONS.length + 1], old = new double[STATIONS.length + 1], rate = new double[STATIONS.length + 1];
    private final int[] rest = new int[STATIONS.length + 1];
    private int windward, jolted = 1000, count;
    private boolean known;
    private float jolt;

    public List<Burst> bursts() {
        return bursts;
    }

    /** @param open whether there is open water at a point of the world
     * @return how hard the bow was hit just now, 0 to 1 */
    public float tick(Predicate<Vec3> open, ShipPose ship, Tilt tilt, double time, float sea, float tide, double speed) {
        for (Burst b : bursts) b.age++;
        bursts.removeIf(Burst::isOver);
        jolted++;
        // Waves break on the side they come from, and only if they do come from the side
        double t = Math.toRadians(tide), beam = ship.unrotate(new Vec3(Math.cos(t), 0, Math.sin(t))).x;
        int from = Math.abs(beam) < 0.4 ? 0 : beam > 0 ? -1 : 1;
        if (from != 0 && from != windward) {
            windward = from;
            known = false;
        }
        float hit = 0;
        for (int i = 0; i < gap.length; i++) {
            old[i] = gap[i];
            gap[i] = gap(ship, tilt, time, sea, tide, i);
            double rises = gap[i] - old[i];
            if (!known || Math.abs(rises) > 0.5) rises = 0;   // it was moved, or its clock was
            double before = rate[i];
            rate[i] = rises;
            if (rest[i] > 0) {
                rest[i]--;
                continue;
            }
            if (rises >= before || i > 0 && from == 0) continue;
            // Just past the moment it rose fastest
            float strength = strength(before, i > 0, speed);
            if (strength <= 0 || !open.test(ship.toWorld(at(i, 1.5)))) continue;
            rest[i] = REST;
            bursts.add(new Burst(i == 0 ? 0 : windward, i == 0 ? STEM : STATIONS[i - 1], strength, count++));
            if (i == 0) hit = strength;
        }
        known = true;
        if (hit > 0.25f) {
            jolt = hit;
            jolted = 0;
        }
        return hit;
    }

    /** 0: nothing to see; 1: the hardest there is. A ship under way hits harder. */
    static float strength(double rises, boolean side, double speed) {
        double hard = side ? rises - SIDE : rises * (0.3 + 0.7 * Math.clamp(speed / 0.35, 0, 1)) - BOW;
        return (float) Math.clamp(hard / RANGE, 0, 1);
    }

    /** The big wave has arrived. @param from where it comes from, in ship space */
    void swell(Vec3 from) {
        if (Math.abs(from.z) > 0.7) {
            if (from.z > 0) bursts.add(new Burst(0, STEM, 1, count++));
            return;
        }
        for (double z : STATIONS) bursts.add(new Burst(from.x > 0 ? 1 : -1, z, 1, count++));
    }

    /** What a hit adds to the tilt: the bow is thrown up, and swings out. Too little to lose one's footing. */
    public Tilt jolted(Tilt tilt) {
        if (jolted > 40) return tilt;
        return new Tilt((float) (tilt.pitch() - Math.toRadians(1.5 * jolt) * Math.sin(Math.PI * jolted / 10) * Math.exp(-jolted / 9.0)), tilt.roll());
    }

    /** Everything there is to draw. */
    public List<SheetBody.Sheet> sheets(float partial, double speed, float sea) {
        List<SheetBody.Sheet> all = new ArrayList<>();
        double go = Math.clamp(speed / 0.35, 0, 1), bow = old[0] + (gap[0] - old[0]) * partial;
        // The bow always turns some water over, more when it lies deep
        double crest = go * go * (0.9 + 0.7 * sea) * Math.clamp(1 + 0.8 * bow, 0.3, 2);
        for (int side = -1; side <= 1; side += 2) {
            if (crest > 0.08) all.add(new SheetBody.Sheet(side, STEM, 15, crest, 0.05 + 0.05 * go, speed * 0.6, 0, 0, ShipShape.DRAFT + Math.clamp(bow, -1, 2) - 0.2, 7));
            for (Burst b : bursts) {
                if (b.side == -side) continue;
                boolean ahead = b.side == 0;
                int i = 0;
                for (int k = 0; k < STATIONS.length; k++) if (!ahead && STATIONS[k] == b.z) i = k + 1;
                double base = ShipShape.DRAFT + Math.clamp(old[i] + (gap[i] - old[i]) * partial, -1, 2) - 0.3, half = 4 + 2 * b.strength;
                all.add(new SheetBody.Sheet(side, ahead ? STEM + 0.3 : b.z + half, ahead ? 20 - 6 * b.strength : b.z - half, b.high(), b.out(), speed * 0.6, Math.max(b.age - 1 + partial, 0), b.emit(), base, b.seed));
            }
        }
        return all;
    }

    private Vec3 at(int i, double off) {
        return i == 0 ? new Vec3(0, ShipShape.DRAFT, STEM + off) : new Vec3(windward * (ShipModel.halfWidth(STATIONS[i - 1], ShipShape.DRAFT) + off), ShipShape.DRAFT, STATIONS[i - 1]);
    }

    private double gap(ShipPose ship, Tilt tilt, double time, float sea, float tide, int i) {
        Vec3 local = at(i, 0.3), p = ship.toWorld(local);
        // The ship rides on the waves around it, and floats level where there are none
        return Waves.height(p.x, p.z, time, sea, tide) - (tilt.apply(local).y - ShipShape.DRAFT) - afloat(ship, time, sea, tide);
    }

    private static double afloat(ShipPose ship, double time, float sea, float tide) {
        return Tilt.heave(ship, time, sea, tide, Tilt.Swell.NONE);
    }
}
