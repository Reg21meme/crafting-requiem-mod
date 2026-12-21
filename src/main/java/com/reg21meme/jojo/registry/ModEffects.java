package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.effect.BleedingEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, CraftingRequiem.MODID);

    /** Bleeding's icon (Bleeding II = 2 stacks). The stacks themselves are kept by {@link com.reg21meme.jojo.effect.Bleeding}. */
    public static final DeferredHolder<MobEffect, MobEffect> BLEEDING = MOB_EFFECTS.register("bleeding", BleedingEffect::new);

    public static void register(IEventBus modEventBus) {
        MOB_EFFECTS.register(modEventBus);
    }

    private ModEffects() {}
}
