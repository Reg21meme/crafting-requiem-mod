package com.reg21meme.jojo.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A lightning bolt's copper scraping, which {@link LightningBoltMixin} still runs for every bolt but Calamity's. */
@Mixin(LightningBolt.class)
public interface LightningBoltInvoker {
    @Invoker("clearCopperOnLightningStrike")
    static void craftingrequiem$clearCopper(Level level, BlockPos pos) {
        throw new AssertionError();
    }
}
