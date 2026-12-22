package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.AcceleratedRushClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * During their own Accelerated Rush the user's camera rides the head of their light
 * ({@link AcceleratedRushClient#cameraPosition}). Placed right where the camera is put at the entity's eyes, so third
 * person still pulls back from there.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V",
            shift = At.Shift.AFTER))
    private void craftingrequiem$rideTheRush(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse,
                                             float partialTick, CallbackInfo ci) {
        Vec3 riding = AcceleratedRushClient.cameraPosition(entity, partialTick);
        if (riding != null) {
            setPosition(riding);
        }
    }
}
