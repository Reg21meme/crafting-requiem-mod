package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to every client: a player went into erased time ({@code erased} true) or came back out. Clients
 * stop drawing an erased player (and their Stand) and can't touch them.
 */
public record TimeEraseStatePayload(UUID player, boolean erased) implements CustomPacketPayload {
    public static final Type<TimeEraseStatePayload> TYPE = new Type<>(CraftingRequiem.id("time_erase_state"));
    public static final StreamCodec<ByteBuf, TimeEraseStatePayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, TimeEraseStatePayload::player,
            ByteBufCodecs.BOOL, TimeEraseStatePayload::erased,
            TimeEraseStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
