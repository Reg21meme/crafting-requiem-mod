package com.reg21meme.jojo.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * {@link LivingEntity}'s hurt bookkeeping, for Bleeding ({@link com.reg21meme.jojo.effect.Bleeding}): a bleed
 * mustn't change how much of the next real hit the hurt cooldown lets through ({@code lastHurt}), and it credits
 * the kill for as long as a real hit would ({@code lastHurtByPlayerTime}).
 */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("lastHurt")
    float craftingrequiem$getLastHurt();

    @Accessor("lastHurt")
    void craftingrequiem$setLastHurt(float lastHurt);

    @Accessor("lastHurtByPlayerTime")
    int craftingrequiem$getLastHurtByPlayerTime();

    @Accessor("lastHurtByPlayerTime")
    void craftingrequiem$setLastHurtByPlayerTime(int ticks);
}
