package com.reg21meme.jojo.effect;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;

/**
 * Cramp, from Wonder of U's Calamity: swimming is slowed a lot, and under water the air runs out
 * {@link #AIR_PER_TICK} times as fast. Only down to 0: drowning then goes on as usual (it only hurts on the tick the air
 * reaches exactly -20).
 */
public class CrampEffect extends MobEffect {
    /** Air lost per tick under water while cramped, on top of the usual 1. */
    public static final int AIR_PER_TICK = 3;

    public CrampEffect() {
        super(MobEffectCategory.HARMFUL, ModColors.CRAMP & 0xFFFFFF);
        addAttributeModifier(NeoForgeMod.SWIM_SPEED, CraftingRequiem.id("cramp_swim"), -0.7,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && entity.isEyeInFluid(FluidTags.WATER) && !entity.canBreatheUnderwater()
                && !(entity instanceof Player player && player.getAbilities().invulnerable)) {
            int air = entity.getAirSupply();
            if (air > 0) {
                entity.setAirSupply(Math.max(0, air - AIR_PER_TICK));
            }
        }
        return true;
    }
}
