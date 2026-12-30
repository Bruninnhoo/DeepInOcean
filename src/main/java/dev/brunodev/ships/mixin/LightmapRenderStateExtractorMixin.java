package dev.brunodev.ships.mixin;

import dev.brunodev.ships.client.Night;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapRenderStateExtractorMixin {
    /** Dark nights. */
    @Inject(method = "extract", at = @At("TAIL"))
    private void ships$night(LightmapRenderState state, float partial, CallbackInfo ci) {
        if (state.needsUpdate) Night.darken(state, partial);
    }
}
