package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.AbilityTier;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.kingcrimson.DonutPunch;
import com.reg21meme.jojo.stand.kingcrimson.Epitaph;
import com.reg21meme.jojo.stand.kingcrimson.TimeErase;
import com.reg21meme.jojo.stand.kingcrimson.TimeSkip;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedTime;
import java.util.List;
import java.util.Map;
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
            () -> new StandType(StandTier.A, ModEntities.KING_CRIMSON,
                    new StandType.Sounds(ModSounds.KING_CRIMSON_SUMMON_VOICE, ModSounds.KING_CRIMSON_SUMMON_EFFECT,
                            ModSounds.KING_CRIMSON_UNSUMMON_EFFECT),
                    new StandType.BasicAttack(List.of("chop1", "chop2", "chop3"), ModDamageTypes.KING_CRIMSON_CHOP,
                            ModCommonConfig.KING_CRIMSON_CHOP_DAMAGE::get, ModCommonConfig.KING_CRIMSON_CHOP_COOLDOWN::get,
                            owner -> owner.entityInteractionRange() + ModCommonConfig.KING_CRIMSON_CHOP_EXTRA_REACH.get(),
                            ModSounds.KING_CRIMSON_CHOP, ModSounds.KING_CRIMSON_CHOP_HIT),
                    Map.of(AbilitySlot.ATTACK_1, new StandAbility("donut_punch", AbilityTier.A,
                                    ModCommonConfig.DONUT_PUNCH_COOLDOWN::get, true, DonutPunch::use, DonutPunch.TOGGLE,
                                    DonutPunch.ANIMATION, DonutPunch::reach),
                            AbilitySlot.ATTACK_2, new StandAbility("time_skip", AbilityTier.B,
                                    ModCommonConfig.TIME_SKIP_COOLDOWN::get, false, TimeSkip::use, null, TimeSkip.ANIMATION),
                            AbilitySlot.UTILITY, new StandAbility("epitaph", AbilityTier.A,
                                    ModCommonConfig.EPITAPH_COOLDOWN::get, false, Epitaph::use, Epitaph.TOGGLE,
                                    Epitaph.ANIMATION),
                            AbilitySlot.S_TIER, new StandAbility("time_erase", AbilityTier.S,
                                    ModCommonConfig.TIME_ERASE_COOLDOWN::get, false, TimeErase::use, TimeErase.TOGGLE,
                                    TimeErase.ANIMATION))));

    /**
     * Made in Heaven, an S-tier Stand. For now a plain white box (the user's choice: its centaur model comes later),
     * with its passive; its basic attack and abilities are still to come.
     */
    public static final DeferredHolder<StandType, StandType> MADE_IN_HEAVEN = STANDS.register("made_in_heaven",
            () -> new StandType(StandTier.S, ModEntities.MADE_IN_HEAVEN, StandType.Sounds.NONE, null, Map.of(),
                    List.of(AcceleratedTime.PASSIVE)));

    public static void register(IEventBus modEventBus) {
        STANDS.register(modEventBus);
    }

    private ModStands() {}
}
