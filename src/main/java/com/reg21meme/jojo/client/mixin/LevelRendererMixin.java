package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.AcceleratedSkyClient;
import com.reg21meme.jojo.client.RainfallClient;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Accelerated World's rushing clouds: {@code renderClouds} places the clouds from the camera's x plus their drift
 * ({@code (camX + ticks * 0.03) / 12}), and uses the camera's x for nothing else, so pushing it on by
 * {@link AcceleratedSkyClient#cloudOffset} moves the clouds on as if more time had passed.
 *
 * <p>Wonder of U's Rainfall: what falls in each column, for the rain and snow drawn round the camera and for the rain's
 * splashes and sound, is {@link RainfallClient#precipitationAt}'s (rain in its circle in any biome, none outside unless
 * the real weather has some).
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double craftingrequiem$rushClouds(double camX) {
        return camX + AcceleratedSkyClient.cloudOffset();
    }

    @Redirect(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;hasPrecipitation()Z"))
    private boolean craftingrequiem$rainfallColumns(Biome biome) {
        return biome.hasPrecipitation() || RainfallClient.any(); // each column's own answer comes next
    }

    @Redirect(method = {"renderSnowAndRain", "tickRain"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation craftingrequiem$rainfall(Biome biome, BlockPos pos) {
        return RainfallClient.precipitationAt(biome, pos);
    }
}
