package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.TimeEraseClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** During the local player's Time Erase, everything it captured glows (outlined through walls). */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$glowCaptured(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (TimeEraseClient.isCaptured(entity)) {
            cir.setReturnValue(true);
        }
    }
}
