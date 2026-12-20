package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: the summon key was pressed. */
public record SummonStandPayload() implements CustomPacketPayload {
    public static final SummonStandPayload INSTANCE = new SummonStandPayload();
    public static final Type<SummonStandPayload> TYPE = new Type<>(CraftingRequiem.id("summon_stand"));
    public static final StreamCodec<ByteBuf, SummonStandPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
