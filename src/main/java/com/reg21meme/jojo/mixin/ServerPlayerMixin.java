package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.MovementBoosts;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Sprinting costs hunger by the distance run (0.1 a block), so a Stand's speed boost (Made in Heaven's 2.5x, 7.5x
 * during Accelerated World and Universe Reset, Time Erase's 2x) drained it that many times faster. The user's ask:
 * hunger goes down like ordinary running. The sprint's exhaustion (the fourth {@code causeFoodExhaustion} in
 * {@code checkMovementStatistics}; walking and crouching cost nothing, and the boosts don't speed up swimming) is
 * divided by the boost, so running for a while costs what running for that long at normal speed does.
 */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @ModifyArg(method = "checkMovementStatistics",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V", ordinal = 3))
    private float craftingrequiem$sprintAtNormalPace(float exhaustion) {
        return exhaustion / (float) MovementBoosts.speedMultiplier((ServerPlayer) (Object) this);
    }
}
