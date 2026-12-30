package dev.brunodev.ships.client;

import dev.brunodev.ships.Burden;
import dev.brunodev.ships.Leaks;
import dev.brunodev.ships.Rider;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What the plate and the water do to whoever is below: pull, push and slow them down. */
public final class Hauling {
    private static final ContextKey<Boolean> CARRIES = new ContextKey<>(ShipsMod.id("carries"));
    private static final ContextKey<Boolean> SLIDES = new ContextKey<>(ShipsMod.id("slides"));
    /** Distance between the two carriers that feels right. */
    private static final double NEAR = 1.35, FAR = 2;

    private Hauling() {}

    /** @return our movement in ship space, for this tick */
    static Vec3 drag(ShipEntity ship, LocalPlayer player, Vec3 local, Vec3 way) {
        Leaks.Status pipes = ship.pipes();
        Burden load = ship.burden(player.getId());
        if (load != null) way = way.add(pull(ship, load, player.getId(), local));
        if (!ShipShape.isInside(local) || local.y > ShipModel.TWEEN - 0.5) return way;
        double depth = ShipModel.LOWER + pipes.level() - local.y;
        if (depth > 0.15) {
            double slow = 1 - 0.5 * Math.min(depth / 1.3, 1);
            way = way.multiply(slow, 1, slow);
        }
        if (pipes.carries(player.getId())) return way;   // the plate is a good shield
        for (int i = 0; i < ShipModel.LEAKS.size(); i++) {
            if (!pipes.spouts(i)) continue;
            Vec3 to = local.add(0, 1.1, 0).subtract(Leaks.at(i)), out = Leaks.out(i);
            double along = to.dot(out);
            if (along < -0.3 || along > 2.6 || Math.abs(to.y) > 1 || to.subtract(out.scale(along)).horizontalDistance() > 0.7) continue;
            way = way.add(out.scale(0.1 * (1 - Math.max(along, 0) / 2.8)));
        }
        return way;
    }

    /** The plate does not get longer or shorter. */
    private static Vec3 pull(ShipEntity ship, Burden plate, int self, Vec3 local) {
        Rider mate = ship.riders().get(plate.a() == self ? plate.b() : plate.a());
        if (mate == null) return Vec3.ZERO;
        Vec3 to = mate.local.subtract(local).multiply(1, 0, 1);
        double d = to.length();
        if (d < 0.01) return Vec3.ZERO;
        double force = d > FAR ? Math.min((d - FAR) * 0.15, 0.12) : d < NEAR ? (d - NEAR) * 0.12 : 0;
        return to.scale(force / d);
    }

    /** Is this loose thing the first on this way, in ship space, with an end free to take? */
    static boolean aimsAt(@Nullable Burden plate, int self, Vec3 from, Vec3 to) {
        if (plate == null || plate.isHeldBy(self) || plate.b() != -1) return false;
        double r = plate.flat() ? 0.8 : 0.6, h = plate.flat() ? 0.25 : 0.5;
        Vec3 hit = new AABB(plate.at(), plate.at()).inflate(r, h, r).clip(from, to).orElse(null);
        return hit != null && ShipShape.get().clear(from, hit) > 0.97;
    }

    static void extract(int id, ShipEntity ship, HumanoidRenderState state) {
        Burden load = ship.burden(id);
        if (load != null && !load.flat()) state.setRenderData(CARRIES, true);
        if (ship.slide(id) != null) state.setRenderData(SLIDES, true);
    }

    /** Both arms around the plate; or waving about, on a wet floor. */
    public static void pose(HumanoidModel<?> model, HumanoidRenderState state) {
        if (state.getRenderData(SLIDES) != null) {
            float wave = state.ageInTicks * 0.9f;
            model.rightArm.xRot = wave;
            model.leftArm.xRot = wave + 2.5f;
            model.rightArm.zRot = 1.1f;
            model.leftArm.zRot = -1.1f;
            model.rightLeg.xRot = -0.5f;
            model.leftLeg.xRot = 0.25f;
        }
        if (state.getRenderData(CARRIES) == null) return;
        model.leftArm.xRot = model.rightArm.xRot = -0.95f;
        model.leftArm.yRot = 0.25f;
        model.rightArm.yRot = -0.25f;
        model.leftArm.zRot = model.rightArm.zRot = 0;
    }
}
