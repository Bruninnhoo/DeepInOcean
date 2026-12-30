package dev.brunodev.ships;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.WaterFluid;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Where the moving water is in the world, for whatever floats in it. The blocks stay as they are; see {@link Waves} for the shape. */
public final class Sea {
    /** Openness runs from 0 at the shore to this out at sea. */
    public static final int OPEN = 15;
    /** Seen from a chunk being built there are only 16 blocks beyond its edge. */
    private static final int[][] RINGS = {{3, 2}, {6, 5}, {10, 9}, {14, 12}};
    private static final int[] SHALLOW = {1, 2, 4, 7, 11};
    /** How far from the resting surface the waves are felt. */
    private static final int REACH = 9;
    /** Height of the top of a water block. */
    private static final double TOP = 8 / 9.0;
    /** Client: the sea as drawn; null while it is drawn flat. */
    private static @Nullable Function<Float, @Nullable Now> client;
    private static final Map<Level, Known> KNOWN = Collections.synchronizedMap(new WeakHashMap<>());

    private Sea() {}

    /** The state of the whole sea at one moment. */
    public record Now(double time, float sea, float tide, @Nullable ShipEntity ship, @Nullable ShipPose pose, double age) {}

    /** The water at one spot. @param flat height of the resting surface @param rise how far it is above that now @param wake how much of that the ship does */
    public record Wave(double flat, double rise, double wake) {}

    /** What was measured lately; blocks may change. */
    private static final class Known {
        private final Long2IntOpenHashMap open = new Long2IntOpenHashMap();
        private long until;
    }

    public static void drawnBy(Function<Float, @Nullable Now> sea) {
        client = sea;
    }

    /** @param partial on the client, time since the last tick; 2 is the moment that things ticking now move to */
    private static @Nullable Now now(Level level, Vec3 at, float partial) {
        if (level.isClientSide()) return client == null ? null : client.apply(partial);
        ShipEntity ship = null;
        double best = 200 * 200;   // further away players do not know the ship either
        for (ShipEntity s : Ships.in(level)) {
            double d = s.distanceToSqr(at);
            if (d < best) {
                best = d;
                ship = s;
            }
        }
        return ship == null ? new Now(level.getGameTime() % Waves.DAY, Waves.CALM, 0, null, null, 0) : new Now(ship.waveClock(1), ship.sea(), ship.tide(), ship, ship.pose(), ship.swellAge(1));
    }

    /** The topmost block of water above or below this point; null when there is none near. */
    private static @Nullable Integer top(Level level, Vec3 at) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x = Mth.floor(at.x), y = Mth.floor(at.y), z = Mth.floor(at.z), end = REACH;
        if (level.isOutsideBuildHeight(y) || !level.hasChunkAt(pos.set(x, y, z))) return null;
        if (water(level, pos)) {
            while (water(level, pos.set(x, y + 1, z))) {
                if (end-- == 0) return null;
                y++;
            }
        } else {
            do {
                BlockState state = level.getBlockState(pos);
                if (end-- == 0 || !state.isAir() && !state.getCollisionShape(level, pos).isEmpty()) return null;
            } while (!water(level, pos.set(x, --y, z)));
        }
        return y;
    }

    /** How open the water is here: 0 at the shore, or without water, to 1 out at sea. */
    public static double open(Level level, Vec3 at) {
        Integer y = top(level, at);
        return y == null ? 0 : openness(level, at.x, y, at.z);
    }

    /** The wave at this point; null away from open water, and inside a ship. */
    public static @Nullable Wave at(Level level, Vec3 at, float partial) {
        Integer y = top(level, at);
        if (y == null) return null;
        for (ShipEntity ship : Ships.in(level)) {
            if (!ship.isNear(at)) continue;
            Vec3 l = ship.pose().toLocal(at);
            if (Math.abs(l.x) < ShipModel.halfWidth(l.z, ShipShape.DRAFT)) return null;
        }
        double open = openness(level, at.x, y, at.z);
        if (open == 0) return null;
        Now now = now(level, at, partial);
        if (now == null) return null;
        double wake = wake(now, at, open);
        double flat = y + TOP, rise = wake + Waves.surface(at.x, at.z, now.time, now.sea * open, now.tide) + swell(now, at, open);
        // Deep down it is always calm; a trough may be deep itself
        double depth = Math.clamp((flat + Math.min(rise, 0) - at.y - 2) / (REACH - 3), 0, 1);
        double felt = 1 - depth * depth * (3 - 2 * depth);
        return new Wave(flat, rise * felt, wake * felt);
    }

    /** How steep the water is, along X and Z. */
    public static Vec3 slope(Level level, Vec3 at, float partial) {
        return new Vec3(rise(level, at.add(0.7, 0, 0), partial) - rise(level, at.add(-0.7, 0, 0), partial), 0,
            rise(level, at.add(0, 0, 0.7), partial) - rise(level, at.add(0, 0, -0.7), partial)).scale(1 / 1.4);
    }

    public static double rise(Level level, Vec3 at, float partial) {
        Wave wave = at(level, at, partial);
        return wave == null ? 0 : wave.rise;
    }

    private static double wake(Now now, Vec3 at, double open) {
        if (now.ship == null || now.pose == null) return 0;
        Vec3 l = now.pose.toLocal(at);
        return open * Waves.wake(l.x, l.z, now.ship.speed(), now.ship.bend(), now.sea);
    }

    private static double swell(Now now, Vec3 at, double open) {
        if (now.ship == null || now.pose == null || now.ship.swellFrom() == Vec3.ZERO) return 0;
        Vec3 from = now.ship.swellFrom(), l = now.pose.toLocal(at);
        double x = at.x - now.pose.x(), z = at.z - now.pose.z();
        double hull = Math.hypot(Math.max(Math.abs(l.x) - 6, 0), Math.max(Math.abs(l.z - 2) - 30, 0));
        return open * Waves.swell(x * from.x + z * from.z, z * from.x - x * from.z, hull, Waves.crest(now.age, now.ship.swellReach()), Waves.swellHeight(now.age, now.ship.sea(), now.ship.swellReach()));
    }

    /** 0 to 1, between the four corners of the block, as the water is drawn. */
    private static double openness(Level level, double x, int y, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        Known known = KNOWN.computeIfAbsent(level, l -> new Known());
        long time = level.getGameTime();
        if (time >= known.until || time < known.until - 200) {
            known.open.clear();
            known.until = time + 200;
        }
        double[] c = new double[4];
        for (int i = 0; i < 4; i++) {
            long key = BlockPos.asLong(bx + (i & 1), y, bz + (i >> 1));
            int open = known.open.getOrDefault(key, -1);
            if (open < 0) known.open.put(key, open = measure(level, new BlockPos.MutableBlockPos(), bx + (i & 1), y, bz + (i >> 1)));
            c[i] = open;
        }
        return Mth.lerp2(x - bx, z - bz, c[0], c[1], c[2], c[3]) / OPEN;
    }

    /** How open the sea is at the corner between the blocks x - 1 and x; the same for z. y: the topmost water. */
    public static int measure(BlockGetter level, BlockPos.MutableBlockPos at, int x, int y, int z) {
        for (int i = 0; i < 4; i++) if (!surface(level, at, x - (i & 1), y, z - (i >> 1))) return 0;
        int open = OPEN;
        for (int d = 0; d < SHALLOW.length; d++) {
            if (water(level, at.set(x, y - 1 - d, z))) continue;
            open = SHALLOW[d];
            break;
        }
        for (int[] ring : RINGS) {
            if (ring[1] >= open) break;
            int r = ring[0], s = Math.round(r * 0.7f);
            if (!surface(level, at, x + r, y, z) || !surface(level, at, x - r, y, z) || !surface(level, at, x, y, z + r) || !surface(level, at, x, y, z - r)
                || !surface(level, at, x + s, y, z + s) || !surface(level, at, x - s, y, z + s) || !surface(level, at, x + s, y, z - s) || !surface(level, at, x - s, y, z - s)) return ring[1];
        }
        return open;
    }

    private static boolean surface(BlockGetter level, BlockPos.MutableBlockPos at, int x, int y, int z) {
        return water(level, at.set(x, y, z)) && !water(level, at.set(x, y + 1, z));
    }

    private static boolean water(BlockGetter level, BlockPos pos) {
        // Asking the server for blocks further away would load them
        return (!(level instanceof Level l) || l.hasChunkAt(pos)) && level.getFluidState(pos).getType() instanceof WaterFluid;
    }
}
