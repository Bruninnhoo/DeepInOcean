package dev.brunodev.ships.client;

import dev.brunodev.ships.Leaks;
import dev.brunodev.ships.Sea;
import dev.brunodev.ships.SheetBody;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.ShipSounds;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Slam;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Water that the sea throws up by itself: at the bow, where waves hit the hull, and off the crests in a storm. */
final class Spray {
    /** Blocks per tick that water has to rise at the hull to splash. */
    static final double SLAP = 0.04;

    private Spray() {}

    static void tick(ClientLevel level, Vec3 camera, float sea) {
        for (ShipEntity ship : Ships.in(level)) {
            if (ship.latest() == null || ship.distanceToSqr(camera) > 80 * 80) continue;
            bow(level, ship);
            slaps(level, ship);
            for (Slam.Burst burst : ship.slam().bursts()) burst(level, ship, burst);
            if (camera.distanceToSqr(ship.position()) < 45 * 45) leaks(level, ship);
        }
        if (sea > 0.5f) crests(level, camera, sea);
    }

    private static void bow(ClientLevel level, ShipEntity ship) {
        RandomSource random = level.getRandom();
        double go = ship.speed() / 0.35;
        if (go < 0.25) return;
        ShipPose pose = ship.pose();
        // It dives into the waves: more when the water there is rising
        double rising = Math.max(0, rising(level, pose.toWorld(new Vec3(0, ShipShape.DRAFT, 29))));
        int drops = (int) (go * 1.5 + rising * go * 70 + random.nextDouble());
        for (int i = 0; i < drops; i++) {
            double side = random.nextBoolean() ? 1 : -1, z = 27.8 - random.nextDouble() * 4;
            Vec3 local = new Vec3(side * (ShipModel.halfWidth(z, ShipShape.DRAFT) + 0.35), ShipShape.DRAFT, z);
            Vec3 way = new Vec3(side * (0.06 + random.nextDouble() * 0.12), (0.12 + random.nextDouble() * 0.2) * (0.6 + go * 0.5 + rising * 5), 0.15 * go);
            drop(level, pose.toWorld(local), pose.rotate(way));
        }
    }

    /** Drops that fly off the curtain of water, and the thump when it starts. */
    private static void burst(ClientLevel level, ShipEntity ship, Slam.Burst burst) {
        RandomSource random = level.getRandom();
        ShipPose pose = ship.pose();
        float hard = burst.strength;
        boolean ahead = burst.side == 0;
        if (burst.age() == 0) {
            Vec3 at = pose.toWorld(new Vec3(burst.side * 6, ShipShape.DRAFT, burst.z));
            // The big wave has a sound of its own
            if (hard >= Slam.HARD && hard < 1) level.playLocalSound(at.x, at.y, at.z, ShipSounds.WAVE_HIT.get(), SoundSource.WEATHER, 0.3f + 0.5f * hard, 1.15f + random.nextFloat() * 0.2f, false);
            else if (hard < 1) level.playLocalSound(at.x, at.y, at.z, ShipSounds.SLAP.get(), SoundSource.WEATHER, 0.4f + hard, 0.8f + random.nextFloat() * 0.2f, false);
        }
        if (burst.age() > burst.emit()) return;
        double up = SheetBody.launch(burst.high()) * (1 - 0.55 * burst.age() / burst.emit());
        for (int i = (int) (3 + 16 * hard); i > 0; i--) {
            double side = ahead ? random.nextBoolean() ? 1 : -1 : burst.side;
            double z = ahead ? ShipShape.HALF_LENGTH - 4 - random.nextDouble() * (7 + 6 * hard) : burst.z + (random.nextDouble() - 0.5) * (6 + 4 * hard);
            Vec3 way = new Vec3(side * burst.out() * (0.7 + random.nextDouble()), up * (0.7 + 0.45 * random.nextDouble()), ship.speed() * 0.4 + (random.nextDouble() - 0.5) * 0.06);
            drop(level, pose.toWorld(new Vec3(side * (ShipModel.halfWidth(z, ShipShape.DECK) + 0.3), ShipShape.DRAFT, z)), pose.rotate(way));
        }
    }

    private static void slaps(ClientLevel level, ShipEntity ship) {
        RandomSource random = level.getRandom();
        ShipPose pose = ship.pose();
        for (int k = 0; k < 4; k++) {
            double side = random.nextBoolean() ? 1 : -1, z = -26 + random.nextDouble() * 52;
            Vec3 at = pose.toWorld(new Vec3(side * (ShipModel.halfWidth(z, ShipShape.DRAFT) + 0.4), ShipShape.DRAFT, z));
            double rising = rising(level, at);
            if (rising < SLAP) continue;
            for (int i = 0; i < Math.min(2 + (rising - SLAP) * 120, 12); i++) {
                Vec3 way = new Vec3(side * (0.02 + random.nextDouble() * 0.1), 0.15 + random.nextDouble() * (0.12 + rising * 2), (random.nextDouble() - 0.5) * 0.12);
                drop(level, at, pose.rotate(way));
            }
        }
    }

    private static void leaks(ClientLevel level, ShipEntity ship) {
        RandomSource random = level.getRandom();
        ShipPose pose = ship.pose();
        for (int i = 0; i < ShipModel.LEAKS.size(); i++) {
            if (!ship.pipes().isOpen(i)) continue;
            boolean closed = !ship.pipes().spouts(i);
            Vec3 at = Leaks.at(i), out = Leaks.out(i), side = new Vec3(out.z, 0, out.x);
            for (int k = closed ? 2 : 7; k > 0; k--) {
                double s = random.nextDouble() - 0.5, up = random.nextDouble();
                // Past the plate it only gets out at the edges
                Vec3 from = closed ? at.add(side.scale(Math.signum(s) * 0.8)).add(0, up - 0.5, 0) : at.add(out.scale(0.2 + random.nextDouble() * 0.8));
                Vec3 way = closed ? side.scale(s * 0.3).add(out.scale(0.05)) : out.scale(0.18 + random.nextDouble() * 0.14).add(side.scale(s * 0.16)).add(0, (up - 0.3) * 0.16, 0);
                Vec3 p = pose.toWorld(from), w = pose.rotate(way).add(ship.velocityAt(from));
                level.addParticle(ShipsMod.SPRAY.get(), p.x, p.y, p.z, w.x, w.y, w.z);
            }
        }
    }

    /** Wind takes drops off the highest crests. */
    private static void crests(ClientLevel level, Vec3 camera, float sea) {
        RandomSource random = level.getRandom();
        for (int k = 0; k < 10; k++) {
            Vec3 at = new Vec3(camera.x + (random.nextDouble() - 0.5) * 56, camera.y, camera.z + (random.nextDouble() - 0.5) * 56);
            Sea.Wave wave = Sea.at(level, at, 1);
            if (wave == null || wave.rise() < sea * 0.7) continue;
            for (int i = 0; i < 3; i++) {
                level.addParticle(ShipsMod.SPRAY.get(), at.x + random.nextDouble(), wave.flat() + wave.rise() + 0.1, at.z + random.nextDouble(),
                    0.05 + random.nextDouble() * 0.12, 0.06 + random.nextDouble() * 0.12, 0.03 + random.nextDouble() * 0.06);
            }
        }
    }

    /** Of the sea alone: the ship's own bow wave would splash all the time. */
    static double rising(ClientLevel level, Vec3 at) {
        Sea.Wave now = Sea.at(level, at, 1), before = Sea.at(level, at, 0);
        return (now == null ? 0 : now.rise() - now.wake()) - (before == null ? 0 : before.rise() - before.wake());
    }

    private static void drop(ClientLevel level, Vec3 at, Vec3 way) {
        Sea.Wave wave = Sea.at(level, at, 1);
        if (wave != null) level.addParticle(ShipsMod.SPRAY.get(), at.x, wave.flat() + wave.rise() + 0.1, at.z, way.x, way.y, way.z);
    }
}
