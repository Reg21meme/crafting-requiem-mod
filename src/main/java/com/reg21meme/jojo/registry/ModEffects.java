package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.effect.BleedingEffect;
import com.reg21meme.jojo.effect.CrampEffect;
import com.reg21meme.jojo.effect.TwistedAnkleEffect;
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
    /** Wonder of U's Calamity: a twisted ankle (no jumping or sprinting, a limp). */
    public static final DeferredHolder<MobEffect, MobEffect> TWISTED_ANKLE = MOB_EFFECTS.register("twisted_ankle", TwistedAnkleEffect::new);
    /** Wonder of U's Calamity: a cramp (slow swimming, the air running out fast). */
    public static final DeferredHolder<MobEffect, MobEffect> CRAMP = MOB_EFFECTS.register("cramp", CrampEffect::new);

    public static void register(IEventBus modEventBus) {
        MOB_EFFECTS.register(modEventBus);
    }

    private ModEffects() {}
}
