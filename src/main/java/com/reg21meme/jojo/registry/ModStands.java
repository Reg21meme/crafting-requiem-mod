package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.AbilityTier;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.kingcrimson.DonutPunch;
import com.reg21meme.jojo.stand.kingcrimson.Epitaph;
import com.reg21meme.jojo.stand.kingcrimson.TimeErase;
import com.reg21meme.jojo.stand.kingcrimson.TimeSkip;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedRush;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedTime;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedWorld;
import com.reg21meme.jojo.stand.madeinheaven.Afterimages;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import com.reg21meme.jojo.stand.madeinheaven.KnifeThrow;
import com.reg21meme.jojo.stand.madeinheaven.RapidStrikes;
import com.reg21meme.jojo.stand.wonderofu.AkefuStep;
import com.reg21meme.jojo.stand.wonderofu.Calamity;
import com.reg21meme.jojo.stand.wonderofu.CaneStrikes;
import com.reg21meme.jojo.stand.wonderofu.FlowOfCalamity;
import com.reg21meme.jojo.stand.wonderofu.ObjectStrike;
import com.reg21meme.jojo.stand.wonderofu.Rainfall;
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
                            owner -> StandCombat.standReach(owner) + ModCommonConfig.KING_CRIMSON_CHOP_EXTRA_REACH.get(),
                            ModSounds.KING_CRIMSON_CHOP, ModSounds.KING_CRIMSON_CHOP_HIT)
                            // the X-slash hits harder, in the same rhythm: it lands like the others and the next
                            // combo comes a chop's cooldown after its swing
                            .withFinisher(new StandType.Finisher(ModCommonConfig.KING_CRIMSON_CHOP_FINISHER_DAMAGE::get,
                                    StandCombat.HIT_DELAY_TICKS,
                                    () -> Math.max(0, ModCommonConfig.KING_CRIMSON_CHOP_COOLDOWN.get() - StandCombat.HIT_DELAY_TICKS),
                                    null)),
                    Map.of(AbilitySlot.ABILITY_1, new StandAbility("donut_punch", AbilityTier.A,
                                    ModCommonConfig.DONUT_PUNCH_COOLDOWN::get, true, DonutPunch::use, DonutPunch.TOGGLE,
                                    DonutPunch.ANIMATION, DonutPunch::reach),
                            AbilitySlot.ABILITY_2, new StandAbility("time_skip", AbilityTier.B,
                                    ModCommonConfig.TIME_SKIP_COOLDOWN::get, false, TimeSkip::use, null, TimeSkip.ANIMATION),
                            AbilitySlot.ABILITY_3, new StandAbility("epitaph", AbilityTier.A,
                                    ModCommonConfig.EPITAPH_COOLDOWN::get, false, Epitaph::use, Epitaph.TOGGLE,
                                    Epitaph.ANIMATION),
                            AbilitySlot.ULTIMATE, new StandAbility("time_erase", AbilityTier.S,
                                    ModCommonConfig.TIME_ERASE_COOLDOWN::get, false, TimeErase::use, TimeErase.TOGGLE,
                                    TimeErase.ANIMATION))));

    /**
     * Made in Heaven guards with its body: it stands a block in front of its user (the middle of its body; its
     * origin is 0.35 further, since the model sits back), turned 60 degrees to their left, so its horse body
     * crosses their front; the rider keeps looking where they look.
     */
    public static final StandType.Guard MADE_IN_HEAVEN_GUARD = new StandType.Guard(0.05, 1.35, -60f, 0.35, true);

    /**
     * Made in Heaven, an S-tier Stand: a centaur, with its passives (Accelerated Time and Afterimages), Rapid Strikes
     * (left click), Accelerated Rush (Z), Knife Throw (X), Accelerated World (C) and Universe Reset (V).
     */
    public static final DeferredHolder<StandType, StandType> MADE_IN_HEAVEN = STANDS.register("made_in_heaven",
            () -> new StandType(StandTier.S, ModEntities.MADE_IN_HEAVEN,
                    new StandType.Sounds(ModSounds.MADE_IN_HEAVEN_SUMMON_VOICE, ModSounds.MADE_IN_HEAVEN_SUMMON_EFFECT,
                            ModSounds.MADE_IN_HEAVEN_UNSUMMON_EFFECT),
                    RapidStrikes.basicAttack(),
                    Map.of(AbilitySlot.ABILITY_1, new StandAbility("accelerated_rush", AbilityTier.A,
                                    ModCommonConfig.ACCELERATED_RUSH_COOLDOWN::get, false, AcceleratedRush::use, AcceleratedRush.TOGGLE),
                            AbilitySlot.ABILITY_2, new StandAbility("knife_throw", AbilityTier.B,
                                    ModCommonConfig.KNIFE_THROW_COOLDOWN::get, false, KnifeThrow::use, KnifeThrow.TOGGLE),
                            AbilitySlot.ABILITY_3, new StandAbility("accelerated_world", AbilityTier.A,
                                    ModCommonConfig.ACCELERATED_WORLD_COOLDOWN::get, false, AcceleratedWorld::use, AcceleratedWorld.TOGGLE),
                            AbilitySlot.ULTIMATE, new StandAbility("universe_reset", AbilityTier.S,
                                    ModCommonConfig.UNIVERSE_RESET_COOLDOWN::get, false, UniverseReset::use, UniverseReset.TOGGLE)),
                    List.of(AcceleratedTime.PASSIVE, Afterimages.PASSIVE), MADE_IN_HEAVEN_GUARD));

    /**
     * Wonder of U, an S-tier Stand: Satoru Akefu's, in a suit and bowler with a cane. Its passive (Calamity), Cane
     * Strikes (left click), Block, Akefu Step (Z), Object Strike (X), Rainfall (C) and Flow of Calamity (V). Once out it
     * finishes tipping its hat (its greeting) before it idles.
     */
    public static final DeferredHolder<StandType, StandType> WONDER_OF_U = STANDS.register("wonder_of_u",
            () -> new StandType(StandTier.S, ModEntities.WONDER_OF_U, new StandType.Sounds(ModSounds.WONDER_OF_U_SUMMON_VOICE,
                    ModSounds.WONDER_OF_U_SUMMON_EFFECT, ModSounds.WONDER_OF_U_UNSUMMON_EFFECT),
                    CaneStrikes.basicAttack(),
                    Map.of(AbilitySlot.ABILITY_1, new StandAbility("akefu_step", AbilityTier.A,
                                    ModCommonConfig.AKEFU_STEP_COOLDOWN::get, false, AkefuStep::use, null, null, AkefuStep::reach),
                            AbilitySlot.ABILITY_2, new StandAbility("object_strike", AbilityTier.B,
                                    ModCommonConfig.OBJECT_STRIKE_COOLDOWN::get, false, ObjectStrike::use, ObjectStrike.TOGGLE,
                                    null, ObjectStrike::reach),
                            AbilitySlot.ABILITY_3, new StandAbility("rainfall", AbilityTier.B,
                                    ModCommonConfig.RAINFALL_COOLDOWN::get, false, Rainfall::use, Rainfall.TOGGLE),
                            AbilitySlot.ULTIMATE, new StandAbility("flow_of_calamity", AbilityTier.S,
                                    ModCommonConfig.FLOW_OF_CALAMITY_COOLDOWN::get, false, FlowOfCalamity::use,
                                    FlowOfCalamity.TOGGLE)),
                    List.of(Calamity.PASSIVE)).withGreeting("greet"));

    public static void register(IEventBus modEventBus) {
        STANDS.register(modEventBus);
    }

    private ModStands() {}
}
