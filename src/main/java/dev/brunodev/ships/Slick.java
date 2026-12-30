package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Water, slime and worse on the floors: whoever runs over it slides until something stops them, unless someone mops it up.
 * Runs on the server; clients get a {@link Status} and move whoever slides.
 */
public final class Slick {
    /** What a click with the mop on a dirty floor names. */
    public static final BlockPos SPOT = new BlockPos(0, -103, 0);
    public static final int WATER = 0, SLIME = 1, VOMIT = 2;
    /** Blocks per tick: a little faster than running. */
    public static final double SPEED = 0.34;
    private static final int MOST = 24;
    /** What each kind loses per tick: water dries in two or three minutes, the rest hardly does. */
    private static final float[] DRYING = {0.0004f, 0.0001f, 0.0001f};
    private static final float GONE = 0.3f;

    /** A stain on a floor, so many blocks wide. */
    public record Spot(Vec3 at, float size, int kind) {
        boolean isUnder(Vec3 feet) {
            return Math.abs(feet.y - at.y) < 0.4 && feet.subtract(at).horizontalDistance() < size / 2;
        }
    }

    /** Someone sliding that way, a unit vector in ship space. */
    public record Slide(int entity, float x, float z) {}

    public record Status(List<Spot> spots, List<Slide> slides) {
        public static final Status CLEAN = new Status(List.of(), List.of());

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(spots.size());
            for (Spot s : spots) {
                writeVec(buf, s.at);
                buf.writeFloat(s.size);
                buf.writeByte(s.kind);
            }
            buf.writeVarInt(slides.size());
            for (Slide s : slides) {
                buf.writeVarInt(s.entity);
                buf.writeFloat(s.x);
                buf.writeFloat(s.z);
            }
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            List<Spot> spots = new ArrayList<>();
            for (int i = buf.readByte(); i > 0; i--) spots.add(new Spot(readVec(buf), buf.readFloat(), buf.readByte()));
            List<Slide> slides = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) slides.add(new Slide(buf.readVarInt(), buf.readFloat(), buf.readFloat()));
            return new Status(spots, slides);
        }
    }

    static void writeVec(RegistryFriendlyByteBuf buf, Vec3 v) {
        buf.writeFloat((float) v.x);
        buf.writeFloat((float) v.y);
        buf.writeFloat((float) v.z);
    }

    static Vec3 readVec(RegistryFriendlyByteBuf buf) {
        return new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    private static final class Run {
        private final Vec3 way;
        private int ticks, still;
        /** Their own computer knows about it: from now on, standing still means that they hit something. */
        private boolean moving;

        Run(Vec3 way) {
            this.way = way;
        }
    }

    private final List<Spot> spots = new ArrayList<>();
    private final Map<Integer, Run> runs = new HashMap<>();
    private final Map<Integer, Vec3> before = new HashMap<>();
    /** Until when nobody slips again. */
    private final Map<Integer, Integer> steady = new HashMap<>();
    private int time;

    Status status() {
        return new Status(List.copyOf(spots), runs.entrySet().stream().map(e -> new Slide(e.getKey(), (float) e.getValue().way.x, (float) e.getValue().way.z)).toList());
    }

    public List<Spot> spots() {
        return spots;
    }

    public boolean isSliding(int id) {
        return runs.containsKey(id);
    }

    /** Something wet falls from here to the floor below. */
    public void spill(Vec3 from, double size, int kind) {
        Vec3 high = from.add(0, 0.3, 0), deep = high.add(0, -4, 0);
        double free = ShipShape.get().clear(high, deep);
        if (free >= 1) return;   // over the side
        Vec3 at = high.lerp(deep, free);
        for (int i = 0; i < spots.size(); i++) {
            Spot s = spots.get(i);
            if (s.kind != kind || s.at.distanceTo(at) > 0.7) continue;
            spots.set(i, new Spot(s.at, (float) Math.min(2, Math.hypot(s.size, size)), kind));
            return;
        }
        if (spots.size() >= MOST) spots.removeFirst();
        spots.add(new Spot(at, (float) size, kind));
    }

    /** A big wave comes over the rail: the higher, the more of it stays. */
    public void soak(RandomSource random, float sea) {
        for (int i = Math.round(5 + 5 * sea); i > 0; i--) wet(random, -8, 17);
    }

    /** The bow dug into a wave. Water alone never fills the deck so far that dirt has to make room. */
    void spray(RandomSource random) {
        if (spots.stream().filter(s -> s.kind == WATER).count() < 12) wet(random, 2, 18);
    }

    private void wet(RandomSource random, double from, double to) {
        double z = from + random.nextDouble() * (to - from);
        spill(new Vec3((random.nextDouble() * 2 - 1) * (ShipModel.halfWidth(z, ShipModel.DECK) - 1.2), ShipModel.DECK, z), 1 + random.nextDouble() * 0.8, WATER);
    }

    /** Which of the spots someone looks at, or -1. */
    public static int aim(List<Spot> spots, Vec3 eye, Vec3 look) {
        int best = -1;
        double near = 4.5;
        for (int i = 0; i < spots.size() && look.y < -0.05; i++) {
            Spot s = spots.get(i);
            double t = (s.at.y - eye.y) / look.y;
            Vec3 p = eye.add(look.scale(t));
            if (t < 0 || t >= near || p.subtract(s.at).horizontalDistance() > s.size / 2 + 0.2 || ShipShape.get().clear(eye, p) < 0.97) continue;
            near = t;
            best = i;
        }
        return best;
    }

    /** One stroke of the mop; it comes again and again while the button is down. */
    void mop(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || !player.getMainHandItem().is(ShipsMod.MOP)) return;
        int i = aim(spots, rider.local.add(0, player.getEyeHeight(), 0), ship.pose().unrotate(player.getViewVector(1)));
        if (i < 0) return;
        Spot s = spots.get(i);
        FishingNet.sound(level, ship, BlockPos.containing(s.at), SoundEvents.BRUSH_GENERIC, 0.8f);
        if (s.size - 0.14f > GONE) spots.set(i, new Spot(s.at, s.size - 0.14f, s.kind));
        else {
            spots.remove(i);
            Catch.tell(player, "Limpinho!");
        }
    }

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        spots.replaceAll(s -> new Spot(s.at, s.size - DRYING[s.kind], s.kind));
        spots.removeIf(s -> s.size < GONE);
        runs.keySet().removeIf(id -> !ship.riders().containsKey(id) || ship.isDown(id) || ship.isCaught(id));
        before.keySet().retainAll(ship.riders().keySet());
        steady.values().removeIf(until -> time > until);
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player)) continue;
            Vec3 at = ship.riders().get(id).local, from = before.put(id, at);
            Vec3 move = from == null ? Vec3.ZERO : at.subtract(from).multiply(1, 0, 1);
            Run run = runs.get(id);
            if (run != null) slide(level, ship, player, run, at, move);
            else if (player.isSprinting() && !player.isShiftKeyDown() && player.onGround() && !ship.isDown(id) && !ship.isCaught(id) && !steady.containsKey(id)
                && move.length() > 0.1 && (ship.cooler().isDeep(at) || spots.stream().anyMatch(s -> s.isUnder(at)))) {
                runs.put(id, new Run(move.normalize()));
                FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.HONEY_BLOCK_SLIDE, 1.2f);
            }
        }
    }

    private void slide(ServerLevel level, ShipEntity ship, ServerPlayer player, Run run, Vec3 at, Vec3 move) {
        int id = player.getId();
        if (move.dot(run.way) > SPEED * 0.4) {
            run.moving = true;
            run.still = 0;
        } else run.still++;
        for (int other : List.copyOf(ship.riders().keySet())) {
            if (other == id || ship.isDown(other) || ship.isCaught(other) || !(level.getEntity(other) instanceof ServerPlayer mate)) continue;
            Vec3 l = ship.riders().get(other).local;
            if (Math.abs(l.y - at.y) > 1.2 || l.subtract(at).horizontalDistance() > 0.9 || ShipShape.get().clear(at.add(0, 0.6, 0), l.add(0, 0.6, 0)) < 1) continue;
            stop(id);
            FishingNet.sound(level, ship, BlockPos.containing(l), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1);
            ship.knock(level, mate, run.way, id);
            ship.knock(level, player, run.way);
            return;
        }
        if (run.moving && run.still >= 3) {
            stop(id);
            FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.5f);
            ship.knock(level, player, run.way.scale(-1));   // and back it goes
        } else if (++run.ticks > 60 || !run.moving && run.still > 20) stop(id);
    }

    private void stop(int id) {
        runs.remove(id);
        steady.put(id, time + 30);
    }
}
