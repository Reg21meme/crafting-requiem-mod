package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: whom the player has protected with an Omamori (their UUIDs), for the green/red outline. */
public record SyncOmamoriPayload(List<UUID> ids) implements CustomPacketPayload {
    public static final Type<SyncOmamoriPayload> TYPE = new Type<>(CraftingRequiem.id("sync_omamori"));
    public static final StreamCodec<ByteBuf, SyncOmamoriPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), SyncOmamoriPayload::ids,
            SyncOmamoriPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
