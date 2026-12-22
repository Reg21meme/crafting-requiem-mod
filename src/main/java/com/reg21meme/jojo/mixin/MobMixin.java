package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Universe Reset: a mob it nearly freezes only thinks on some ticks ({@link UniverseReset#skipsAiStep}: every 10th at
 * 10%), so its goals, targeting, path, looking about and attack timers all run that much slower. Its walking is slowed
 * separately (attribute modifiers), so it keeps moving smoothly between its thoughts.
 */
@Mixin(Mob.class)
abstract class MobMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$thinkSlowly(CallbackInfo ci) {
        if (UniverseReset.skipsAiStep((Mob) (Object) this)) {
            ci.cancel();
        }
    }
}
