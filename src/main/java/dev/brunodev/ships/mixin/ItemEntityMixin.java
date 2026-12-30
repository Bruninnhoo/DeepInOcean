package dev.brunodev.ships.mixin;

import dev.brunodev.ships.Catch;
import dev.brunodev.ships.Floater;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
    /** Late: items forget halfway through the tick where they came from, and would be drawn jumping. */
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;updateFluidInteraction()Z"))
    private void ships$wave(CallbackInfo ci) {
        ((Floater) this).ships$ride();
    }

    /** Living fish do not lie down in a neat stack. */
    @Inject(method = "isMergable", at = @At("HEAD"), cancellable = true)
    private void ships$alive(CallbackInfoReturnable<Boolean> cir) {
        if (Catch.isLively(((ItemEntity) (Object) this).getItem())) cir.setReturnValue(false);
    }
}
