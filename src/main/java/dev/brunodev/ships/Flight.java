package dev.brunodev.ships;

import net.minecraft.world.phys.Vec3;

/**
 * How someone thrown down flies and then rolls on, in ship space. The game takes all speed away from whoever touches a wall; here they keep
 * it, so that who hits the bulwark on the way up still goes over it.
 */
public final class Flight {
    private Vec3 way;
    private int age;

    public Flight(double x, double z) {
        way = new Vec3(x, 0, z);
    }

    /** Blocks to go this tick, without the fall. */
    public Vec3 step(boolean onGround) {
        if (age++ > 0) way = way.scale(onGround && age > 3 ? 0.85 : 0.96);
        return way;
    }

    /** From here on they only slide with the deck. */
    public boolean over() {
        return way.lengthSqr() < 0.1 * 0.1;
    }
}
