package dev.brunodev.ships.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.brunodev.ships.DeckCollision;
import dev.brunodev.ships.Floater;
import dev.brunodev.ships.Rider;
import dev.brunodev.ships.Sea;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.Splash;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin implements Floater {
    @Shadow protected abstract Vec3 collide(Vec3 movement);

    @Unique private double ships$rise;
    /** Ticks since it was last in the water: who bobs out for a moment still goes up with the wave, instead of ending up under it. */
    @Unique private int ships$dry = 99;

    @Override
    public double ships$rise() {
        return ships$rise;
    }

    @Override
    public void ships$ride() {
        Entity self = (Entity) (Object) this;
        double before = ships$rise;
        ships$dry = self.isInWater() ? 0 : Math.min(ships$dry + 1, 99);
        ships$rise = self instanceof ShipEntity || self.noPhysics && !(self instanceof ItemEntity) || Ships.of(self) != null ? 0 : Sea.rise(self.level(), self.position(), 2);
        // Things come and go on the client by themselves; what others steer is told to us
        boolean ours = self.isLocalInstanceAuthoritative() || self.level().isClientSide() && (self instanceof ItemEntity || self instanceof ExperienceOrb);
        if (before == 0 || ships$rise == 0 || !ours || self.isPassenger() || self.onGround() || ships$dry > 6
            || self instanceof Player p && p.getAbilities().flying) return;
        double lift = Math.clamp(ships$rise - before, -1.5, 1.5);
        self.setPos(self.position().add(collide(new Vec3(0, lift, 0))));
    }

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void ships$wave(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        // These have their own moment for it
        if (!(self instanceof ItemEntity || self instanceof AbstractBoat || self instanceof FishingHook)) ships$ride();
    }

    /** Whoever is aboard keeps their place on the deck, and still turns. */
    @WrapOperation(method = "commonTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/InterpolationHandler;interpolate()V"))
    private void ships$turn(InterpolationHandler news, Operation<Void> original) {
        Entity self = (Entity) (Object) this;
        if (self instanceof LivingEntity && !self.isLocalInstanceAuthoritative() && Ships.of(self) != null) Rider.turn(self, news);
        else original.call(news);
    }

    /** Swimming starts where the water is, not where its blocks are. */
    @ModifyArg(method = "updateSwimming", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
    private BlockPos ships$swim(BlockPos pos) {
        Entity self = (Entity) (Object) this;
        return ships$rise == 0 ? pos : BlockPos.containing(self.getX(), self.getY() - ships$rise, self.getZ());
    }

    @ModifyVariable(method = "doWaterSplashEffect", at = @At("STORE"), name = "yt")
    private float ships$splash(float y) {
        return y + (float) ships$rise;
    }

    @Inject(method = "doWaterSplashEffect", at = @At("TAIL"))
    private void ships$crown(CallbackInfo ci, @Local(name = "yt") float y) {
        Splash.of((Entity) (Object) this, y);
    }

    /** Below the deck of a ship nobody is in the water, though the sea around it does not know that. */
    @Inject(method = "getFluidInteractionBox", at = @At("HEAD"), cancellable = true)
    private void ships$dry(CallbackInfoReturnable<@Nullable AABB> cir) {
        Entity self = (Entity) (Object) this;
        for (ShipEntity ship : Ships.in(self.level())) if (ship.isInside(self.position())) cir.setReturnValue(null);
    }

    /** Ships are solid. Not for players on the server: it sees the ship ahead of what they see, and would "correct" them. */
    @Inject(method = "collide", at = @At("RETURN"), cancellable = true)
    private void ships$collide(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        if (self instanceof ServerPlayer || self instanceof ShipEntity) return;
        Vec3 before = cir.getReturnValue();
        Vec3 after = DeckCollision.collide(self, before);
        if (after != before) cir.setReturnValue(after);
    }
}
