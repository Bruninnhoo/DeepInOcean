package dev.brunodev.ships.client;

import dev.brunodev.ships.Ragdoll;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Tilt;
import dev.brunodev.ships.net.ShipSync;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Limp bodies of whoever the wave, or somebody else, threw down. Every client works out its own: they only have to look funny, not the same. */
public final class Ragdolls {
    /** How the parts of the model lie, in the model's own space, and how much of that shows: 1 limp, 0 standing again. */
    public record Limp(Vector3f[] pivots, Quaternionf[] turns, float amount, float bodyRot) {}

    private static final ContextKey<Limp> LIMP = new ContextKey<>(ShipsMod.id("limp"));
    /** Ticks to get up. */
    private static final int RISE = 12;

    private static final class Fall {
        private final Ragdoll body;
        private int age;
        private int rising;
        /** 0 at eye height, 1 at the body: where the camera looks. */
        private float low, oldLow;

        Fall(Ragdoll body) {
            this.body = body;
        }

        float amount(float partial) {
            return rising == 0 ? 1 : 1 - Mth.smoothstep(Math.clamp((rising - 1 + partial) / RISE, 0, 1));
        }
    }

    private static final Map<Integer, Fall> FALLS = new HashMap<>();
    private static @Nullable ClientLevel in;
    /** We went to third person for the player to see themselves, and have to go back. */
    private static boolean watching;

    private Ragdolls() {}

    static void tick(ClientLevel level, @Nullable LocalPlayer self) {
        if (level != in) FALLS.clear();
        in = level;
        List<ShipModel.Solid> solids = ShipShape.get().model().solids;
        for (ShipEntity ship : Ships.in(level)) {
            if (ship.latest() == null) continue;
            for (ShipSync.Fall news : ship.latest().fallen()) {
                int id = news.entity();
                Fall old = FALLS.get(id);
                if (old != null && old.rising == 0 || !(level.getEntity(id) instanceof Player player) || Ships.of(player) != ship) continue;
                FALLS.put(id, new Fall(new Ragdoll(solids, array(ship.pose().toLocal(player.position())), player.yBodyRot - ship.pose().yaw(), new double[] {news.x(), news.lift(), news.z()}, level.getRandom().nextLong())));
            }
        }
        FALLS.entrySet().removeIf(e -> {
            Fall fall = e.getValue();
            Entity entity = level.getEntity(e.getKey());
            ShipEntity ship = entity == null ? null : Ships.of(entity);
            if (ship == null || !entity.isAlive()) return true;   // overboard
            fall.age++;
            if (!ship.isDown(e.getKey()) && ++fall.rising > RISE) return true;
            fall.oldLow = fall.low;
            fall.low += ((fall.rising == 0 ? 1 : 0) - fall.low) * 0.3f;
            fall.body.tick(solids, array(ship.pose().toLocal(entity.position())), entity.getYRot() - ship.pose().yaw(), array(ship.tilt(1).down()));
            return false;
        });
        watch(self != null && FALLS.containsKey(self.getId()) && FALLS.get(self.getId()).rising < RISE / 2);
    }

    /** Falling over is half the fun for whoever does it, too: show them. */
    private static void watch(boolean down) {
        Minecraft mc = Minecraft.getInstance();
        if (down && !watching && mc.options.getCameraType().isFirstPerson()) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            watching = true;
        } else if (!down && watching) {
            if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.FIRST_PERSON);
            watching = false;
        }
    }

    /** The news of the fall is here, but {@link #tick} has not seen it yet. */
    static boolean justFell(int id) {
        Fall fall = FALLS.get(id);
        return fall == null || fall.rising > 0;
    }

    private static double[] array(Vec3 v) {
        return new double[] {v.x, v.y, v.z};
    }

    /** What the camera looks from (or at), in ship space: the body on the floor instead of the eyes that would be above it. */
    public static Vec3 eye(Entity entity, Vec3 eye, float partial) {
        Fall fall = FALLS.get(entity.getId());
        if (fall == null || Minecraft.getInstance().options.getCameraType().isFirstPerson()) return eye;
        return eye.lerp(new Vec3(fall.body.center(partial)).add(0, 0.35, 0), Mth.lerp(partial, fall.oldLow, fall.low));
    }

    /** Works out how the model has to be bent. The state is already where the entity is drawn, tilt included. */
    static void extract(Entity entity, EntityRenderState state, ShipEntity ship) {
        Fall fall = FALLS.get(entity.getId());
        if (fall == null || !(state instanceof HumanoidRenderState human)) return;
        limp(fall.body, fall.amount(state.partialTick), ship.pose(state.partialTick), ship.tilt(state.partialTick), human);
    }

    public static void limp(Ragdoll body, float amount, ShipPose pose, Tilt tilt, HumanoidRenderState state) {
        // Ship to world, then to the model, which stands on its head: X and Y the other way around
        Quaternionf turn = new Quaternionf().rotationZ(Mth.PI).rotateY((float) Math.toRadians(-pose.yaw())).mul(tilt.rotation());
        Ragdoll.Part[] parts = body.parts(state.partialTick);
        Vector3f[] pivots = new Vector3f[parts.length];
        Quaternionf[] turns = new Quaternionf[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Vector3f p = parts[i].pivot();
            Vec3 world = pose.toWorld(tilt.apply(new Vec3(p.x, p.y, p.z)));
            pivots[i] = new Vector3f((float) -(world.x - state.x), (float) -(world.y - state.y), (float) (world.z - state.z)).div((float) Ragdoll.PX * state.scale).add(0, 1.501f * 16, 0);
            turns[i] = new Quaternionf(turn).mul(parts[i].turn());
        }
        state.setRenderData(LIMP, new Limp(pivots, turns, amount, state.bodyRot));
        // The model must not be turned or laid down by anything else
        state.bodyRot = 180;
        state.isCrouching = false;
        state.isFallFlying = false;
        state.swimAmount = 0;
        state.isVisuallySwimming = false;
    }

    /** After the usual animation, for the player and for their armor. */
    public static void bend(HumanoidModel<?> model, HumanoidRenderState state) {
        Limp limp = state.getRenderData(LIMP);
        if (limp == null) return;
        ModelPart[] parts = {model.head, model.body, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg};
        Quaternionf facing = new Quaternionf().rotationY((float) Math.toRadians(limp.bodyRot - 180));
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            // Standing, but turned the way the body was before we took its turn away
            Vector3f pivot = facing.transform(new Vector3f(part.x, part.y, part.z));
            Quaternionf turn = new Quaternionf(facing).mul(new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot));
            pivot.lerp(limp.pivots[i], limp.amount);
            turn.slerp(limp.turns[i], limp.amount);
            Vector3f angles = turn.getEulerAnglesZYX(new Vector3f());
            part.setPos(pivot.x, pivot.y, pivot.z);
            part.setRotation(angles.x, angles.y, angles.z);
        }
    }
}
