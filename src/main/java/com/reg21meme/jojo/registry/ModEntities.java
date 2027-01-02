package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.CalamityObject;
import com.reg21meme.jojo.entity.LiftedBlock;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.entity.ThrownKnife;
import com.reg21meme.jojo.entity.TrainingDummy;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, CraftingRequiem.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<StandEntity>> KING_CRIMSON = registerStand("king_crimson");
    public static final DeferredHolder<EntityType<?>, EntityType<StandEntity>> MADE_IN_HEAVEN = registerStand("made_in_heaven");
    public static final DeferredHolder<EntityType<?>, EntityType<StandEntity>> WONDER_OF_U = registerStand("wonder_of_u");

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

    /**
     * What Wonder of U's Calamity drops or rolls onto a chaser (an anvil, dripstone, a branch, a minecart, ...): a block's
     * size, never saved, its position sent every tick (the server moves it; see {@link CalamityObject}).
     */
    public static final DeferredHolder<EntityType<?>, EntityType<CalamityObject>> CALAMITY_OBJECT =
            ENTITY_TYPES.register("calamity_object", () -> EntityType.Builder.<CalamityObject>of(CalamityObject::new, MobCategory.MISC)
                    .sized(0.98f, 0.98f)
                    .noSave()
                    .noSummon()
                    .fireImmune()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .build("calamity_object"));

    /**
     * A block Wonder of U's Object Strike tore out: it floats beside its user, then flies at a chaser (see
     * {@link LiftedBlock}). Never saved; its position sent every tick once it flies (clients move it themselves while
     * it floats).
     */
    public static final DeferredHolder<EntityType<?>, EntityType<LiftedBlock>> LIFTED_BLOCK =
            ENTITY_TYPES.register("lifted_block", () -> EntityType.Builder.<LiftedBlock>of(LiftedBlock::new, MobCategory.MISC)
                    .sized(0.8f, 0.8f)
                    .noSave()
                    .noSummon()
                    .fireImmune()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .build("lifted_block"));

    /** The Training Dummy: a player's size and eye height, saved with the world like an armor stand. */
    public static final DeferredHolder<EntityType<?>, EntityType<TrainingDummy>> TRAINING_DUMMY =
            ENTITY_TYPES.register("training_dummy", () -> EntityType.Builder.<TrainingDummy>of(TrainingDummy::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("training_dummy"));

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
        modEventBus.addListener(ModEntities::createAttributes);
    }

    private static void createAttributes(EntityAttributeCreationEvent event) {
        event.put(TRAINING_DUMMY.get(), TrainingDummy.createAttributes().build());
    }

    private ModEntities() {}
}
