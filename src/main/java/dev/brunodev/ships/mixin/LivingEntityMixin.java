package dev.brunodev.ships.mixin;

import dev.brunodev.ships.Rider;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Ships;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    /** The ladders on the hull. */
    @Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
    private void ships$climb(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (cir.getReturnValue() || self.isSpectator()) return;
        for (ShipEntity ship : Ships.in(self.level())) {
            if (ship.isNear(self.position()) && ShipShape.get().isLadder(ship.pose().toLocal(self.position()))) cir.setReturnValue(true);
        }
    }

    /** Others aboard: legs move by what they walk on the deck, not by what the ship travels. */
    @ModifyVariable(method = "updateWalkAnimation", at = @At("HEAD"), argsOnly = true)
    private float ships$walk(float distance) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() || self.isLocalInstanceAuthoritative()) return distance;
        ShipEntity ship = Ships.of(self);
        if (ship == null) return distance;
        Rider rider = ship.riders().get(self.getId());
        return rider.walked;
    }

    /** And their body follows their steps over the deck: the game only looks at how far they get within a tick, which is nowhere. */
    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;tickHeadTurn(F)V"))
    private float ships$body(float way) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (way != self.yBodyRot || !self.level().isClientSide() || self.isLocalInstanceAuthoritative()) return way;   // a blow turns the body by itself
        ShipEntity ship = Ships.of(self);
        Rider rider = ship == null ? null : ship.riders().get(self.getId());
        return rider == null || rider.walked < 0.05f ? way : Rider.heading(ship.pose().rotate(rider.step), self.getYRot());
    }
}
