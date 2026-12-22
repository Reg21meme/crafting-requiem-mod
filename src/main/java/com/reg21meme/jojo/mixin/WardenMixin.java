package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A warden doesn't notice an erased player (King Crimson's Time Erase): it decides who it may sniff out, get angry
 * at and attack with its own check, not the one every other mob uses. (Their vibrations are cancelled in
 * {@code TimeErase}, so it doesn't hear them either.)
 */
@Mixin(Warden.class)
abstract class WardenMixin {
    @Inject(method = "canTargetEntity", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$ignoreErased(@Nullable Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity != null && ErasedPlayers.isErased(entity)) {
            cir.setReturnValue(false);
        }
    }
}
