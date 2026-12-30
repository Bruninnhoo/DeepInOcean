package dev.brunodev.ships;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Loaded ships by level. The normal entity search only looks around an entity's center, and ships are too big for that. */
public final class Ships {
    // Client and server levels share the map (single player), each used from its own thread
    private static final Map<Level, List<ShipEntity>> LOADED = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private Ships() {}

    static void add(ShipEntity ship) {
        LOADED.computeIfAbsent(ship.level(), l -> new CopyOnWriteArrayList<>()).add(ship);
    }

    static void remove(ShipEntity ship) {
        List<ShipEntity> ships = LOADED.get(ship.level());
        if (ships != null) ships.remove(ship);
    }

    public static Collection<ShipEntity> in(Level level) {
        return LOADED.getOrDefault(level, List.of());
    }

    /** The ship this entity is aboard, if any. */
    public static @Nullable ShipEntity of(Entity entity) {
        for (ShipEntity ship : in(entity.level())) {
            if (ship.riders().containsKey(entity.getId())) return ship;
        }
        return null;
    }
}
