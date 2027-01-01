package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: the player's own Stand data (their Stand, and every Stand they have ever had). */
public record SyncStandDataPayload(Optional<ResourceLocation> standId, List<ResourceLocation> knownStands)
        implements CustomPacketPayload {
    public static final Type<SyncStandDataPayload> TYPE = new Type<>(CraftingRequiem.id("sync_stand_data"));
    public static final StreamCodec<FriendlyByteBuf, SyncStandDataPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), SyncStandDataPayload::standId,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), SyncStandDataPayload::knownStands,
            SyncStandDataPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
