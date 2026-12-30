package dev.brunodev.ships;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The waves' tilt, in radians. Only drawn (ship, camera, whoever is aboard) and used to make people slide. */
public record Tilt(float pitch, float roll) {
    public static final Tilt NONE = new Tilt(0, 0);

    /** @param x @param z where the big wave comes from, in ship space @param side how it rocks the ship: -1 to 1, 0 from ahead */
    public record Swell(double x, double z, double age, double side) {
        public static final Swell NONE = new Swell(0, 0, 0, 1);

        /** Its height at this distance ahead of the middle. */
        private double at(double ahead, double sea) {
            double reach = reach(x, z);
            return x == 0 && z == 0 ? 0 : Waves.swell(ahead * z, 0, 100, Waves.crest(age, reach), Waves.swellHeight(age, sea, reach));
        }
    }

    /** From the middle of the ship to where the hull meets what comes from there. */
    static double reach(double x, double z) {
        return Math.abs(x) * 6 + Math.abs(z) * 31;
    }

    /** The deck lies as the water under it does, plus the rocking a big wave leaves. Both sides compute the same from the synced clock. */
    public static Tilt at(ShipPose ship, double time, float sea, float tide, float kick, Swell swell) {
        double roll = 0, pitch = 0;
        for (int i = -1; i <= 1; i++) {
            roll += height(ship, 5, i * 16, time, sea, tide) - height(ship, -5, i * 16, time, sea, tide);
        }
        for (int z = -24; z <= 24; z += 8) pitch -= z * height(ship, 0, z, time, sea, tide);   // the slope that fits the whole hull best; bow up is negative
        roll = Math.clamp(Math.toDegrees(Math.atan(roll / 30)), -10, 10) + kick * (15 + 12 * sea) * rock(time) * swell.side;
        pitch = Math.clamp(Math.toDegrees(Math.atan(pitch / 1792)), -6, 6) + kick * 2 * Math.sin(time * 458 * Math.TAU / Waves.DAY);
        // A big wave from ahead or astern: up one side of it, and down the other
        pitch += 1.5 * Math.abs(swell.z) * Math.toDegrees(Math.atan((swell.at(-20, sea) - swell.at(20, sea)) / 40));
        return new Tilt((float) Math.toRadians(pitch), (float) Math.toRadians(roll));
    }

    /** How a big wave rocks the ship, -1 to 1; positive lifts the port side. Whole swings per day, to go on smoothly the next one. */
    static double rock(double time) {
        return Math.sin(time * 611 * Math.TAU / Waves.DAY);
    }

    private static double height(ShipPose ship, double x, double z, double time, float sea, float tide) {
        Vec3 p = ship.toWorld(new Vec3(x, 0, z));
        return Waves.height(p.x, p.z, time, sea, tide);
    }

    /** Height of the waves under the ship as a whole. */
    public static double heave(ShipPose ship, double time, float sea, float tide, Swell swell) {
        double sum = 0;
        for (int i = -2; i <= 2; i++) for (int j = -1; j <= 1; j++) sum += height(ship, j * 4, i * 12, time, sea, tide);
        return sum / 15 + 0.5 * Math.abs(swell.z) * (swell.at(-20, sea) + swell.at(0, sea) + swell.at(20, sea)) / 3;
    }

    public Tilt lerp(Tilt to, float t) {
        return new Tilt(pitch + (to.pitch - pitch) * t, roll + (to.roll - roll) * t);
    }

    public Quaternionf rotation() {
        return new Quaternionf().rotateZ(roll).rotateX(pitch);
    }

    /** Moves a ship-space point along with the drawn tilt; the pivot is the waterline amidships. */
    public Vec3 apply(Vec3 local) {
        Vector3f v = rotation().transform(new Vector3f((float) local.x, (float) (local.y - ShipShape.DRAFT), (float) local.z));
        return new Vec3(v.x, v.y + ShipShape.DRAFT, v.z);
    }

    /** The reverse of {@link #apply}. */
    public Vec3 undo(Vec3 drawn) {
        Vector3f v = rotation().conjugate().transform(new Vector3f((float) drawn.x, (float) (drawn.y - ShipShape.DRAFT), (float) drawn.z));
        return new Vec3(v.x, v.y + ShipShape.DRAFT, v.z);
    }

    /** Which way is down, in ship space. */
    public Vec3 down() {
        Vector3f down = rotation().conjugate().transform(new Vector3f(0, -1, 0));
        return new Vec3(down.x, down.y, down.z);
    }

    /** How steep the deck is, in degrees. */
    public double slope() {
        return Math.toDegrees(Math.asin(Math.min(1, down().horizontalDistance())));
    }

    /** Downhill pull on the deck in ship space, per tick; zero while the slope is gentle enough to stand on. */
    public Vec3 slide() {
        Vector3f down = rotation().conjugate().transform(new Vector3f(0, -1, 0));
        double slope = Math.sqrt(down.x * down.x + down.z * down.z);
        double limit = Math.sin(Math.toRadians(6));
        if (slope <= limit) return Vec3.ZERO;
        double pull = Math.min(0.12, (slope - limit) * 0.55);
        return new Vec3(down.x / slope * pull, 0, down.z / slope * pull);
    }
}
