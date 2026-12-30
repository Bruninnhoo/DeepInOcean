package dev.brunodev.ships.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** The wrong face over a friend's own, for whoever has lost their mind. */
final class FacelessLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier FACE = ShipsMod.id("textures/entity/face.png");

    FacelessLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer);
    }

    @Override
    public void submit(PoseStack stack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible || !Visions.isFaceless(state.id)) return;
        collector.order(1).submitModel(getParentModel(), state, stack, RenderTypes.entityCutout(FACE), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
    }
}
