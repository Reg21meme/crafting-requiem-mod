package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.StandType;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The mod's own registry of Stand types. */
public final class ModStands {
    public static final ResourceKey<Registry<StandType>> REGISTRY_KEY = ResourceKey.createRegistryKey(CraftingRequiem.id("stand"));
    public static final DeferredRegister<StandType> STANDS = DeferredRegister.create(REGISTRY_KEY, CraftingRequiem.MODID);
    public static final Registry<StandType> REGISTRY = STANDS.makeRegistry(builder -> builder.sync(true));

    public static final DeferredHolder<StandType, StandType> KING_CRIMSON = STANDS.register("king_crimson",
            () -> new StandType(StandTier.A, ModEntities.KING_CRIMSON, new StandType.Sounds(
                    ModSounds.KING_CRIMSON_SUMMON_VOICE, ModSounds.KING_CRIMSON_SUMMON_EFFECT, ModSounds.KING_CRIMSON_UNSUMMON_EFFECT)));

    public static void register(IEventBus modEventBus) {
        STANDS.register(modEventBus);
    }

    private ModStands() {}
}
