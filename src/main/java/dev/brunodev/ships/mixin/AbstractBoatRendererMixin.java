package dev.brunodev.ships.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.brunodev.ships.Sea;
import dev.brunodev.ships.Ships;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.AbstractBoatRenderer;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Boats lie as the water under them does. */
@Mixin(AbstractBoatRenderer.class)
abstract class AbstractBoatRendererMixin {
    @Unique private static final ContextKey<Quaternionf> ships$LEAN = new ContextKey<>(dev.brunodev.ships.ShipsMod.id("lean"));

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;Lnet/minecraft/client/renderer/entity/state/BoatRenderState;F)V", at = @At("TAIL"))
    private void ships$lean(AbstractBoat boat, BoatRenderState state, float partial, CallbackInfo ci) {
        Vec3 slope = boat.isInWater() && Ships.of(boat) == null ? Sea.slope(boat.level(), new Vec3(state.x, state.y, state.z), partial) : Vec3.ZERO;
        state.setRenderData(ships$LEAN, slope.equals(Vec3.ZERO) ? null
            : new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f((float) -slope.x, 1, (float) -slope.z).normalize()));
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/BoatRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0))
    private void ships$lay(BoatRenderState state, PoseStack stack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        Quaternionf lean = state.getRenderData(ships$LEAN);
        if (lean != null) stack.rotate(lean);
    }
}
