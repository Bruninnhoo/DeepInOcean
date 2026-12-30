package dev.brunodev.ships;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.phys.Vec3;

/** Someone aboard: their position is kept in ship space, so ship lag never shows as jitter. */
public final class Rider {
    public Vec3 local;
    /** Client, other entities: where the server says they are. */
    public Vec3 target;
    /** How far they walked on the deck in the last tick (drives the walk animation). */
    public float walked;
    /** Client, other entities: that way, in ship space. */
    public Vec3 step = Vec3.ZERO;
    /** Server: where we last put them; if they are elsewhere, something teleported them. */
    public Vec3 placed;

    public Rider(Vec3 local, Vec3 placed) {
        this.local = local;
        this.target = local;
        this.placed = placed;
    }

    /** Client: someone aboard turns the way the server says, but where they stand is up to the ship. */
    public static void turn(Entity entity, InterpolationHandler news) {
        Vec3 stands = entity.position();
        news.interpolate();
        entity.setPos(stands);
    }

    /** Which way a body points that walks like this through the world and looks that way: along its path, forwards or backwards. */
    public static float heading(Vec3 step, float look) {
        float way = (float) Math.toDegrees(Math.atan2(step.z, step.x)) - 90;
        return Math.abs(Mth.wrapDegrees(look - way)) > 95 ? way - 180 : way;
    }
}
