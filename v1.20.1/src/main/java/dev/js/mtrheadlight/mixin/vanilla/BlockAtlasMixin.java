package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.BlockAtlasBudget;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.texture.SpriteLoader;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(SpriteLoader.class)
public abstract class BlockAtlasMixin {
    @Accessor("id")
    protected abstract Identifier mtrlte$getAtlasId();

    @Accessor("maxTextureSize")
    protected abstract int mtrlte$getTextureLimit();

    @ModifyVariable(method = "stitch", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private List<SpriteContents> mtrlte$fitBlockAtlas(List<SpriteContents> sprites,
                                                      List<SpriteContents> original, int mipLevel) {
        if (!"minecraft:textures/atlas/blocks.png".equals(mtrlte$getAtlasId().toString())) return sprites;
        return BlockAtlasBudget.fit(sprites, mipLevel, mtrlte$getTextureLimit());
    }
}
