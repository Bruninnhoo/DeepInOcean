package dev.brunodev.ships;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Two people with one {@link Burden} between them, on the server. */
final class Carrying {
    /** Half the length of what is carried. */
    static final double HALF = 0.85;
    /** Carriers further apart than this lose it. */
    private static final double STRETCH = 3.6;
    /** Ticks with a corner between the carriers. */
    private static final int SCRAPE = 60;
    private static final AttributeModifier HEAVY = new AttributeModifier(ShipsMod.id("heavy"), -0.35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    /** The same for someone who had a good meal. */
    private static final AttributeModifier LIGHTER = new AttributeModifier(HEAVY.id(), -0.12, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    /** Height of its middle over the floor when it lies there. */
    private final double low;
    private final SoundEvent grabbed, dropped;
    @Nullable Burden now;
    private int scraping;

    Carrying(double low, SoundEvent grabbed, SoundEvent dropped) {
        this.low = low;
        this.grabbed = grabbed;
        this.dropped = dropped;
    }

    boolean carries(int id) {
        return now != null && now.isHeldBy(id);
    }

    void grab(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || now == null || now.b() != -1 || rider.local.distanceTo(now.at()) > 3.5) return;
        now = now.a() == -1 ? new Burden(player.getId(), -1, now.at(), now.yaw(), now.pitch(), now.flat()) : new Burden(now.a(), player.getId(), now.at(), now.yaw(), now.pitch(), now.flat());
        weigh(player, true);
        scraping = 0;
        FishingNet.sound(level, ship, BlockPos.containing(now.at()), grabbed, 1);
    }

    /** It takes two, except for someone who is alone aboard: they drag it. */
    boolean lifted(ShipEntity ship) {
        return now != null && now.a() != -1 && (now.b() != -1 || ship.crew() <= 1);
    }

    private static void weigh(ServerPlayer player, boolean heavy) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (heavy) speed.addOrUpdateTransientModifier(player.hasEffect(MobEffects.STRENGTH) ? LIGHTER : HEAVY);
        else speed.removeModifier(HEAVY.id());
    }

    private void free(ServerLevel level) {
        if (now == null) return;
        for (int id : new int[] {now.a(), now.b()}) if (id != -1 && level.getEntity(id) instanceof ServerPlayer player) weigh(player, false);
    }

    /** It is not carried anymore, and somewhere else now. */
    void remove(ServerLevel level) {
        free(level);
        now = null;
    }

    /** Down it goes, with a noise that everybody hears. */
    void drop(ServerLevel level, ShipEntity ship) {
        if (now == null) return;
        boolean fell = !now.flat();
        Rider rider = ship.riders().get(now.a());
        free(level);
        Vec3 at = now.at();
        if (fell) {
            // Not behind the wall that it was dragged around
            if (rider != null) {
                Vec3 chest = rider.local.add(0, 0.9, 0);
                if (ShipShape.get().clear(chest, at) < 1) at = chest;
            }
            Vec3 deep = at.add(0, -4, 0);
            at = at.lerp(deep, ShipShape.get().clear(at, deep)).add(0, low, 0);
        }
        now = new Burden(-1, -1, at, now.yaw(), 0, true);
        if (fell) FishingNet.sound(level, ship, BlockPos.containing(at), dropped, 0.8f);
    }

    /** Someone lost their footing: it falls, and takes along whoever holds the other end. */
    void stumble(ServerLevel level, ShipEntity ship, int id, Vec3 way) {
        if (!carries(id)) return;
        int mate = now.a() == id ? now.b() : now.a();
        drop(level, ship);
        if (level.getEntity(mate) instanceof ServerPlayer player) ship.knock(level, player, way, id);
    }

    void tick(ServerLevel level, ShipEntity ship) {
        if (now == null || now.a() == -1) return;
        for (int id : new int[] {now.a(), now.b()}) {
            if (id != -1 && (!ship.riders().containsKey(id) || ship.isDown(id) || ship.isCaught(id))) {
                drop(level, ship);
                return;
            }
        }
        Vec3 a = ship.riders().get(now.a()).local;
        if (!lifted(ship)) {
            // One end up does not get it anywhere
            if (!now.flat() || a.distanceTo(now.at()) > 3.5) drop(level, ship);
            return;
        }
        Vec3 way, at;
        if (now.b() != -1) {
            Vec3 b = ship.riders().get(now.b()).local, up = new Vec3(0, 1.1, 0);
            scraping = ShipShape.get().clear(a.add(up), b.add(up)) < 1 ? scraping + 1 : 0;
            if (scraping > 0 && scraping % 12 == 0) FishingNet.sound(level, ship, BlockPos.containing(now.at()), SoundEvents.GRINDSTONE_USE, 0.4f);
            if (a.distanceTo(b) > STRETCH || scraping > SCRAPE) {
                drop(level, ship);
                return;
            }
            way = b.subtract(a);
            at = a.lerp(b, 0.5);
        } else {
            way = now.at().subtract(a).multiply(1, 0, 1);
            if (way.length() < 0.01) way = new Vec3(0, 0, 1);
            at = a.add(way.normalize().scale(HALF + 0.35));
        }
        float yaw = way.horizontalDistance() < 0.05 ? now.yaw() : (float) Math.toDegrees(Math.atan2(way.x, way.z));
        now = new Burden(now.a(), now.b(), at.add(0, 0.8, 0), yaw, (float) Math.toDegrees(Math.atan2(way.y, Math.max(0.3, way.horizontalDistance()))), false);
    }
}
