package dev.brunodev.ships.mixin;

import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipShape;
import dev.brunodev.ships.Ships;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
    /** Rain stops at the ship's decks and roofs instead of falling through the rooms. */
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/ClientLevel;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int ships$roof(ClientLevel level, Heightmap.Types type, int x, int z) {
        int height = level.getHeight(type, x, z);
        for (ShipEntity ship : Ships.in(level)) {
            Vec3 l = ship.pose().toLocal(new Vec3(x + 0.5, 0, z + 0.5));
            double roof = ShipShape.get().roof(l.x, l.z);
            if (!Double.isNaN(roof)) height = Math.max(height, Mth.ceil(ship.getY() + roof));
        }
        return height;
    }
}
