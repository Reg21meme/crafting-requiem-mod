package com.reg21meme.jojo.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StemBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Which fruit a melon or pumpkin stem grows, and the stem it turns into beside it: Accelerated World grows the fruit
 * itself ({@code AcceleratedWorld.growFruit}), since the stem's own random tick only tries one side, on a chance.
 */
@Mixin(StemBlock.class)
public interface StemBlockAccessor {
    @Accessor("fruit")
    ResourceKey<Block> craftingrequiem$getFruit();

    @Accessor("attachedStem")
    ResourceKey<Block> craftingrequiem$getAttachedStem();
}
