package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.AkefuStepClient;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Wonder of U's Akefu Step: a user hidden from this client (and their Stand) isn't drawn at all, so no model, armor, held
 * item, name tag, shadow or glowing outline gives them away ({@link AkefuStepClient#hides}).
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$hideAkefuStep(Entity entity, Frustum frustum, double camX, double camY, double camZ,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (AkefuStepClient.hides(entity)) {
            cir.setReturnValue(false);
        }
    }
}
