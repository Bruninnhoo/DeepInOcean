package dev.brunodev.ships.mixin;

import dev.brunodev.ships.client.HelmControls;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ClientInput.class)
abstract class ClientInputMixin implements HelmControls.StillInput {
    @Shadow protected Vec2 moveVector;

    @Override
    public void ships$stop() {
        moveVector = Vec2.ZERO;
    }
}
