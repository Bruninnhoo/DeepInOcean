package dev.brunodev.ships.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.brunodev.ships.Catch;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.item.ItemEntity;

/** Living fish lie on their side on the deck and thrash about, instead of floating in the air like other items. */
public final class Flopping {
    /** How far it is bent right now, in degrees. */
    private static final ContextKey<Float> BEND = new ContextKey<>(ShipsMod.id("bend"));

    private Flopping() {}

    static void extract(ItemEntity item, EntityRenderState state) {
        if (!item.getItem().has(ShipsMod.LIVELY.get())) return;
        // Bursts with pauses, each fish at its own time
        double t = state.ageInTicks + item.getId() * 37;
        double effort = Catch.isLively(item.getItem()) ? 0.25 + 0.75 * Math.max(0, Math.sin(t * 0.11)) : 0;
        state.setRenderData(BEND, (float) (Math.sin(t * 1.4) * 32 * effort));
    }

    /** @return whether this item is drawn as a fish on the floor */
    public static boolean lay(EntityRenderState state, float turn, PoseStack stack) {
        Float bend = state.getRenderData(BEND);
        if (bend == null) return false;
        stack.translate(0, 0.05f + Math.abs(bend) * 0.003f, 0);
        stack.rotate(Axis.YP.rotationDegrees(turn * 57.3f + bend));
        stack.rotate(Axis.XP.rotationDegrees(90 + bend * 0.3f));
        return true;
    }
}
