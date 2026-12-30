package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: right click with an Omamori on the mob or player it outlines (protect them, or stop). */
public record OmamoriTogglePayload(int entityId) implements CustomPacketPayload {
    public static final Type<OmamoriTogglePayload> TYPE = new Type<>(CraftingRequiem.id("omamori_toggle"));
    public static final StreamCodec<ByteBuf, OmamoriTogglePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OmamoriTogglePayload::entityId,
            OmamoriTogglePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
