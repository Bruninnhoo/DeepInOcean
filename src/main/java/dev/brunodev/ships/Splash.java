package dev.brunodev.ships;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Water thrown about. Only the client shows any of it. */
public final class Splash {
    private Splash() {}

    /** Something fell into the water: a crown of drops, higher the faster it fell, and foam where it went in. */
    public static void of(Entity e, double surface) {
        Level level = e.level();
        Vec3 way = e.getDeltaMovement();
        double fall = Math.min(Math.abs(way.y) + 0.3 * way.horizontalDistance(), 1.6), width = e.getBbWidth();
        if (!level.isClientSide() || fall < 0.15) return;
        RandomSource random = level.getRandom();
        int drops = Math.clamp(Math.round(fall * (6 + width * 40)), 2, 70);
        for (int i = 0; i < drops; i++) {
            double a = random.nextDouble() * 2 * Math.PI, out = (0.03 + 0.09 * random.nextDouble()) * (0.6 + fall), r = width * 0.6;
            level.addParticle(ShipsMod.SPRAY.get(), e.getX() + Math.cos(a) * r, surface + 0.1, e.getZ() + Math.sin(a) * r,
                Math.cos(a) * out + way.x * 0.3, (0.12 + 0.3 * random.nextDouble()) * (0.4 + fall), Math.sin(a) * out + way.z * 0.3);
        }
        level.addParticle(ShipsMod.FOAM.get(), e.getX(), surface, e.getZ(), Math.min(0.4 + width * (0.8 + fall), 3), 0, 0);
    }

    /** The big wave breaks against the hull. */
    public static void breaker(ShipEntity ship, Vec3 from) {
        RandomSource random = ship.level().getRandom();
        ShipPose pose = ship.pose();
        Vec3 local = pose.unrotate(from);
        double side = Math.signum(local.x);
        boolean ends = Math.abs(local.z) > 0.7;   // over the bow, or the stern
        for (int i = 0; i < 180 + 320 * ship.sea(); i++) {
            double z = ends ? local.z > 0 ? 31 - random.nextDouble() * 14 : -27 + random.nextDouble() * 5 : -24 + random.nextDouble() * 46;
            if (ends) side = random.nextBoolean() ? 1 : -1;
            Vec3 at = pose.toWorld(new Vec3(side * (ShipModel.halfWidth(z, ShipShape.DECK) + 0.3), ShipShape.DECK - 1 + random.nextDouble() * 2, z));
            Vec3 way = pose.rotate(new Vec3(-side * random.nextDouble() * 0.3, 0.25 + random.nextDouble() * 0.5, (random.nextDouble() - 0.5) * 0.1 - (ends ? Math.signum(local.z) * random.nextDouble() * 0.5 : 0)));
            ship.level().addParticle(ShipsMod.SPRAY.get(), at.x, at.y, at.z, way.x, way.y, way.z);
        }
    }
}
