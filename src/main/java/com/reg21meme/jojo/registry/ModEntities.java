package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.entity.ThrownKnife;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, CraftingRequiem.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<StandEntity>> KING_CRIMSON = registerStand("king_crimson");
    public static final DeferredHolder<EntityType<?>, EntityType<StandEntity>> MADE_IN_HEAVEN = registerStand("made_in_heaven");

    /**
     * Made in Heaven's thrown knife: arrow sized and tracked like one, but never saved, and its position sent every tick
     * with no motion updates (see {@link ThrownKnife}: the motion packets would cut its speed).
     */
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownKnife>> MADE_IN_HEAVEN_KNIFE =
            ENTITY_TYPES.register("made_in_heaven_knife", () -> EntityType.Builder.<ThrownKnife>of(ThrownKnife::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .eyeHeight(0.13f)
                    .noSave()
                    .noSummon()
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .build("made_in_heaven_knife"));

    /** Stand entities: player-sized, never saved, not summonable with /summon. */
    private static DeferredHolder<EntityType<?>, EntityType<StandEntity>> registerStand(String name) {
        return ENTITY_TYPES.register(name, () -> EntityType.Builder.<StandEntity>of(StandEntity::new, MobCategory.MISC)
                .sized(0.6f, 1.8f)
                .noSave()
                .noSummon()
                .fireImmune()
                .clientTrackingRange(10)
                .updateInterval(1)
                .build(name));
    }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }

    private ModEntities() {}
}
