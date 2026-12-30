package dev.brunodev.ships;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** How much may go wrong by itself: nothing in the first minutes of a crew, never more at once than they have hands for, and nothing at all in test mode. */
public final class Trouble {
    /** Ticks with someone aboard before anything happens. */
    static final int GRACE = 8 * 1200;
    /** Ticks of peace after the last repair, for one sailor; more hands get less of it. */
    private static final int REST = 4 * 1200;
    private boolean peaceful;
    private int shift, rest;

    /** Test mode: only what a command asks for. */
    public boolean isPeaceful() {
        return peaceful;
    }

    public void setPeaceful(boolean peaceful) {
        this.peaceful = peaceful;
    }

    /** For tests: as if they had been at sea for a while. */
    public void skipGrace() {
        shift = GRACE;
        rest = 0;
    }

    void tick(ShipEntity ship) {
        int crew = ship.crew();
        if (crew == 0) return;
        if (shift < GRACE) shift++;
        rest = broken(ship) > 0 ? REST / crew : Math.max(0, rest - 1);
    }

    /** May the sea do its worst? */
    public boolean isOn() {
        return !peaceful && shift >= GRACE;
    }

    /** May one more thing break by itself? Alone or in two, one at a time. */
    public boolean mayBreak(ShipEntity ship) {
        if (!isOn()) return false;
        int n = broken(ship);
        return n == 0 ? rest == 0 : n < Math.max(1, ship.crew() - 1);
    }

    private static int broken(ShipEntity ship) {
        int n = Integer.bitCount(ship.leaks().status().open()) + (ship.cooler().isFrozen() ? 1 : 0) + (ship.fogo().burns() ? 1 : 0);
        for (int i = 0; i < Machinery.COUNT; i++) if (ship.machinery().isBroken(i)) n++;
        return n;
    }

    void load(ValueInput in) {
        peaceful = in.getBooleanOr("peaceful", false);
        shift = in.getIntOr("shift", 0);
        rest = in.getIntOr("rest", 0);
    }

    void save(ValueOutput out) {
        out.putBoolean("peaceful", peaceful);
        out.putInt("shift", shift);
        out.putInt("rest", rest);
    }
}
