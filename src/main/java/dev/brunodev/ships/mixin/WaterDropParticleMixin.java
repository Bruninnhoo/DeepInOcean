package dev.brunodev.ships.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.brunodev.ships.Sea;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.WaterDropParticle;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The game's own splashes end where the water is, not where its blocks are. */
@Mixin(WaterDropParticle.class)
abstract class WaterDropParticleMixin extends Particle {
    @Unique private double ships$rise;

    private WaterDropParticleMixin(ClientLevel level) {
        super(level, 0, 0, 0);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/particle/WaterDropParticle;y:D", opcode = Opcodes.GETFIELD, ordinal = 1))
    private double ships$block(double y) {
        ships$rise = Sea.rise(level, new Vec3(x, y, z), 1);
        return y - ships$rise;
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/particle/WaterDropParticle;y:D", opcode = Opcodes.GETFIELD, ordinal = 2))
    private double ships$height(double y) {
        return y - ships$rise;
    }
}
