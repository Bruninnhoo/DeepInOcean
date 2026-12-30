package dev.brunodev.ships.mixin;

import dev.brunodev.ships.client.SeaMarks;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.WaterFluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Water out at sea is marked for the shader to move it. */
@Mixin(FluidRenderer.class)
abstract class FluidRendererMixin {
    @Unique private final SeaMarks ships$marks = new SeaMarks();
    @Unique private @Nullable BlockAndTintGetter ships$level;
    @Unique private @Nullable BlockPos ships$pos;

    @Inject(method = "tesselate", at = @At("HEAD"))
    private void ships$start(BlockAndTintGetter level, BlockPos pos, FluidRenderer.Output output, BlockState state, FluidState fluid, CallbackInfo ci) {
        ships$level = fluid.getType() instanceof WaterFluid ? level : null;
        ships$pos = pos;
    }

    @ModifyArg(method = "addFace", index = 4, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/block/FluidRenderer$Output;put(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;FFFLnet/minecraft/client/resources/model/geometry/BakedQuad;III)V"))
    private BakedQuad ships$mark(BakedQuad quad) {
        return ships$level == null ? quad : ships$marks.mark(ships$level, ships$pos, quad);
    }
}
