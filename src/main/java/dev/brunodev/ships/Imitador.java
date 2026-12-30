package dev.brunodev.ships;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A door where there never was one. Only those who are losing their mind see it, for everybody else there is a bare wall; but unlike all else that they see, this is there.
 * Whoever opens it is swallowed, and the others see them sink into the wall. A friend can pull them out. It never comes or goes while one of those who see it looks.
 * It lives in ship space, on the server; clients get a {@link Status}, and draw it for the right ones only.
 */
public final class Imitador {
    /** What the crosshair names when it is on it. */
    public static final BlockPos IT = new BlockPos(0, -117, 0);

    /** A bare piece of wall: the middle of its foot, and which way it faces, in degrees from +z towards +x. */
    public record Spot(Vec3 at, float yaw) {
        /** That far out from the wall. */
        public Vec3 out(double far) {
            return at.add(Math.sin(Math.toRadians(yaw)) * far, 0, Math.cos(Math.toRadians(yaw)) * far);
        }

        /** Down below doors are watertight. */
        public boolean steel() {
            return at.y < ShipModel.DECK;
        }

        AABB box() {
            Vec3 a = out(0), b = out(0.12);
            boolean x = Math.abs(yaw) == 90;
            return new AABB(Math.min(a.x, b.x), at.y, Math.min(a.z, b.z), Math.max(a.x, b.x), at.y + 2.05, Math.max(a.z, b.z)).inflate(x ? 0 : 0.5, 0, x ? 0.5 : 0);
        }
    }

    /** In the passages of the house and the cabins, and on the bulkheads below, where a door would make sense. */
    public static final List<Spot> SPOTS = List.of(
        new Spot(new Vec3(-0.6, ShipModel.DECK, -19.5), 90), new Spot(new Vec3(0.6, ShipModel.DECK, -14.4), -90),
        new Spot(new Vec3(-0.6, ShipModel.CABINS, -18.6), 90), new Spot(new Vec3(0.6, ShipModel.CABINS, -15.3), -90),
        new Spot(new Vec3(2.6, ShipModel.TWEEN, -10.12), 180), new Spot(new Vec3(-3.6, ShipModel.TWEEN, -9.88), 0),
        new Spot(new Vec3(2.7, ShipModel.LOWER, -10.12), 180), new Spot(new Vec3(3.6, ShipModel.LOWER, -9.88), 0));

    /** Up to this much more than what it takes to see it, one goes on seeing it. */
    public static final float SEES = Sanity.SHAKEN + 6;
    private static final double REACH = 3.2, HELP = 3.5;
    /** Ticks: the first one after somebody loses their mind, between two of them, that it waits at the most, and to swallow somebody. */
    private static final int FIRST = 300, OFTEN = 1200, WAITS = 2400, SWALLOWS = 130;

    /**
     * @param spot which of SPOTS, or -1 @param undone 0 to 1: how far somebody has turned its wheel or lever @param open 0 to 1 @param victim whom it has, or -1
     * @param grip how nearly they are free, in percent @param sunk 0 to 1: how far they are in
     */
    public record Status(int spot, float undone, float open, int victim, int grip, float sunk) {
        public static final Status NONE = new Status(-1, 0, 0, -1, 0, 0);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(spot);
            if (spot < 0) return;
            buf.writeFloat(undone);
            buf.writeFloat(open);
            buf.writeInt(victim);
            buf.writeByte(grip);
            buf.writeFloat(sunk);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int spot = buf.readByte();
            return spot < 0 ? NONE : new Status(spot, buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readByte(), buf.readFloat());
        }

        public boolean isHere() {
            return spot >= 0;
        }

        public Spot place() {
            return SPOTS.get(spot);
        }

        /** Does a look from here to there meet it first? */
        public boolean isHit(Vec3 eye, Vec3 end) {
            if (spot < 0 || victim != -1) return false;
            Vec3 hit = place().box().clip(eye, end).orElse(null);
            return hit != null && ShipShape.get().clear(eye, hit) > 0.97;
        }

        /** Where whoever it has is now. */
        public Vec3 held() {
            return place().out(0.6 - 0.9 * sunk).add(0, 0.05, 0);
        }

        public Status since(Status old, float partial) {
            return spot < 0 || old.spot != spot ? this : new Status(spot, Mth.lerp(partial, old.undone, undone), Mth.lerp(partial, old.open, open), victim, grip, Mth.lerp(partial, old.sunk, sunk));
        }
    }

    private int spot = -1, last = -1, victim = -1, time, stays, wait = FIRST, touched, struggled;
    private float undone, open, grip, sunk;
    private boolean full;
    private Vec3 held = Vec3.ZERO;
    private final Map<Integer, Integer> pulls = new HashMap<>();

    public Status status() {
        return spot < 0 ? Status.NONE : new Status(spot, undone, open, victim, (int) Math.clamp(grip, 0, 100), sunk);
    }

    public boolean isHere() {
        return spot >= 0;
    }

    boolean holds(int id) {
        return victim != -1 && victim == id;
    }

    void renew() {
        spot = victim = -1;
        undone = open = grip = sunk = 0;
        full = false;
        pulls.clear();
    }

    // ---- where it stands ----

    private static boolean sees(ShipEntity ship, ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && ship.riders().containsKey(p.getId()) && ship.haunting().sanity().of(p) < SEES;
    }

    private static boolean looksAt(ShipEntity ship, ServerPlayer p, int spot) {
        for (double y : new double[] {0.4, 1.1, 1.8}) if (Haunting.sees(ship, p, SPOTS.get(spot).out(0.2).add(0, y, 0), 24, 0.3)) return true;
        return false;
    }

    private static boolean isSeen(ServerLevel level, ShipEntity ship, int spot) {
        return level.players().stream().anyMatch(p -> sees(ship, p) && looksAt(ship, p, spot));
    }

    /** Near that player, on the same floor. @param hidden only where nobody who would notice looks right now @return whether there was a place */
    public boolean come(ServerLevel level, ShipEntity ship, ServerPlayer player, boolean hidden) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null) return false;
        List<Integer> fit = java.util.stream.IntStream.range(0, SPOTS.size()).boxed().filter(i -> {
            Vec3 way = SPOTS.get(i).at.subtract(rider.local);
            return Math.abs(way.y) < 1 && way.length() > (hidden ? 2 : 0) && way.length() < 16 && !(hidden && (i == last && SPOTS.size() > 1 || isSeen(level, ship, i)));
        }).toList();
        if (fit.isEmpty()) return false;
        renew();
        spot = last = hidden ? fit.get(level.getRandom().nextInt(fit.size())) : fit.stream().min(Comparator.comparingDouble(i -> SPOTS.get(i).at.distanceTo(rider.local))).orElseThrow();
        stays = 0;
        return true;
    }

    // ---- hands on it ----

    /** Just like any other door. Until it is undone. */
    void click(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || spot < 0 || victim != -1 || !sees(ship, player) || ship.isCaught(player.getId())) return;
        Spot it = SPOTS.get(spot);
        if (rider.local.distanceTo(it.at) > REACH || time - touched < 3) return;
        if (undone == 0 || it.steel() && (int) (undone * 3) != (int) ((undone + 0.17f) * 3)) Haunting.sound(level, ship, it.at.add(0, 1, 0), it.steel() ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.5f);
        touched = time;
        undone += it.steel() ? 0.17f : 0.34f;
        if (undone < 1) return;
        undone = 1;
        victim = player.getId();
        held = rider.local;
        grip = sunk = 0;
        full = false;
        pulls.clear();
        ship.releaseHelm(victim);
        if (Flashlight.isLit(player)) Flashlight.toggle(player);
        player.hurtServer(level, level.damageSources().generic(), 2);
        Haunting.sound(level, ship, it.at.add(0, 1, 0), ShipSounds.SHRIEK.get(), 2);
        Haunting.tellAll(level, ship, "A PAREDE ESTÁ ENGOLINDO " + player.getName().getString().toUpperCase(Locale.ROOT) + "!");
    }

    public void struggle(ShipEntity ship, ServerPlayer player) {
        if (!holds(player.getId()) || time - struggled < 3) return;
        struggled = time;
        grip += ship.crew() > 1 ? 2 : 6;
    }

    /** A friend has them by the arms. */
    public void pull(ServerLevel level, ShipEntity ship, ServerPlayer friend) {
        Rider rider = ship.riders().get(friend.getId());
        if (victim == -1 || victim == friend.getId() || rider == null || ship.isDown(friend.getId()) || rider.local.distanceTo(held) > HELP || time - pulls.getOrDefault(friend.getId(), -100) < 4) return;
        pulls.put(friend.getId(), time);
        grip += 8;
        if (time % 3 == 0) Haunting.sound(level, ship, held, SoundEvents.SLIME_ATTACK, 1);
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship, boolean night) {
        time++;
        if (spot < 0) {
            if (!night || ship.haunting().calm || !ship.trouble().isOn()) return;
            List<ServerPlayer> lost = level.players().stream().filter(p -> sees(ship, p) && ship.haunting().sanity().of(p) < Sanity.SHAKEN).toList();
            if (lost.isEmpty() || --wait > 0) return;
            wait = come(level, ship, lost.get(level.getRandom().nextInt(lost.size())), true) ? OFTEN + level.getRandom().nextInt(OFTEN) : 40;
            return;
        }
        if (victim != -1) {
            swallow(level, ship);
            return;
        }
        if (time - touched > 6) undone = Math.max(0, undone - 0.05f);
        stays++;
        // Whoever has their wits back wonders where it was
        boolean anybody = level.players().stream().anyMatch(p -> sees(ship, p));
        if (!anybody || stays > WAITS && !isSeen(level, ship, spot)) renew();
    }

    private void swallow(ServerLevel level, ShipEntity ship) {
        Spot it = SPOTS.get(spot);
        Rider rider = ship.riders().get(victim);
        if (rider == null || !(level.getEntity(victim) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            // The wall is a wall again
            if (rider != null) Haunting.sound(level, ship, it.at.add(0, 1, 0), SoundEvents.PLAYER_BURP, 1.2f);
            renew();
            return;
        }
        open = Math.min(1, open + 0.25f);
        grip = Math.max(0, grip - 0.2f);
        if (grip >= 100) {
            victim = -1;
            rider.local = it.out(0.6).add(0, 0.05, 0);
            Haunting.sound(level, ship, it.at.add(0, 1, 0), ShipSounds.HISS.get(), 1.6f);
            Haunting.tellAll(level, ship, player.getName().getString() + " SAIU DA PAREDE!");
            renew();
            return;
        }
        sunk = Math.min(1, sunk + 1f / SWALLOWS);
        held = held.lerp(status().held(), 0.35);
        rider.local = held;
        if (time % 22 == 0) Haunting.sound(level, ship, held, SoundEvents.SLIME_SQUISH, 1);
        if (sunk < 1 || time % 20 != 0) return;
        Haunting.sound(level, ship, held, SoundEvents.GENERIC_EAT.value(), 1.4f);
        if (full) {
            player.hurtServer(level, level.damageSources().generic(), 40);
            return;
        }
        // What they carry is not to its taste: it falls on this side of the wall
        if (player.getHealth() <= 5) {
            full = true;
            held = rider.local = it.out(0.6).add(0, 0.05, 0);
            sunk = 1 - 1e-3f;
            player.setPos(ship.pose().toWorld(held));
            player.hurtServer(level, level.damageSources().generic(), 40);
        } else player.hurtServer(level, level.damageSources().generic(), 5);
    }
}
