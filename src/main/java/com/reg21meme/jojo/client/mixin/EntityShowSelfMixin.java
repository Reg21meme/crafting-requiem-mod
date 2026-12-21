package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An erased player is invisible (so nobody sees even their shadow), but on their own screen they still
 * see themselves, e.g. in third person, unless they really drank invisibility.
 */
@Mixin(Entity.class)
abstract class EntityShowSelfMixin {
    @Inject(method = "isInvisible", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$seeYourself(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() != null && self.level().isClientSide() && self == Minecraft.getInstance().player
                && ErasedPlayers.isErased(self) && !((LivingEntity) self).hasEffect(MobEffects.INVISIBILITY)) {
            cir.setReturnValue(false);
        }
    }
}
