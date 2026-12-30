package dev.brunodev.ships.client;

import dev.brunodev.ships.Afogado;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.Level;

/** The drowned man is drawn like any player, in the skin of one of the crew, until he shows his own. */
final class DrownedFigure extends PlayerModel {
    private static final Identifier ROTTEN = ShipsMod.id("textures/entity/afogado.png");

    static final class State extends AvatarRenderState {
        private int act;
        private float time;

        boolean isHidden() {
            return Afogado.isHidden(act);
        }

        boolean isSlim() {
            return isHidden() && skin.model() == PlayerModelType.SLIM;
        }

        Identifier texture() {
            return isHidden() ? skin.body().texturePath() : ROTTEN;
        }
    }

    DrownedFigure(EntityRendererProvider.Context context, boolean slim) {
        super(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
    }

    static State of(Level level, Afogado.Status it, float time) {
        State state = new State();
        PlayerSkin skin = level.getEntity(it.mimic()) instanceof AbstractClientPlayer mate ? mate.getSkin() : DefaultPlayerSkin.getDefaultSkin();
        state.skin = skin;
        state.act = it.state();
        state.time = time;
        boolean walks = switch (it.state()) {
            case Afogado.WALKS, Afogado.SNEAKS, Afogado.HUNTS, Afogado.HOLDS, Afogado.BLINDED, Afogado.FLEES -> true;
            default -> false;
        };
        boolean slow = it.state() == Afogado.HOLDS || it.state() == Afogado.BLINDED;
        state.walkAnimationPos = time * (slow ? 0.35f : 0.75f);
        state.walkAnimationSpeed = walks ? slow ? 0.4f : 0.7f : 0;
        return state;
    }

    @Override
    public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        if (!(state instanceof State it)) return;
        float t = it.time;
        switch (it.act) {
            // Busy with something at the rail
            case Afogado.WORKS -> {
                rightArm.xRot = -0.85f + 0.3f * Mth.sin(t * 0.22f);
                leftArm.xRot = -0.85f - 0.3f * Mth.sin(t * 0.22f);
                head.xRot = 0.45f;
            }
            case Afogado.SHOWN -> {
                rightArm.zRot = 0.5f + 0.1f * Mth.sin(t * 1.9f);
                leftArm.zRot = -0.5f - 0.1f * Mth.cos(t * 1.7f);
            }
            case Afogado.HUNTS, Afogado.HOLDS -> {
                rightArm.xRot = -1.5f + 0.1f * Mth.sin(t * 0.5f);
                leftArm.xRot = -1.5f - 0.1f * Mth.sin(t * 0.43f);
                rightArm.yRot = -0.15f;
                leftArm.yRot = 0.15f;
            }
            // Come here
            case Afogado.WAVES -> {
                rightArm.xRot = -2.7f;
                rightArm.zRot = 0.25f + 0.35f * Mth.sin(t * 0.3f);
                head.xRot = 0.1f;
            }
            // By his hands on the rail
            case Afogado.HANGS -> {
                rightArm.xRot = -2.3f;
                leftArm.xRot = -2.3f;
                head.xRot = -0.05f;
                head.yRot = 0.25f * Mth.sin(t * 0.04f);
            }
            // An arm before his eyes
            case Afogado.BLINDED -> {
                rightArm.xRot = -2f;
                rightArm.yRot = -0.75f;
                leftArm.xRot = -0.9f + 0.2f * Mth.sin(t * 0.9f);
                head.xRot = 0.4f;
                head.yRot = 0.4f;
            }
            case Afogado.LEAPS -> rightArm.xRot = leftArm.xRot = -2.9f;
            default -> {}
        }
    }
}
