package dev.brunodev.ships.mixin;

import dev.brunodev.ships.Floater;
import dev.brunodev.ships.Ships;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;

    /** On top of a wave there is only air around, but nobody is flying. */
    @Inject(method = "noBlocksAround", at = @At("HEAD"), cancellable = true)
    private void ships$afloat(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (((Floater) entity).ships$rise() != 0 && entity.isInWater()) cir.setReturnValue(false);
    }

    /** Aboard, DeckMove says where the player is; from the normal packet only the look direction counts. */
    @Inject(method = "handlePlayerPositionChange", at = @At("HEAD"), cancellable = true)
    private void ships$aboard(double x, double y, double z, float yRot, float xRot, boolean onGround, boolean horizontalCollision, CallbackInfo ci) {
        if (Ships.of(player) == null) return;
        player.absSnapRotationTo(Mth.wrapDegrees(yRot), Mth.wrapDegrees(xRot));
        clientIsFloating = false;
        ci.cancel();
    }
}
