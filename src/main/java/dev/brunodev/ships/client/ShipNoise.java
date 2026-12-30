package dev.brunodev.ships.client;

import dev.brunodev.ships.Machinery;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.ShipSounds;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.Tilt;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What a ship sounds like: two engines, a hull that works in the waves, and the sea, dull from inside and open from the deck. */
final class ShipNoise {
    private static final double NEAR = 90;
    /** An engine is audibly worn from this condition down, in percent, and half apart at the other: well before it breaks, below 50. */
    private static final float SMOOTH = 65, ROUGH = 25;

    private static final Map<Integer, ShipNoise> SHIPS = new HashMap<>();
    private static final Loop OPEN = new Loop(ShipSounds.SEA, SoundSource.WEATHER, true), BELOW = new Loop(ShipSounds.SEA_BELOW, SoundSource.WEATHER, true);

    private final Loop[] smooth = new Loop[2], worn = new Loop[2];
    private final boolean[] ran = new boolean[2];
    private final float[] revs = {0.8f, 0.8f};
    private boolean known;
    /** Leaning in radians, a tick ago. */
    private Tilt last = Tilt.NONE;
    /** Ticks until the next creak, and until the next wave against the plates. */
    private int quiet, dry;

    private ShipNoise() {
        for (int i = 0; i < 2; i++) {
            smooth[i] = new Loop(ShipSounds.ENGINE, SoundSource.BLOCKS, false);
            worn[i] = new Loop(ShipSounds.ENGINE_WORN, SoundSource.BLOCKS, false);
        }
    }

    static void tick(ClientLevel level, Vec3 camera, float sea) {
        ShipEntity nearest = null;
        for (ShipEntity ship : Ships.in(level)) {
            double far = ship.position().distanceTo(camera);
            if (ship.latest() == null || far > NEAR) continue;
            if (nearest == null || far < nearest.position().distanceTo(camera)) nearest = ship;
            SHIPS.computeIfAbsent(ship.getId(), id -> new ShipNoise()).tick(level, ship, camera);
        }
        SHIPS.entrySet().removeIf(e -> {
            boolean gone = !(level.getEntity(e.getKey()) instanceof ShipEntity ship) || ship.position().distanceTo(camera) > NEAR + 10;
            if (gone) e.getValue().silence();
            return gone;
        });
        sea(nearest, camera, sea);
    }

    private static void sea(@Nullable ShipEntity ship, Vec3 camera, float sea) {
        float open = 0, below = 0;
        if (ship != null) {
            Vec3 l = ship.pose().toLocal(camera);
            boolean inside = ShipModel.inside(l.x, l.y, l.z), sunk = !inside && l.y < ShipShape.DRAFT - 0.3;
            float rough = Math.min(1, sea), away = (float) Math.clamp((NEAR - ship.position().distanceTo(camera)) / 30, 0, 1);
            if (inside || sunk) below = (0.35f + 0.65f * rough) * away;
            else open = (0.18f + 0.7f * rough) * away * (ShipModel.indoors(l.x, l.y, l.z) ? 0.35f : 1);
        }
        OPEN.set(camera, open, 0.95f + 0.1f * sea);
        BELOW.set(camera, below, 1);
    }

    private void tick(ClientLevel level, ShipEntity ship, Vec3 camera) {
        ShipPose pose = ship.pose();
        Vec3 l = pose.toLocal(camera);
        boolean inside = ShipModel.inside(l.x, l.y, l.z), room = l.z < ShipModel.ENGINE_BULKHEAD && inside;
        engines(level, ship, pose, room ? 1 : inside ? 0.6f : 0.4f);
        hull(level, ship, pose, l, inside);
        known = true;
    }

    private void engines(ClientLevel level, ShipEntity ship, ShipPose pose, float heard) {
        Machinery.Status machines = ship.machines();
        for (int i = 0; i < 2; i++) {
            Vec3 at = pose.toWorld(Vec3.atCenterOf(ShipShape.get().part("engine" + i)));
            // The crew starts them, and nobody leaves them on
            boolean runs = !machines.isBroken(Machinery.ENGINES + i) && (ship.throttle() != 0 || !ship.riders().isEmpty());
            if (known && runs != ran[i]) level.playLocalSound(at.x, at.y, at.z, runs ? ShipSounds.ENGINE_START.get() : ShipSounds.ENGINE_STOP.get(), SoundSource.BLOCKS, heard, 0.95f + 0.1f * i, false);
            ran[i] = runs;
            // Never quite the same speed: together they throb
            float wanted = 0.8f + 0.13f * Math.abs(ship.throttle()) + 0.017f * i;
            revs[i] += (wanted - revs[i]) * 0.04f;
            float bad = Math.clamp((SMOOTH - machines.condition()[Machinery.ENGINES + i]) / (SMOOTH - ROUGH), 0, 1), loud = runs ? heard * (0.55f + 0.12f * Math.abs(ship.throttle())) : 0;
            smooth[i].set(at, loud * Mth.sqrt(1 - bad), revs[i]);
            worn[i].set(at, loud * Mth.sqrt(bad), revs[i]);
        }
    }

    /** It creaks when it leans over, not while it lies still. */
    private void hull(ClientLevel level, ShipEntity ship, ShipPose pose, Vec3 l, boolean inside) {
        Tilt now = ship.tilt(1);
        float strain = Math.abs(now.roll() - last.roll()) + Math.abs(now.pitch() - last.pitch());
        last = now;
        quiet--;
        dry--;
        if (Math.abs(l.x) > 10 || Math.abs(l.z) > 34 || !known) return;
        RandomSource random = level.getRandom();
        if (quiet <= 0 && random.nextFloat() < strain * 5) {
            boolean deep = random.nextFloat() < 0.15f + now.slope() * 0.04;
            Vec3 at = pose.toWorld(new Vec3(random.nextBoolean() ? 4 : -4, Math.min(l.y, ShipShape.DECK), Math.clamp(l.z + random.nextDouble() * 16 - 8, -24, 24)));
            level.playLocalSound(at.x, at.y, at.z, deep ? ShipSounds.GROAN.get() : ShipSounds.CREAK.get(), SoundSource.BLOCKS, Math.min(1, (inside ? 0.6f : 0.3f) + strain * 8), 0.85f + random.nextFloat() * 0.3f, false);
            quiet = 25 + random.nextInt(50);
        }
        if (dry > 0) return;
        double side = random.nextBoolean() ? 1 : -1, z = Math.clamp(l.z + random.nextDouble() * 24 - 12, -26, 26);
        Vec3 at = pose.toWorld(new Vec3(side * (ShipModel.halfWidth(z, ShipShape.DRAFT) + 0.4), ShipShape.DRAFT, z));
        double rising = Spray.rising(level, at);
        if (rising < Spray.SLAP) return;
        level.playLocalSound(at.x, at.y, at.z, ShipSounds.SLAP.get(), SoundSource.WEATHER, (float) Math.min(1, 0.35 + rising * 4), 0.9f + random.nextFloat() * 0.25f, false);
        dry = 15 + random.nextInt(25);
    }

    private void silence() {
        for (int i = 0; i < 2; i++) {
            smooth[i].end();
            worn[i].end();
        }
    }

    /** One sound without an end, that starts when there is something to hear and starts again if the game dropped it. */
    private static final class Loop {
        private final Supplier<SoundEvent> sound;
        private final SoundSource source;
        private final boolean everywhere;
        private @Nullable Playing playing;
        private int age;

        Loop(Supplier<SoundEvent> sound, SoundSource source, boolean everywhere) {
            this.sound = sound;
            this.source = source;
            this.everywhere = everywhere;
        }

        void set(Vec3 at, float volume, float pitch) {
            if (playing != null && (playing.isStopped() || ++age > 40 && !Minecraft.getInstance().getSoundManager().isActive(playing))) playing = null;
            if (playing == null) {
                if (volume < 0.01f) return;
                playing = new Playing(sound.get(), source, everywhere);
                playing.to(at, volume, pitch);
                age = 0;
                Minecraft.getInstance().getSoundManager().play(playing);
            } else playing.to(at, volume, pitch);
        }

        void end() {
            if (playing != null) playing.wanted = 0;
            playing = null;
        }
    }

    private static final class Playing extends AbstractTickableSoundInstance {
        private float wanted;
        private int silent;

        Playing(SoundEvent sound, SoundSource source, boolean everywhere) {
            super(sound, source, SoundInstance.createUnseededRandom());
            looping = true;
            volume = 0;
            relative = everywhere;
            if (everywhere) attenuation = Attenuation.NONE;
        }

        void to(Vec3 at, float volume, float pitch) {
            if (!relative) {
                x = at.x;
                y = at.y;
                z = at.z;
            }
            this.wanted = volume;
            this.pitch = pitch;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            // Through a door it does not jump
            volume += (wanted - volume) * 0.15f;
            silent = wanted == 0 && volume < 0.005f ? silent + 1 : 0;
            if (silent > 20) stop();
        }
    }
}
