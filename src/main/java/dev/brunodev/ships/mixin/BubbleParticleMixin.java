package dev.brunodev.ships.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.brunodev.ships.Sea;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BubbleParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Bubbles burst at the surface of the wave. */
@Mixin(BubbleParticle.class)
abstract class BubbleParticleMixin extends Particle {
    private BubbleParticleMixin(ClientLevel level) {
        super(level, 0, 0, 0);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/particle/BubbleParticle;y:D", opcode = Opcodes.GETFIELD, ordinal = 1))
    private double ships$block(double y) {
        return y - Sea.rise(level, new Vec3(x, y, z), 1);
    }
}
