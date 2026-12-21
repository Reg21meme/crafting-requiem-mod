package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An erased player (King Crimson's Time Erase) gives nothing away: no sprint dust, and no flames on them if they
 * walk through fire (it can't hurt them, but they still catch fire).
 */
@Mixin(Entity.class)
abstract class EntityMixin {
    @Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$noDustWhileErased(CallbackInfoReturnable<Boolean> cir) {
        if (ErasedPlayers.isErased((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "displayFireAnimation", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$noFlamesWhileErased(CallbackInfoReturnable<Boolean> cir) {
        if (ErasedPlayers.isErased((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
