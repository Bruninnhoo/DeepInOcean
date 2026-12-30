package dev.brunodev.ships.mixin;

import dev.brunodev.ships.client.Hauling;
import dev.brunodev.ships.client.Ragdolls;
import dev.brunodev.ships.client.Torches;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    /** Whoever lost their footing hangs limp. */
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void ships$limp(HumanoidRenderState state, CallbackInfo ci) {
        Torches.pose((HumanoidModel<?>) (Object) this, state);
        Hauling.pose((HumanoidModel<?>) (Object) this, state);
        Ragdolls.bend((HumanoidModel<?>) (Object) this, state);
    }
}
