package dev.brunodev.ships;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where a ship is. Physics only knows position and yaw: the deck is always level, and the waves' tilt is drawn on top (see {@link Tilt}).
 * Ship space: origin on the keel, +Z is the bow, and block (x, y, z) fills [x-0.5, x+0.5] × [y, y+1] × [z-0.5, z+0.5].
 */
public record ShipPose(double x, double y, double z, float yaw) {
    public Vec3 toWorld(Vec3 local) {
        Vec3 r = rotate(local);
        return new Vec3(x + r.x, y + r.y, z + r.z);
    }

    public Vec3 toLocal(Vec3 world) {
        return unrotate(new Vec3(world.x - x, world.y - y, world.z - z));
    }

    /** Ship-space direction to world direction. */
    public Vec3 rotate(Vec3 v) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    /** World direction to ship-space direction. */
    public Vec3 unrotate(Vec3 v) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    public ShipPose lerp(ShipPose to, float t) {
        return new ShipPose(Mth.lerp(t, x, to.x), Mth.lerp(t, y, to.y), Mth.lerp(t, z, to.z), Mth.rotLerp(t, yaw, to.yaw));
    }
}
