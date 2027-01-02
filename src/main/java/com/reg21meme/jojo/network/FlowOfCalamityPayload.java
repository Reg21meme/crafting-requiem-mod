package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to a Wonder of U user: their Flow of Calamity runs for {@code ticks} more ticks, or 0: it ended, with the
 * disasters ({@code disasters}) or cancelled. For the dark red pulse at their screen's edges (client
 * {@code FlowOfCalamityClient}).
 */
public record FlowOfCalamityPayload(int ticks, boolean disasters) implements CustomPacketPayload {
    public static final Type<FlowOfCalamityPayload> TYPE = new Type<>(CraftingRequiem.id("flow_of_calamity"));
    public static final StreamCodec<ByteBuf, FlowOfCalamityPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FlowOfCalamityPayload::ticks,
            ByteBufCodecs.BOOL, FlowOfCalamityPayload::disasters,
            FlowOfCalamityPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
