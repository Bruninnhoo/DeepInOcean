package dev.brunodev.ships.client;

import dev.brunodev.ships.Sea;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** A few drops that fly, fall, and vanish in the water or on the deck. */
final class SprayParticle extends SingleQuadParticle {
    SprayParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
        setParticleSpeed(xd, yd, zd);
        setSize(0.05f, 0.05f);
        gravity = 0.55f;
        friction = 0.97f;
        quadSize = 0.12f + random.nextFloat() * 0.16f;
        lifetime = 40 + random.nextInt(20);
        uvFlip = UvFlip.random(random);
    }

    @Override
    public void tick() {
        super.tick();
        if (removed || yd > 0) return;
        if (onGround) {
            remove();
            return;
        }
        Vec3 at = new Vec3(x, y, z);
        for (ShipEntity ship : Ships.in(level)) {
            if (!ship.isInside(at)) continue;
            // From a burst pipe: there is a floor, or water, below, and the sea does not count
            if (ship.pose().toLocal(at).y < ShipModel.LOWER + ship.pipes().level() + 0.05) remove();
            return;
        }
        Sea.Wave wave = Sea.at(level, at, 1);
        BlockPos pos = BlockPos.containing(at);
        if (wave != null ? y > wave.flat() + wave.rise() : y > pos.getY() + level.getFluidState(pos).getHeight(level, pos)) return;
        if (wave != null && random.nextInt(6) == 0) level.addParticle(ShipsMod.FOAM.get(), x, y, z, 0.25 + random.nextDouble() * 0.3, 0, 0);
        remove();
    }

    @Override
    public float getQuadSize(float partial) {
        // Drops fall apart on their way
        return quadSize * (1 - 0.4f * Math.min((age + partial) / lifetime, 1));
    }

    @Override
    protected Layer getLayer() {
        return Layer.OPAQUE;
    }
}
