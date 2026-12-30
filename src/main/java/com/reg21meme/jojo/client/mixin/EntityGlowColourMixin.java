package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.client.OmamoriClient;
import com.reg21meme.jojo.client.TimeEraseClient;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The glow outline of what the local player's Time Erase captured is red, whatever its team; whoever their Omamori
 * picks out is green if they protect it, red if not.
 */
@Mixin(Entity.class)
abstract class EntityGlowColourMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$redWhenCaptured(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level().isClientSide() && TimeEraseClient.isCaptured(self)) {
            cir.setReturnValue(ModColors.TIME_ERASE_OUTLINE & 0xFFFFFF);
        } else if (self.level().isClientSide() && OmamoriClient.isOutlined(self)) {
            cir.setReturnValue(OmamoriClient.outlineColour(self) & 0xFFFFFF);
        }
    }
}
