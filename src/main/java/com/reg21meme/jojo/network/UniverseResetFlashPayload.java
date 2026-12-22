package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to every player: a Universe Reset has just reset the universe (a white flash; it is sunrise of a new day). */
public record UniverseResetFlashPayload() implements CustomPacketPayload {
    public static final UniverseResetFlashPayload INSTANCE = new UniverseResetFlashPayload();

    public static final Type<UniverseResetFlashPayload> TYPE = new Type<>(CraftingRequiem.id("universe_reset_flash"));

    public static final StreamCodec<ByteBuf, UniverseResetFlashPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
