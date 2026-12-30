package dev.brunodev.ships.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.brunodev.ships.AnchovaBody;
import dev.brunodev.ships.Shopkeeper;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/** Draws {@link AnchovaBody} where the shopkeeper stands. */
final class ShopkeeperRenderer extends EntityRenderer<Shopkeeper, ShopkeeperRenderer.State> {
    private static final RenderType SKIN = RenderTypes.entityCutoutCull(ShipsMod.id("textures/entity/anchova.png"));

    static final class State extends EntityRenderState {
        private float yaw;
        private AnchovaBody.Look look = new AnchovaBody.Look(0, 0, 0, 0, 0, 0, 0);
    }

    private final AnchovaBody body = new AnchovaBody();

    ShopkeeperRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.7f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Shopkeeper keeper, State state, float partial) {
        super.extractRenderState(keeper, state, partial);
        state.yaw = keeper.getYRot();
        state.look = keeper.look(partial);
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector collector, CameraRenderState camera) {
        stack.pushPose();
        stack.rotate(Axis.YP.rotationDegrees(-state.yaw));
        ShipRenderer.Baked now = new ShipRenderer.Baked(body.pose(state.look));
        int light = state.lightCoords;
        collector.submitCustomGeometry(stack, SKIN, (pose, buffer) -> now.render(pose, buffer, light, true, null, 0, 0));
        stack.popPose();
        super.submit(state, stack, collector, camera);
    }
}
