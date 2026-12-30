package dev.brunodev.ships.mixin;

import dev.brunodev.ships.Sea;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.client.Ragdolls;
import dev.brunodev.ships.ShipPose;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.Tilt;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow private @Nullable Entity entity;
    @Shadow private Vec3 position;
    @Shadow private Quaternionf rotation;

    @Shadow protected abstract void setRotation(float yRot, float xRot, float roll);

    @Shadow protected abstract void setPosition(Vec3 position);

    @Unique private float ships$partial = 1;

    /** No underwater fog in the rooms below the deck. */
    @Inject(method = "calculateFogType", at = @At("HEAD"), cancellable = true)
    private void ships$dry(CallbackInfoReturnable<FogType> cir) {
        if (entity == null) return;
        for (ShipEntity ship : Ships.in(entity.level())) {
            if (ship.isNear(position) && ShipShape.isInside(ship.drawnAt(position, ships$partial))) cir.setReturnValue(FogType.NONE);
        }
    }

    /** Under water is under the waves. */
    @Inject(method = "calculateFogType", at = @At("HEAD"), cancellable = true)
    private void ships$waves(CallbackInfoReturnable<FogType> cir) {
        if (entity == null || cir.isCancelled()) return;
        Sea.Wave wave = Sea.at(entity.level(), position, ships$partial);
        if (wave != null) cir.setReturnValue(position.y < wave.flat() + wave.rise() ? FogType.WATER : FogType.NONE);
    }

    /** Seen from outside, the camera stays in the room instead of going through the ship's walls. */
    @Inject(method = "getMaxZoom", at = @At("RETURN"), cancellable = true)
    private void ships$walls(float distance, CallbackInfoReturnable<Float> cir) {
        ShipEntity ship = entity == null ? null : Ships.of(entity);
        if (ship != null && ship.clings(entity.getId()) != null) return;   // in the water
        if (ship == null) return;
        float far = cir.getReturnValue();
        Vec3 back = new Vec3(rotation.transform(new Vector3f(0, 0, 1)));   // the camera looks along -Z
        double clear = ShipShape.get().clear(ship.drawnAt(position, ships$partial), ship.drawnAt(position.add(back.scale(far + 0.2)), ships$partial)) * (far + 0.2) - 0.2;
        if (clear < far) cir.setReturnValue((float) Math.max(0.1, clear));
    }

    /** Aboard, the camera tilts with the ship: the deck stays still under your feet and the horizon sways. */
    @Inject(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER))
    private void ships$tilt(float partial, CallbackInfo ci) {
        ships$partial = partial;
        ShipEntity ship = entity == null ? null : Ships.of(entity);
        if (ship != null && ship.clings(entity.getId()) != null) return;   // in the water
        if (ship == null) return;
        ShipPose pose = ship.pose(partial);
        Tilt tilt = ship.tilt(partial);
        setPosition(pose.toWorld(tilt.apply(Ragdolls.eye(entity, pose.toLocal(position), partial))));
        float yaw = (float) Math.toRadians(-pose.yaw());
        Quaternionf q = new Quaternionf().rotateY(yaw).mul(tilt.rotation()).rotateY(-yaw).mul(rotation);
        Vector3f angles = q.getEulerAnglesYXZ(new Vector3f());
        setRotation(180 - (float) Math.toDegrees(angles.y), -(float) Math.toDegrees(angles.x), -(float) Math.toDegrees(angles.z));
    }
}
