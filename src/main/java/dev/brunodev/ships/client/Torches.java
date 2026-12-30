package dev.brunodev.ships.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import dev.brunodev.ships.Flashlight;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel.P;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.net.SwitchLight;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Vector3f;

/** The flashlights that are on around here, for the shaders (ships_torches in lamps.glsl): ours, and the nearest of the others. */
public final class Torches {
    static final KeyMapping KEY = new KeyMapping("key.ships.flashlight", com.mojang.blaze3d.platform.InputConstants.KEY_R, KeyMapping.Category.GAMEPLAY);
    /** As many as globals.glsl has room for. */
    private static final int MOST = 4;
    static final int SIZE = size();
    private static final double RANGE = 48, SEEN = 64;
    /** What the light of the others still reaches beyond the first thing in its way, so that it does not shine through the ship. */
    private static final double BEYOND = 1.5;
    private static final double SIDE = 0.28, DOWN = 0.22;

    /** @param kind 1: a flashlight, 2 and more: fire, which shines all around, so much brighter as it is more */
    private record Beam(Vec3 at, Vec3 aim, double range, double kind) {
        Beam(Vec3 at, Vec3 aim, double range) {
            this(at, aim, range, 1);
        }
    }

    private Torches() {}

    private static int size() {
        Std140SizeCalculator size = new Std140SizeCalculator();
        for (int i = 0; i < MOST * 2; i++) size.putVec4();
        return size.get();
    }

    static void tick() {
        while (KEY.consumeClick()) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null && (player.getMainHandItem().is(ShipsMod.FLASHLIGHT) || player.getOffhandItem().is(ShipsMod.FLASHLIGHT))) ClientPacketDistributor.sendToServer(new SwitchLight());
        }
    }

    static void write(Std140Builder data, Vec3 camera, float partial) {
        List<Beam> beams = beams(Math.min(partial, 1));
        for (int i = 0; i < MOST; i++) {
            if (i >= beams.size()) {
                data.putVec4(0, 0, 0, 0);
                continue;
            }
            Vec3 at = beams.get(i).at.subtract(camera);
            data.putVec4((float) at.x, (float) at.y, (float) at.z, (float) beams.get(i).range);
        }
        for (int i = 0; i < MOST; i++) {
            Vec3 aim = i < beams.size() ? beams.get(i).aim : Vec3.ZERO;
            data.putVec4((float) aim.x, (float) aim.y, (float) aim.z, i < beams.size() ? (float) beams.get(i).kind : 0);
        }
    }

    private static boolean shines(Player player) {
        return player.isAlive() && !player.isSpectator() && Flashlight.isLit(player);
    }

    private static List<Beam> beams(float partial) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer self = mc.player;
        if (level == null || self == null) return List.of();
        List<Beam> beams = new ArrayList<>();
        boolean own = mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == self;
        if (own && shines(self)) {
            // From the camera, which leans with the ship: walls hide from us what our own light would shine through to
            Camera camera = mc.gameRenderer.mainCamera();
            Vec3 left = new Vec3(new Vector3f(camera.leftVector())), up = new Vec3(new Vector3f(camera.upVector())), aim = new Vec3(new Vector3f(camera.forwardVector()));
            beams.add(new Beam(camera.position().add(left.scale(-side(self))).add(up.scale(-DOWN)), aim, RANGE));
        }
        Smoke.fires(level, partial).forEach(f -> beams.add(new Beam(f.at(), Vec3.ZERO, f.range(), 2 + f.power())));
        level.players().stream().filter(p -> (p != self || !own) && shines(p) && p.distanceToSqr(self) < SEEN * SEEN)
            .sorted(Comparator.comparingDouble(p -> p.distanceToSqr(self))).limit(MOST - beams.size()).forEach(p -> beams.add(of(level, p, partial)));
        return beams;
    }

    /** Which side it is held on: right is more than 0. */
    private static double side(Player player) {
        return (player.getMainArm() == HumanoidArm.RIGHT) == Flashlight.isLit(player.getMainHandItem()) ? SIDE : -SIDE;
    }

    private static Beam of(ClientLevel level, Player player, float partial) {
        double yaw = Math.toRadians(player.getViewYRot(partial)), side = side(player);
        Vec3 aim = player.getViewVector(partial), at = player.getEyePosition(partial).add(-Math.cos(yaw) * side, -DOWN, -Math.sin(yaw) * side);
        double range = level.clip(new ClipContext(at, at.add(aim.scale(RANGE)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getLocation().distanceTo(at);
        for (ShipEntity ship : Ships.in(level)) {
            if (!ship.isNear(player.position())) continue;
            Vec3 from = ship.drawnAt(at, partial), to = ship.drawnAt(at.add(aim), partial).subtract(from);
            range = ShipShape.get().lamps().reach(new P(from.x, from.y, from.z), new P(to.x, to.y, to.z), range);
        }
        return new Beam(at, aim, Math.min(range + BEYOND, RANGE));
    }

    /** The arm follows the look, so that the flashlight points where its light goes. */
    public static void pose(HumanoidModel<?> model, HumanoidRenderState state) {
        if (Flashlight.isLit(state.rightHandItemStack)) {
            model.rightArm.xRot = model.head.xRot - (float) Math.PI / 10;
            model.rightArm.yRot = model.head.yRot;
        }
        if (Flashlight.isLit(state.leftHandItemStack)) {
            model.leftArm.xRot = model.head.xRot - (float) Math.PI / 10;
            model.leftArm.yRot = model.head.yRot;
        }
    }
}
