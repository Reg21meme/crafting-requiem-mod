package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to a Stand user near a Time Erase that just ended: play the pink sweep across the screen.
 * There is none at the start: nobody notices time being erased until it comes back.
 */
public record TimeEraseFlashPayload() implements CustomPacketPayload {
    public static final TimeEraseFlashPayload INSTANCE = new TimeEraseFlashPayload();
    public static final Type<TimeEraseFlashPayload> TYPE = new Type<>(CraftingRequiem.id("time_erase_flash"));
    public static final StreamCodec<ByteBuf, TimeEraseFlashPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
