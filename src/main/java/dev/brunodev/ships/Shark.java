package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Comes, by day as well, for whoever stays in the sea. Its fin goes around them, closer and closer, then it bites and swims off for another go. A blow on
 * the nose drives it away for a while, and three for good; fish thrown into the water keep it busy. Runs on the server; clients get a {@link Status}.
 */
public final class Shark {
    /** What a click means with it under the crosshair, from the water, too. */
    public static final BlockPos HIT = new BlockPos(0, -108, 0);
    public static final ResourceKey<DamageType> BITTEN = ResourceKey.create(Registries.DAMAGE_TYPE, ShipsMod.id("bitten"));
    public static final int GONE = 0, CIRCLES = 1, STRIKES = 2, FLEES = 3, EATS = 4, LEAVES = 5;
    /** How far the back is below the surface, so that only the fin comes out, and half its length. */
    private static final double DEPTH = 0.55, HALF = 2.2;
    private static final double START = 26, WIDE = 11, CLOSE = 5, SMELLS = 28, BITES = 1.7, HARM = 7;
    /** Ticks somebody is in the water before it comes, at least and at most; the rounds before it strikes; how long it stays away. */
    private static final int SOON = 400, LATE = 900, ROUNDS = 200, AWAY = 110, STRIKE = 70, GIVES_UP = 120;
    /** Blows and fish after which it has had enough. */
    private static final int BLOWS = 3, FULL = 3;
    private static final SoundEvent BITE = sound("entity.evoker_fangs.attack"), HURT = sound("entity.dolphin.hurt"), EAT = sound("entity.dolphin.eat");

    /** @param at its middle, in the world @param yaw where it heads, as an angle from +z to +x, in degrees @param act ticks since it began with that */
    public record Status(int state, Vec3 at, float yaw, int act, int prey) {
        public static final Status NONE = new Status(GONE, Vec3.ZERO, 0, 0, -1);

        public boolean isHere() {
            return state != GONE;
        }

        /** How wide its mouth is open, 0 to 1. */
        public float gape() {
            return state == STRIKES ? Math.min(1, act / 12f) : state == FLEES ? Math.max(0, 1 - act / 8f) : state == EATS ? 0.4f : 0;
        }

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(state);
            if (state == GONE) return;
            buf.writeDouble(at.x);
            buf.writeDouble(at.y);
            buf.writeDouble(at.z);
            buf.writeFloat(yaw);
            buf.writeShort(act);
            buf.writeVarInt(prey + 1);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int state = buf.readByte();
            return state == GONE ? NONE : new Status(state, new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat(), buf.readShort(), buf.readVarInt() - 1);
        }
    }

    private int state, act, prey = -1, wait, limit = LATE, blows, fed, alone;
    private Vec3 at = Vec3.ZERO;
    private float yaw;
    private double around;
    /** Called by a command, or by a test. */
    private boolean summoned;

    private static SoundEvent sound(String id) {
        return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
    }

    public Status status() {
        return state == GONE ? Status.NONE : new Status(state, at, yaw, Math.min(act, 1000), prey);
    }

    void renew() {
        state = GONE;
        prey = -1;
        wait = act = blows = fed = alone = 0;
        summoned = false;
    }

    /** As soon as somebody is in the water. */
    public void summon() {
        renew();
        summoned = true;
    }

    private void go(int to) {
        state = to;
        act = 0;
    }

    void tick(ServerLevel level, ShipEntity ship) {
        ServerPlayer victim = victim(level, ship);
        if (state == GONE) {
            if (victim == null || ship.haunting().huge().isHere()) {
                if (wait > 0) wait--;
                return;
            }
            if (!summoned && !ship.trouble().isOn()) return;
            if (wait == 0) limit = SOON + level.getRandom().nextInt(LATE - SOON);
            // Blood brings it sooner
            wait += victim.getHealth() < victim.getMaxHealth() * 0.7f ? 3 : 1;
            if (summoned || wait >= limit) come(level, ship, victim);
            return;
        }
        act++;
        alone = victim == null ? alone + 1 : 0;
        prey = victim == null ? -1 : victim.getId();
        if (state != LEAVES && (alone > GIVES_UP || ship.haunting().huge().isHere())) go(LEAVES);
        double water = Lifebuoy.surface(level, at);
        if (Double.isNaN(water)) {   // ice came over it
            renew();
            return;
        }
        Vec3 before = at;
        ItemEntity bait = state == LEAVES || state == FLEES && act < 30 ? null : bait(level);
        if (bait != null && state != EATS) go(EATS);
        switch (state) {
            case CIRCLES -> {
                if (victim == null) {
                    swim(at.add(Math.sin(Math.toRadians(yaw + 40)) * 6, 0, Math.cos(Math.toRadians(yaw + 40)) * 6), 0.15, water - DEPTH, 5);
                    break;
                }
                double r = Mth.lerp(Math.min(1, act / (double) ROUNDS), WIDE, CLOSE);
                around += 0.27 / r;
                Vec3 middle = victim.position();
                swim(past(ship, middle.add(Math.sin(around) * r, 0, Math.cos(around) * r)), 0.42, water - DEPTH, 14);
                if (act == ROUNDS - 40) level.playSound(null, at.x, water, at.z, SoundEvents.PLAYER_SPLASH, SoundSource.HOSTILE, 2, 0.6f);
                // The hull or the shore may be in the way of its rounds: then it does not wait any longer
                if (act >= ROUNDS && past(ship, middle) == middle && at.subtract(middle).horizontalDistance() < (act > ROUNDS + 60 ? 24 : CLOSE + 3)) go(STRIKES);
            }
            case STRIKES -> {
                if (victim == null || act > STRIKE) {
                    go(CIRCLES);
                    break;
                }
                Vec3 to = victim.position().add(0, 0.7, 0), nose = nose();
                // Straight at them; the mouth is what has to get there
                swim(to, Math.min(0.42, 0.2 + act * 0.012), Math.min(to.y, water - 0.5), 12);
                if (act % 4 == 0) level.sendParticles(ParticleTypes.SPLASH, at.x, water + 0.2, at.z, 12, 0.6, 0.1, 0.6, 0.1);
                if (nose.distanceTo(to) < BITES || at.distanceTo(to) < BITES) bite(level, ship, victim);
            }
            case FLEES -> {
                Vec3 from = victim == null ? at.add(0, 0, -1) : victim.position(), away = at.subtract(from).multiply(1, 0, 1);
                swim(at.add(away.length() < 0.1 ? new Vec3(5, 0, 0) : away.normalize().scale(8)), 0.4, water - 2.2, 14);
                if (act > AWAY) {
                    if (victim != null) around = Math.atan2(at.x - victim.getX(), at.z - victim.getZ());
                    go(blows >= BLOWS ? LEAVES : CIRCLES);
                }
            }
            case EATS -> {
                if (bait == null) {
                    if (act > 30) go(CIRCLES);
                    else swim(at.add(Math.sin(Math.toRadians(yaw)) * 6, 0, Math.cos(Math.toRadians(yaw)) * 6), 0.1, water - DEPTH, 3);
                    break;
                }
                swim(past(ship, bait.position()), 0.42, water - DEPTH, 16);
                if (nose().subtract(bait.position()).horizontalDistance() > 1.3 && at.subtract(bait.position()).horizontalDistance() > 1.3) {
                    if (act > 200) go(CIRCLES);
                    break;
                }
                bait.getItem().shrink(1);
                if (bait.getItem().isEmpty()) bait.discard();
                level.playSound(null, at.x, at.y, at.z, EAT, SoundSource.HOSTILE, 2, 0.6f);
                level.sendParticles(ParticleTypes.SPLASH, at.x, water + 0.2, at.z, 40, 0.8, 0.2, 0.8, 0.2);
                act = 0;
                if (++fed >= FULL) {
                    go(LEAVES);
                }
            }
            default -> {
                swim(at.add(Math.sin(Math.toRadians(yaw)) * 8, 0, Math.cos(Math.toRadians(yaw)) * 8), 0.45, water - 7, 2);
                if (act > 130) {
                    renew();
                    wait = -LATE;   // not back at once
                }
            }
        }
        if (state == GONE) return;
        aside(ship);
        if (!Double.isNaN(Lifebuoy.surface(level, at))) return;
        // The shore, or ice: it turns around, and when it is leaving it is gone
        at = before;
        yaw = Mth.wrapDegrees(yaw + 25);
        if (state == LEAVES) renew();
    }

    private void come(ServerLevel level, ShipEntity ship, ServerPlayer victim) {
        for (int i = 0; i < 8; i++) {
            around = level.getRandom().nextDouble() * 2 * Math.PI;
            Vec3 from = victim.position().add(Math.sin(around) * START, 0, Math.cos(around) * START);
            double water = Lifebuoy.surface(level, from), half = Lifebuoy.surface(level, victim.position().lerp(from, 0.5));
            if (Double.isNaN(water) || Double.isNaN(half) || ship.isNear(from) && Math.abs(ship.pose().toLocal(from).x) < 9) continue;
            boolean asked = summoned;
            renew();
            summoned = asked;
            at = new Vec3(from.x, water - 3, from.z);
            yaw = (float) Math.toDegrees(around) + 180;
            prey = victim.getId();
            go(CIRCLES);
            Haunting.sound(level, ship, new Vec3(0, 11, -14), SoundEvents.BELL_BLOCK, 3);
            return;
        }
    }

    /** The nearest of those overboard; up the side they are safe. */
    private @Nullable ServerPlayer victim(ServerLevel level, ShipEntity ship) {
        ServerPlayer best = null;
        for (int id : ship.lifebuoy().status().lost()) {
            if (!(level.getEntity(id) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || p.getAbilities().invulnerable || !p.isInWater()) continue;
            if (best == null || state != GONE && p.distanceToSqr(at) < best.distanceToSqr(at)) best = p;
        }
        return best;
    }

    private @Nullable ItemEntity bait(ServerLevel level) {
        List<ItemEntity> fish = level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(at, 2 * SMELLS, 16, 2 * SMELLS), e -> e.isInWater() && e.getItem().is(ItemTags.FISHES));
        return fish.stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(at))).orElse(null);
    }

    private Vec3 nose() {
        double a = Math.toRadians(yaw);
        return at.add(Math.sin(a) * HALF, 0, Math.cos(a) * HALF);
    }

    /** @param turns degrees a tick at most */
    private void swim(Vec3 to, double speed, double height, float turns) {
        float want = (float) Math.toDegrees(Math.atan2(to.x - at.x, to.z - at.z));
        yaw = Mth.wrapDegrees(yaw + Math.clamp(Mth.wrapDegrees(want - yaw), -turns, turns));
        double a = Math.toRadians(yaw);
        at = new Vec3(at.x + Math.sin(a) * speed, at.y + Math.clamp(height - at.y, -0.25, 0.25), at.z + Math.cos(a) * speed);
    }

    /** With the ship in between it has to go around the bow or the stern, whichever is shorter; the same point when nothing is in the way. */
    private Vec3 past(ShipEntity ship, Vec3 to) {
        Vec3 a = ship.pose().toLocal(at), b = ship.pose().toLocal(to);
        if (a.x * b.x >= 0 || !ship.isNear(at) && !ship.isNear(to)) return to;
        double z = Mth.lerp(a.x / (a.x - b.x), a.z, b.z), bow = ShipModel.BOW + 4, stern = ShipModel.STERN - 4;
        if (z > bow - 3 || z < stern + 3) return to;
        return ship.pose().toWorld(new Vec3(a.x * 0.3, a.y, 2 * bow - a.z - b.z < a.z + b.z - 2 * stern ? bow : stern));
    }

    /** Around the hull, not through it. */
    private void aside(ShipEntity ship) {
        if (!ship.isNear(at)) return;
        Vec3 l = ship.pose().toLocal(at);
        double hull = ShipModel.halfWidth(l.z, ShipModel.DRAFT) + 0.9;
        if (hull > 0.9 && l.y > -1 && Math.abs(l.x) < hull) at = ship.pose().toWorld(new Vec3(Math.copySign(hull, l.x), l.y, l.z));
    }

    private void bite(ServerLevel level, ShipEntity ship, ServerPlayer victim) {
        go(FLEES);
        victim.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(BITTEN)), (float) HARM);
        ship.lifebuoy().tear(victim.getId(), 35);
        Vec3 p = victim.position();
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, p.x, p.y + 1, p.z, 12, 0.5, 0.4, 0.5, 0.1);
        level.sendParticles(ParticleTypes.SPLASH, p.x, p.y + 1.4, p.z, 80, 1, 0.3, 1, 0.3);
        level.playSound(null, p.x, p.y, p.z, BITE, SoundSource.HOSTILE, 2, 0.7f);
        level.playSound(null, p.x, p.y, p.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 2, 0.8f);
        if (!victim.isAlive()) go(LEAVES);
    }

    /** Is it hit by who looks from there to there? */
    public static boolean isHit(Status it, Vec3 eye, Vec3 end) {
        if (!it.isHere()) return false;
        double a = Math.toRadians(it.yaw);
        for (double d = -HALF; d <= HALF; d += 0.55) {
            Vec3 c = it.at.add(Math.sin(a) * d, 0.1, Math.cos(a) * d);
            if (AABB.ofSize(c, 1.1, 1.3, 1.1).clip(eye, end).isPresent() || AABB.ofSize(c, 1.1, 1.3, 1.1).contains(eye)) return true;
        }
        return false;
    }

    /** A blow, from the water or from the deck. */
    public void struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        // It moved on since they saw it
        if (state == FLEES || state == LEAVES || !player.isAlive() || !isHit(status(), eye, eye.add(player.getViewVector(1).scale(Catch.REACH + 1)))) return;
        blows++;
        go(FLEES);
        level.playSound(null, at.x, at.y, at.z, HURT, SoundSource.HOSTILE, 2, 0.5f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.5f, 0.8f);
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.9, at.z, 60, 1, 0.3, 1, 0.3);
        Haunting.tellAll(level, ship, player.getName().getString() + (blows >= BLOWS ? " BOTOU O TUBARÃO PARA CORRER!" : " DEU UM SOCO NO TUBARÃO!"));
    }
}
