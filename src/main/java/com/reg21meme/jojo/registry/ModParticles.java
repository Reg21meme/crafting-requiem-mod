package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, CraftingRequiem.MODID);

    /** A drop of blood that hangs, falls and splashes: what a bleeding mob or player drips (and spurts on a Donut Punch). */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BLEED_DRIP =
            PARTICLE_TYPES.register("bleed_drip", () -> new SimpleParticleType(false));

    public static void register(IEventBus modEventBus) {
        PARTICLE_TYPES.register(modEventBus);
    }

    private ModParticles() {}
}
