package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> the King Crimson user: their Epitaph window opened or closed.
 *
 * @param ticksLeft how long it stays open; 0 = it closed
 * @param dodged    it closed because it dodged a hit (a flash on their screen)
 * @param seed      while open: which way Epitaph's eyes look, and when ({@code EpitaphGaze}); the same seed the
 *                  forehead face on their Stand uses, so both look the same way. 0 when it closed
 */
public record EpitaphPayload(int ticksLeft, boolean dodged, int seed) implements CustomPacketPayload {
    public static final Type<EpitaphPayload> TYPE = new Type<>(CraftingRequiem.id("epitaph"));
    public static final StreamCodec<ByteBuf, EpitaphPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EpitaphPayload::ticksLeft,
            ByteBufCodecs.BOOL, EpitaphPayload::dodged,
            ByteBufCodecs.INT, EpitaphPayload::seed,
            EpitaphPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
