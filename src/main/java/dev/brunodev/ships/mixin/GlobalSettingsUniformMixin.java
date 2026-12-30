package dev.brunodev.ships.mixin;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.brunodev.ships.client.ClientSea;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Room for the sea behind the game's own globals; our globals.glsl knows about it. */
@Mixin(GlobalSettingsUniform.class)
abstract class GlobalSettingsUniformMixin {
    @Shadow @Final public static int UBO_SIZE;
    @Shadow @Final private GpuBuffer buffer;

    @ModifyArg(method = "<init>", index = 2, at = @At(value = "INVOKE",
        target = "Lcom/mojang/renderpearl/api/device/GpuDevice;createBuffer(Ljava/util/function/Supplier;IJ)Lcom/mojang/renderpearl/api/buffers/GpuBuffer;"))
    private long ships$bigger(long size) {
        return size + ClientSea.SIZE;
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void ships$sea(int width, int height, double glint, long gameTime, float partial, int blur, Vec3 camera, boolean rgss, CallbackInfo ci) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder data = Std140Builder.onStack(stack, ClientSea.SIZE);
            ClientSea.write(data, camera, partial);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(UBO_SIZE, ClientSea.SIZE), data.get());
        }
    }
}
