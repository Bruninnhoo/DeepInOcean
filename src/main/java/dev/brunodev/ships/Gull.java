package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A gull that takes a fish from the pen or the deck, or whatever someone has in their hand, and hops around with it until somebody gets it back.
 * It lives in ship space, on the server; clients get a {@link Status}.
 */
public final class Gull {
    private enum Mood { AWAY, CIRCLING, DIVING, HOPPING, LEAVING }

    private static final int PILES = -2, NOBODY = -1;
    private static final Vec3 MEAL = new Vec3(-3.3, ShipModel.DECK + 0.45, 0.4);
    /** It turns above the ship for a while: whoever hears it can stand by the pen. */
    private static final int WARNING = 100, PATIENCE = 900;
    /** Ticks it stays on the deck with what it took. */
    private static final int CHASE = 700;

    /** at: its feet; null when there is none. */
    public record Status(@Nullable Vec3 at, float yaw, boolean flying, ItemStack held) {
        static final Status AWAY = new Status(null, 0, false, ItemStack.EMPTY);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(at != null);
            if (at == null) return;
            Slick.writeVec(buf, at);
            buf.writeFloat(yaw);
            buf.writeBoolean(flying);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, held);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            return !buf.readBoolean() ? AWAY : new Status(Slick.readVec(buf), buf.readFloat(), buf.readBoolean(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }
    }

    private Mood mood = Mood.AWAY;
    private Vec3 at = Vec3.ZERO;
    private float yaw;
    private int time;
    /** Entity it is after, or {@link #PILES}. */
    private int target = NOBODY;
    private ItemStack held = ItemStack.EMPTY;
    /** The hop it is in the middle of, and the rest after it. */
    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
    private int hop, length, rest;
    /** For tests: it does not come by itself. */
    public boolean calm;

    public Status status() {
        return mood == Mood.AWAY ? Status.AWAY : new Status(at, yaw, mood != Mood.HOPPING || hop < length, held);
    }

    public void come(ServerLevel level, ShipEntity ship) {
        if (mood != Mood.AWAY) return;
        double a = level.getRandom().nextDouble() * 2 * Math.PI;
        at = new Vec3(Math.sin(a) * 24, 18, Math.cos(a) * 24);
        turnTo(Mood.CIRCLING);
        cry(level, ship, SoundEvents.PARROT_AMBIENT);
    }

    private void turnTo(Mood mood) {
        this.mood = mood;
        time = 0;
    }

    private void cry(ServerLevel level, ShipEntity ship, SoundEvent sound) {
        FishingNet.sound(level, ship, BlockPos.containing(at), sound, 2);
    }

    void tick(ServerLevel level, ShipEntity ship) {
        RandomSource random = level.getRandom();
        time++;
        if (mood == Mood.AWAY) {
            if (!held.isEmpty()) {   // the game was closed in the middle of a chase
                Catch.spawn(level, ship, held, MEAL, Vec3.ZERO, 0);
                held = ItemStack.EMPTY;
            }
            // Every ten minutes or so; fish lying about bring it much sooner
            if (!calm && !ship.trouble().isPeaceful() && ship.crew() > 0 && random.nextFloat() < (hasFish(level, ship) ? 1 / 1800f : 1 / 12000f)) come(level, ship);
            return;
        }
        if (mood != Mood.LEAVING && time % 60 == 20) cry(level, ship, SoundEvents.PARROT_AMBIENT);
        switch (mood) {
            case CIRCLING -> circle(level, ship, random);
            case DIVING -> dive(level, ship);
            case HOPPING -> hop(level, ship, random);
            case LEAVING -> {
                fly(at.add(at.x < 0 ? -3 : 3, 3, 0), 0.5);
                if (at.y > 32) mood = Mood.AWAY;
            }
            default -> {}
        }
    }

    private void fly(Vec3 goal, double speed) {
        Vec3 way = goal.subtract(at);
        if (way.length() > speed) way = way.normalize().scale(speed);
        face(way);
        at = at.add(way);
    }

    private void face(Vec3 way) {
        if (way.horizontalDistance() > 0.01) yaw = (float) Math.toDegrees(Math.atan2(way.x, way.z));
    }

    // ---- stealing ----

    /** Under the open sky, on the deck. */
    private static boolean isOutside(Vec3 l) {
        return l.y > ShipModel.DECK - 0.2 && l.y < ShipModel.DECK + 4 && !ShipModel.indoors(l.x, l.y + 0.5, l.z) && !(ShipShape.get().roof(l.x, l.z) > l.y + 0.6);
    }

    private static boolean isPenAlone(ServerLevel level, ShipEntity ship) {
        return ship.cooler().status().onDeck() > 0 && nearest(level, ship, MEAL) > 3.4;
    }

    private static boolean hasFish(ServerLevel level, ShipEntity ship) {
        return ship.cooler().status().onDeck() > 0 || ship.riders().entrySet().stream().anyMatch(e -> isLoot(level.getEntity(e.getKey()), e.getValue().local));
    }

    private static boolean isLoot(@Nullable Entity e, Vec3 l) {
        return e instanceof ItemEntity item && item.isAlive() && item.getItem().is(ItemTags.FISHES) && isOutside(l);
    }

    private static boolean isVictim(ShipEntity ship, @Nullable Entity e, Vec3 l) {
        return e instanceof ServerPlayer p && !p.getMainHandItem().isEmpty() && !ship.isDown(p.getId()) && !ship.isCaught(p.getId()) && isOutside(l);
    }

    /** Distance to the closest player. */
    private static double nearest(ServerLevel level, ShipEntity ship, Vec3 p) {
        double best = 100;
        for (Map.Entry<Integer, Rider> e : ship.riders().entrySet()) {
            if (level.getEntity(e.getKey()) instanceof ServerPlayer) best = Math.min(best, e.getValue().local.distanceTo(p));
        }
        return best;
    }

    private void circle(ServerLevel level, ShipEntity ship, RandomSource random) {
        double a = time * 0.055;
        fly(new Vec3(Math.sin(a) * 9, 12.5, 4 + Math.cos(a) * 9), 0.5);
        if (time > PATIENCE || time > 200 && ship.crew() == 0) turnTo(Mood.LEAVING);
        if (time < WARNING || time % 20 != 0) return;
        List<Integer> loot = new ArrayList<>();
        if (isPenAlone(level, ship)) loot.add(PILES);
        ship.riders().forEach((id, rider) -> {
            Entity e = level.getEntity(id);
            if (isLoot(e, rider.local) || isVictim(ship, e, rider.local)) loot.add(id);
        });
        if (loot.isEmpty()) return;
        target = loot.get(random.nextInt(loot.size()));
        turnTo(Mood.DIVING);
        cry(level, ship, SoundEvents.PHANTOM_FLAP);
    }

    private void dive(ServerLevel level, ShipEntity ship) {
        Rider rider = ship.riders().get(target);
        Entity e = target == PILES ? null : level.getEntity(target);
        if (time > 200 || (target == PILES ? !isPenAlone(level, ship) : rider == null || !isLoot(e, rider.local) && !isVictim(ship, e, rider.local))) {
            turnTo(Mood.CIRCLING);   // too late, up again
            return;
        }
        Vec3 goal = target == PILES ? MEAL : rider.local.add(0, e instanceof ServerPlayer ? 1 : 0.1, 0);
        fly(goal, 0.42);
        if (at.distanceTo(goal) > 0.5) return;
        if (target == PILES) {
            ship.cooler().steal(level.getRandom());
            held = Catch.fish(level.getRandom(), true, ship.worth());
        } else if (e instanceof ItemEntity item) {
            ItemStack left = item.getItem().copy();
            held = left.split(1);
            if (left.isEmpty()) item.discard();
            else item.setItem(left);
        } else held = ((ServerPlayer) e).getMainHandItem().split(1);
        turnTo(Mood.HOPPING);
        hop = length = rest = 0;
        cry(level, ship, SoundEvents.PARROT_EAT);
        announce(level, ship, "A GAIVOTA ROUBOU: ", "!");
    }

    private void announce(ServerLevel level, ShipEntity ship, String before, String after) {
        Component text = Component.literal(before).append(held.getHoverName()).append(after);
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) player.sendOverlayMessage(text);
    }

    // ---- being chased ----

    private void hop(ServerLevel level, ShipEntity ship, RandomSource random) {
        if (time > CHASE) {
            escape(level, ship);
            return;
        }
        if (hop < length) {
            double t = ++hop / (double) length;
            at = from.lerp(to, t).add(0, 4 * t * (1 - t) * 0.9, 0);
        } else if (--rest <= 0) jump(level, ship, random);
        // Whoever runs into it gets it all back
        for (Map.Entry<Integer, Rider> e : ship.riders().entrySet()) {
            Vec3 off = e.getValue().local.subtract(at);
            if (time < 20 || off.horizontalDistance() > 0.9 || off.y > 0.8 || off.y < -1.8 || !(level.getEntity(e.getKey()) instanceof ServerPlayer player) || ship.isDown(e.getKey())) continue;
            release(level, ship, player);
            return;
        }
    }

    /** To the best of a few places: far from everybody, but still on the deck and within reach. */
    private void jump(ServerLevel level, ShipEntity ship, RandomSource random) {
        Vec3 best = null;
        double most = -1;
        ShipShape shape = ShipShape.get();
        boolean aboard = isOutside(at);
        for (int i = 0; i < 24; i++) {
            double a = random.nextDouble() * 2 * Math.PI, far = 2 + random.nextDouble() * 3.5;
            double x = at.x + Math.sin(a) * far, z = at.z + Math.cos(a) * far;
            if (z < -9 || z > 18.5 || Math.abs(x) > ShipModel.halfWidth(z, ShipModel.DECK) - 0.7) continue;
            double free = shape.clear(new Vec3(x, 9, z), new Vec3(x, 5, z)), y = 9 - 4 * free;
            if (free <= 0 || y > ShipModel.DECK + 1.5 || y < ShipModel.DECK - 0.1) continue;
            Vec3 spot = new Vec3(x, y, z);
            if (aboard && shape.clear(at.add(0, 1.2, 0), spot.add(0, 1.2, 0)) < 1) continue;
            double score = Math.min(nearest(level, ship, spot), 8) + random.nextDouble() * 1.5;
            if (score <= most) continue;
            most = score;
            best = spot;
        }
        if (best == null) {
            rest = 5;
            return;
        }
        from = at;
        to = best;
        hop = 0;
        length = Math.max(5, (int) (from.distanceTo(to) / 0.3));
        rest = nearest(level, ship, best) < 4 ? 5 + random.nextInt(6) : 15 + random.nextInt(20);
        face(to.subtract(from));
        cry(level, ship, SoundEvents.PHANTOM_FLAP);
    }

    /** It is gone, and so is a fish. Anything else is too heavy for it in the end. */
    private void escape(ServerLevel level, ShipEntity ship) {
        if (held.is(ItemTags.FISHES)) announce(level, ship, "A gaivota fugiu com: ", "...");
        else {
            announce(level, ship, "Pesado demais: a gaivota largou no convés: ", "");
            drop(level, ship);
        }
        held = ItemStack.EMPTY;
        turnTo(Mood.LEAVING);
    }

    private void drop(ServerLevel level, ShipEntity ship) {
        if (!held.isEmpty()) Catch.spawn(level, ship, held, at.add(0, 0.4, 0), new Vec3(0, 0.15, 0), 10);
        held = ItemStack.EMPTY;
    }

    private void release(ServerLevel level, ShipEntity ship, ServerPlayer hero) {
        cry(level, ship, SoundEvents.PARROT_HURT);
        if (!held.isEmpty()) {
            Component text = Component.empty().append(hero.getDisplayName()).append(" recuperou da gaivota: ").append(held.getHoverName()).append("!");
            for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) player.sendOverlayMessage(text);
        }
        drop(level, ship);
        turnTo(Mood.LEAVING);
    }

    /** Does this way through the ship, from a to b, meet the gull? */
    public static boolean isHit(@Nullable Vec3 gull, Vec3 a, Vec3 b) {
        if (gull == null) return false;
        Vec3 hit = new AABB(gull, gull.add(0, 0.7, 0)).inflate(0.45, 0.15, 0.45).clip(a, b).orElse(null);
        return hit != null && ShipShape.get().clear(a, hit) > 0.97;
    }

    /** @return whether that blow was for the gull */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || mood == Mood.AWAY || mood == Mood.LEAVING) return false;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0);
        if (!isHit(at, eye, eye.add(ship.pose().unrotate(player.getViewVector(1)).scale(Catch.REACH + 0.5)))) return false;
        release(level, ship, player);
        return true;
    }

    void save(ValueOutput out) {
        if (!held.isEmpty()) out.store("stolen", ItemStack.CODEC, held);
    }

    void load(ValueInput in) {
        held = in.read("stolen", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }
}
