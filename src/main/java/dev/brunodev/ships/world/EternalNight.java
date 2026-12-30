package dev.brunodev.ships.world;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;

/** The fish of these waters only come up in the dark, and here it never ends: the clock of the sea stands at midnight. Only the moon still changes, as the days would go by. */
public final class EternalNight {
    private static final long DAY = 24000, MIDNIGHT = 18000;

    private EternalNight() {}

    /** Is it night there, whatever the sky says? */
    public static boolean reigns(ServerLevel level) {
        return SeaGenerator.map(level) != null;
    }

    public static void tick(ServerLevel level) {
        if (level.getGameTime() % 10 != 0 || !reigns(level)) return;
        Holder<WorldClock> clock = level.dimensionType().defaultClock().orElse(null);
        // A sea next to some other world must not take its days away
        if (clock == null || clock.is(WorldClocks.OVERWORLD) && level.dimension() != Level.OVERWORLD) return;
        hold(level, clock);
    }

    public static void hold(ServerLevel level, Holder<WorldClock> clock) {
        ServerClockManager clocks = level.clockManager();
        long now = level.getGameTime() / DAY * DAY + MIDNIGHT;
        if (clocks.getInstance(clock).totalTicks() != now) clocks.setTotalTicks(clock, now);
        if (!clocks.getInstance(clock).isPaused()) clocks.setPaused(clock, true);
    }
}
