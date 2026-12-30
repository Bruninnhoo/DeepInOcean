package dev.brunodev.ships.client;

import dev.brunodev.ships.Sea;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.model.quad.BakedColors;

/**
 * Tells the shader how much each corner of the water may move: not at all at the shore, fully out at sea. It travels in the alpha of the
 * corner's color, 255 to 240, which is next to invisible should another shader draw it. Depends on the corner alone, so that faces,
 * and chunks, always fit together. One of these per chunk section being built.
 */
public final class SeaMarks {
    private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    public SeaMarks() {
        known.defaultReturnValue(-1);
    }

    public BakedQuad mark(BlockAndTintGetter level, BlockPos pos, BakedQuad quad) {
        int[] colors = new int[4];
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            var p = quad.position(i);
            int open = p.y() < 0.5f ? 0 : open(level, pos.getX() + Math.round(p.x()), pos.getY(), pos.getZ() + Math.round(p.z()));
            any |= open > 0;
            colors[i] = 255 - open << 24 | 0xFFFFFF;
        }
        if (!any) return quad;
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(), quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
            quad.direction(), quad.materialInfo(), quad.bakedNormals(), BakedColors.of(colors[0], colors[1], colors[2], colors[3]));
    }

    private int open(BlockAndTintGetter level, int x, int y, int z) {
        long key = BlockPos.asLong(x, y, z);
        int open = known.get(key);
        if (open < 0) known.put(key, open = Sea.measure(level, at, x, y, z));
        return open;
    }
}
