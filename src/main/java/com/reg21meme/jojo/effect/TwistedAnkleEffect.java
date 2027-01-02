package com.reg21meme.jojo.effect;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Twisted Ankle, from Wonder of U's Calamity: no jumping, no sprinting, and a limp (slower). Ticks on both sides, so
 * the player's own client stops sprinting too (it decides when they sprint).
 */
public class TwistedAnkleEffect extends MobEffect {
    public TwistedAnkleEffect() {
        super(MobEffectCategory.HARMFUL, ModColors.TWISTED_ANKLE & 0xFFFFFF);
        addAttributeModifier(Attributes.JUMP_STRENGTH, CraftingRequiem.id("twisted_ankle_jump"), -1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, CraftingRequiem.id("twisted_ankle_speed"), -0.3,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.isSprinting()) {
            entity.setSprinting(false);
        }
        return true;
    }
}
