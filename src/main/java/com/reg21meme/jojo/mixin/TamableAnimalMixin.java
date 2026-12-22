package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An erased player's pets (cats, wolves, parrots) don't follow them or teleport to them, which would give away where
 * they are: they wait, as they do for an owner in spectator mode.
 */
@Mixin(TamableAnimal.class)
abstract class TamableAnimalMixin {
    @Inject(method = "unableToMoveToOwner", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$stayWhileOwnerErased(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity owner = ((TamableAnimal) (Object) this).getOwner();
        if (owner != null && ErasedPlayers.isErased(owner)) {
            cir.setReturnValue(true);
        }
    }
}
