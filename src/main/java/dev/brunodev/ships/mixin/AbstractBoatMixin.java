package dev.brunodev.ships.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.brunodev.ships.Floater;
import dev.brunodev.ships.Sea;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Boats measure the water by themselves; they too are told that they are where they would be in flat water. */
@Mixin(AbstractBoat.class)
abstract class AbstractBoatMixin {
    /** How deep a boat lies in the water. */
    @Unique private static final double ships$AFLOAT = 0.35;

    @Shadow private double waterLevel;

    @Inject(method = "tick", at = @At("HEAD"))
    private void ships$wave(CallbackInfo ci) {
        Floater floater = (Floater) this;
        AbstractBoat self = (AbstractBoat) (Object) this;
        boolean fresh = floater.ships$rise() == 0;
        floater.ships$ride();
        if (!fresh || floater.ships$rise() <= 0 || !self.isLocalInstanceAuthoritative()) return;
        // Put down on the flat blocks with a crest over them: it would start under water, and boats never come up from there
        Sea.Wave wave = Sea.at(self.level(), self.position(), 2);
        if (wave == null || self.getY() < wave.flat() - 1) return;
        double lift = wave.flat() + wave.rise() - ships$AFLOAT - self.getY();
        if (lift > 0 && self.level().noCollision(self, self.getBoundingBox().move(0, lift, 0))) self.setPos(self.getX(), self.getY() + lift, self.getZ());
    }

    @ModifyExpressionValue(method = {"checkInWater", "isUnderwater", "getWaterLevelAbove"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private AABB ships$box(AABB box) {
        double rise = ((Floater) this).ships$rise();
        return rise == 0 ? box : box.move(0, -rise, 0);
    }

    @Inject(method = "checkInWater", at = @At("RETURN"))
    private void ships$level(CallbackInfoReturnable<Boolean> cir) {
        waterLevel += ((Floater) this).ships$rise();
    }

    @ModifyReturnValue(method = "getWaterLevelAbove", at = @At("RETURN"))
    private float ships$above(float y) {
        return y + (float) ((Floater) this).ships$rise();
    }
}
