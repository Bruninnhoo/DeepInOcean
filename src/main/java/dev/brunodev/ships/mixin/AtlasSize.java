package dev.brunodev.ships.mixin;

import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextureAtlas.class)
public interface AtlasSize {
    @Accessor("width")
    int ships$width();

    @Accessor("height")
    int ships$height();

    /** The last of its smaller copies. */
    @Accessor("maxMipLevel")
    int ships$smallest();
}
