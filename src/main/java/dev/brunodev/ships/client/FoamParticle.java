package dev.brunodev.ships.client;

import dev.brunodev.ships.Sea;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Foam lying on the water: it opens up, falls apart, and rises and leans with the waves. */
final class FoamParticle extends SingleQuadParticle {
    private final SpriteSet sprites;
    private final float turned;
    /** Water without waves, where it simply stays. */
    private final boolean still;
    private Quaternionf lean = new Quaternionf(), oldLean = new Quaternionf();

    FoamParticle(ClientLevel level, double x, double y, double z, double size, SpriteSet sprites) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        quadSize = (float) size;
        lifetime = 22 + (int) (size * 10) + random.nextInt(8);
        turned = random.nextInt(4) * (float) Math.PI / 2;
        uvFlip = UvFlip.randomHorizontal(random);
        still = Sea.at(level, new Vec3(x, y, z), 1) == null;
        if (still) setPos(x, y + 0.03, z);
        else ride();
        yo = this.y;
        oldLean = lean;
        setSpriteFromAge(sprites);
    }

    private void ride() {
        Vec3 at = new Vec3(x, y, z);
        Sea.Wave wave = Sea.at(level, at, 1);
        if (wave == null) {   // a ship came over it
            remove();
            return;
        }
        // The waves curve and it is flat, so the bigger the higher
        setPos(x, wave.flat() + wave.rise() + 0.04 + quadSize * 0.03, z);
        Vec3 slope = Sea.slope(level, at, 1);
        lean = new Quaternionf().rotationTo(0, 1, 0, (float) -slope.x, 1, (float) -slope.z);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oldLean = lean;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        if (!still) ride();
        setSpriteFromAge(sprites);
    }

    @Override
    public void extract(QuadParticleRenderState state, Camera camera, float partial) {
        Quaternionf flat = new Quaternionf(oldLean).slerp(lean, partial).rotateY(turned);
        // Seen from above and from below: each side of the picture only shows from the front
        extractRotatedQuad(state, camera, new Quaternionf(flat).rotateX((float) Math.PI / 2), partial);
        extractRotatedQuad(state, camera, flat.rotateX((float) -Math.PI / 2), partial);
    }

    @Override
    protected Layer getLayer() {
        return Layer.OPAQUE;
    }
}
