package dev.brunodev.ships;

import dev.brunodev.ships.world.EternalNight;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Moves the ships once everything else in the level has ticked. */
final class ShipTicker {
    private ShipTicker() {}

    static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.tickRateManager().runsNormally()) {
            EternalNight.tick(level);
            for (ShipEntity ship : Ships.in(level)) ship.serverTick(level);
        }
    }
}
