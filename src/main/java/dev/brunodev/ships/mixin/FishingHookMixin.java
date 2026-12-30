package dev.brunodev.ships.mixin;

import dev.brunodev.ships.Sea;
import dev.brunodev.ships.Ships;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The hook does everything by the block it is in: for its tick, it is put where it would be in flat water. */
@Mixin(FishingHook.class)
abstract class FishingHookMixin {
    /** The wave under it when it last moved, and how far it is put down right now. */
    @Unique private double ships$rise, ships$down;

    @Inject(method = "tick", at = @At("HEAD"))
    private void ships$flat(CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        Sea.Wave wave = self.getHookedIn() != null || self.onGround() || Ships.of(self) != null ? null : Sea.at(self.level(), self.position(), 2);
        double now = wave == null ? 0 : wave.rise();
        // It lies so high in the water that the game often takes it for dry: what counts is how far it is from the surface
        boolean afloat = wave != null && (self.isInWater() || Math.abs(self.getY() - ships$rise - wave.flat()) < 0.6);
        // Once afloat it stays as deep as it was and goes along with the water
        ships$down = now != 0 && ships$rise != 0 && afloat ? ships$rise : now;
        ships$rise = now;
        if (ships$down != 0) self.setPos(self.getX(), self.getY() - ships$down, self.getZ());
    }

    /** The fish leaves its trail on the wave. */
    @ModifyArg(method = "catchingFish", index = 2, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private double ships$trail(ParticleOptions type, double x, double y, double z, int count, double xd, double yd, double zd, double speed) {
        return y + Sea.rise(((FishingHook) (Object) this).level(), new Vec3(x, y, z), 1);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void ships$back(CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        if (ships$down != 0 && !self.isRemoved()) self.setPos(self.getX(), self.getY() + ships$rise, self.getZ());
    }
}
