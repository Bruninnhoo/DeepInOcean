package dev.brunodev.ships.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.brunodev.ships.Floater;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Water moved up is the same as whoever is in it moved down: the game goes on measuring in its flat water. */
@Mixin(EntityFluidInteraction.class)
abstract class EntityFluidInteractionMixin {
    private static final String UPDATE = "update(Lnet/minecraft/world/entity/Entity;Ljava/util/function/Predicate;)Z";

    @ModifyExpressionValue(method = UPDATE, at = {
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getFluidInteractionBox()Lnet/minecraft/world/phys/AABB;"),
        @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;")})
    private @Nullable AABB ships$box(@Nullable AABB box, @Local(argsOnly = true) Entity entity) {
        double rise = ((Floater) entity).ships$rise();
        return box == null || rise == 0 ? box : box.move(0, -rise, 0);
    }

    @ModifyExpressionValue(method = UPDATE, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyeY()D"))
    private double ships$eye(double y, @Local(argsOnly = true) Entity entity) {
        return y - ((Floater) entity).ships$rise();
    }
}
