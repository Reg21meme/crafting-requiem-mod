package com.reg21meme.jojo.effect;

import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.registry.ModParticles;
import java.util.Set;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.common.EffectCure;

/**
 * Bleeding's effect: only its icon and its drops of blood. The damage and the stacks are {@link Bleeding}'s,
 * which also puts the effect back if anything takes it away.
 */
public class BleedingEffect extends MobEffect {
    public BleedingEffect() {
        super(MobEffectCategory.HARMFUL, ModColors.BLEEDING & 0xFFFFFF);
    }

    /** It drips blood instead of the usual swirls. */
    @Override
    public ParticleOptions createParticleOptions(MobEffectInstance effect) {
        return ModParticles.BLEED_DRIP.get();
    }

    /** Nothing cures it: not milk, honey or a totem. */
    @Override
    public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance effect) {}
}
