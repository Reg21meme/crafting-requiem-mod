package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.KnifeThrowClient;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player throwing knives (Made in Heaven's Knife Throw): their arm and torso, after vanilla has posed them. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void craftingrequiem$throwKnives(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                             float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (ageInTicks == 0f) {
            return; // the first-person hand (PlayerRenderer.renderHand poses the model with all zeros): drawn on its own
        }
        KnifeThrowClient.pose((PlayerModel<?>) (Object) this, entity);
    }
}
