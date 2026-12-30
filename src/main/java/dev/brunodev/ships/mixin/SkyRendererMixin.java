package dev.brunodev.ships.mixin;

import dev.brunodev.ships.client.Night;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
    /** Dark nights. */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void ships$night(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        Night.darken(state, partial);
    }
}
