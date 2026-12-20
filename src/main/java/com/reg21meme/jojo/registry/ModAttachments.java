package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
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

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }

    private ModAttachments() {}
}
