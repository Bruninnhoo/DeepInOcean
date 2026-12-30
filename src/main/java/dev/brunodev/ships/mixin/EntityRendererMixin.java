package dev.brunodev.ships.mixin;

import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.client.Night;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    /** The ship's lamps are not blocks: light whoever is near them ourselves. */
    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void ships$lamps(Entity entity, float partial, CallbackInfoReturnable<Integer> cir) {
        if (entity instanceof ShipEntity) return;
        for (ShipEntity ship : Ships.in(entity.level())) {
            if (!ship.isNear(entity.position())) continue;
            Vec3 l = ship.drawnAt(entity.position(), partial).add(0, Math.max(0.1, entity.getBbHeight() * 0.6), 0);
            int light = cir.getReturnValue(), lamps = Math.round(ship.lampLight(l, Night.depth(partial)) * 16);
            cir.setReturnValue(LightCoordsUtil.smoothPack(Math.max(LightCoordsUtil.smoothBlock(light), lamps), LightCoordsUtil.smoothSky(light)));
        }
    }
}
