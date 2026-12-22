package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.AcceleratedSkyClient;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Accelerated World's rushing clouds: {@code renderClouds} places the clouds from the camera's x plus their drift
 * ({@code (camX + ticks * 0.03) / 12}), and uses the camera's x for nothing else, so pushing it on by
 * {@link AcceleratedSkyClient#cloudOffset} moves the clouds on as if more time had passed.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double craftingrequiem$rushClouds(double camX) {
        return camX + AcceleratedSkyClient.cloudOffset();
    }
}
