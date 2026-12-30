package dev.brunodev.ships;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Where the sea goes and how hard. It turns every few minutes: waves, big waves and the ship itself go along.
 * Its strength is how rough the sea is. Runs on the server; clients are told the outcome.
 */
public final class Tide {
    /** Blocks per tick that the strongest tide carries the ship along. */
    static final double DRIFT = 0.06;
    /** Degrees per tick by which it turns the ship side on, at most. */
    static final double TWIST = 0.05;
    /** For tests: stays as it is and moves nobody. */
    public boolean calm;
    /** Degrees from +X towards +Z: where the water goes. */
    private float angle, wantedAngle;
    private float strength = 0.3f, wantedStrength = 0.3f;
    private int left = 2400;
    private boolean hurry;

    public float angle() {
        return angle;
    }

    float strength() {
        return strength;
    }

    /** From now on so strong, until it turns. */
    void set(float strength) {
        this.strength = wantedStrength = Math.clamp(strength, 0, 1);
        left = Math.max(left, 2400);
    }

    /** Turns that way, faster than it would by itself. */
    public void turn(float angle) {
        wantedAngle = Mth.wrapDegrees(angle);
        hurry = true;
        left = Math.max(left, 2400);
    }

    /** @return whether a new tide sets in just now */
    boolean tick(RandomSource random) {
        if (calm) return false;
        float off = Mth.wrapDegrees(wantedAngle - angle), step = hurry ? 1 : 0.06f;
        angle = Mth.wrapDegrees(angle + Math.clamp(off, -step, step));
        if (Math.abs(off) <= step) hurry = false;
        strength += Math.clamp(wantedStrength - strength, -0.0005f, 0.0005f);
        if (--left > 0) return false;
        left = 3600 + random.nextInt(3600);
        wantedAngle = Mth.wrapDegrees(angle + (random.nextBoolean() ? 1 : -1) * (45 + random.nextInt(106)));
        float r = random.nextFloat();
        wantedStrength = 0.15f + 0.85f * r * r;   // storms are the exception
        return true;
    }

    void load(ValueInput in) {
        strength = in.getFloatOr("sea", 0.3f);
        angle = in.getFloatOr("tide", 0);
        wantedAngle = in.getFloatOr("tideTo", angle);
        wantedStrength = in.getFloatOr("seaTo", strength);
        left = in.getIntOr("tideLeft", 2400);
    }

    void save(ValueOutput out) {
        out.putFloat("sea", strength);
        out.putFloat("tide", angle);
        out.putFloat("tideTo", wantedAngle);
        out.putFloat("seaTo", wantedStrength);
        out.putInt("tideLeft", left);
    }
}
