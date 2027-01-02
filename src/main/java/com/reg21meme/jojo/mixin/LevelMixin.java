package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.wonderofu.Rainfall;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Wonder of U's Rainfall: inside its circle {@code isRainingAt} says it rains (under the open sky, unless it's cold enough
 * to snow) whatever the real weather, on the server ({@link Rainfall#rainingAt}) and on the clients told about it
 * ({@link Rainfall#clientRain}), so living things feel it as they would real rain. Blocks only react to rain while the
 * level itself rains ({@code isRaining}), which this leaves alone.
 */
@Mixin(Level.class)
abstract class LevelMixin {
    @Inject(method = "isRainingAt", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$rainfall(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        Boolean raining = level.isClientSide ? Rainfall.clientRain.apply(level, pos) : Rainfall.rainingAt(level, pos);
        if (raining != null) {
            cir.setReturnValue(raining);
        }
    }
}
