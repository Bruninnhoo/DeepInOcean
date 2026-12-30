package dev.brunodev.ships.mixin;

import dev.brunodev.ships.DeckCollision;
import dev.brunodev.ships.Floater;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.Ships;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
    /**
     * The server does not see the deck under a player (see EntityMixin), so there they would fall faster and faster, and look for things to pick up
     * blocks below their feet. Their client says where they are; what pushes them only waits here to be sent.
     */
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void ships$stand(Vec3 input, CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer self) || Ships.of(self) == null) return;
        if (!self.syncVelocity) self.setDeltaMovement(self.getDeltaMovement().scale(0.5));
        ci.cancel();
    }

    /** Swimming upwards stops at the surface of the wave. */
    @ModifyArg(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
    private BlockPos ships$surface(BlockPos pos) {
        Player self = (Player) (Object) this;
        double rise = ((Floater) self).ships$rise();
        return rise == 0 ? pos : BlockPos.containing(self.getX(), self.getY() + 0.9 - rise, self.getZ());
    }

    /** Sneaking: the deck counts as floor, otherwise nobody could walk crouched aboard. */
    @Inject(method = "canFallAtLeast", at = @At("RETURN"), cancellable = true)
    private void ships$edge(double dx, double dz, double minHeight, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) return;
        Player self = (Player) (Object) this;
        for (ShipEntity ship : Ships.in(self.level())) {
            if (!ship.isNear(self.position())) continue;
            Vec3 local = ship.pose().toLocal(self.position().add(dx, 0, dz));
            if (DeckCollision.supported(ship, self, local, minHeight + 1e-6)) cir.setReturnValue(false);
        }
    }
}
