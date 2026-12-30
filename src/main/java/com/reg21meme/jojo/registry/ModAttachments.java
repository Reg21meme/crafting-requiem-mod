package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.effect.BleedData;
import com.reg21meme.jojo.item.OmamoriData;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandData;
import java.util.function.Supplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    /** NeoForge data attachments (per-player data such as which Stand a player has). */
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, CraftingRequiem.MODID);

    /** Which Stand a player has. Saved, and kept through death. */
    public static final Supplier<AttachmentType<StandData>> STAND_DATA = ATTACHMENT_TYPES.register("stand_data",
            () -> AttachmentType.builder(() -> new StandData()).serialize(StandData.CODEC).copyOnDeath().build());

    /** Server-side combat state (mouse input, cooldowns, combo, blocking). Never saved, not kept through death. */
    public static final Supplier<AttachmentType<StandCombat.State>> STAND_COMBAT = ATTACHMENT_TYPES.register("stand_combat",
            () -> AttachmentType.builder(() -> new StandCombat.State()).build());

    /** Bleeding stacks on any mob or player (server side). Never saved: a stack only lasts a few seconds. */
    public static final Supplier<AttachmentType<BleedData>> BLEED = ATTACHMENT_TYPES.register("bleed",
            () -> AttachmentType.builder(() -> new BleedData()).build());

    /** Whom a player protects with an Omamori (UUIDs). Saved, and kept through death; synced to the player's client. */
    public static final Supplier<AttachmentType<OmamoriData>> OMAMORI = ATTACHMENT_TYPES.register("omamori",
            () -> AttachmentType.builder(() -> new OmamoriData()).serialize(OmamoriData.CODEC).copyOnDeath().build());

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }

    private ModAttachments() {}
}
