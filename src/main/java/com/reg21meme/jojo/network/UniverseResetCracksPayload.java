package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to a Universe Reset's user: how cracked the entity with id {@code entity} is, as the share (0..1) of the
 * 10-heart cap its stored hits will take at the reset, after its armor (1 = fully cracked: more hits add nothing). An
 * entity id of -1 clears every crack (the reset came, or it was cancelled).
 */
public record UniverseResetCracksPayload(int entity, float share) implements CustomPacketPayload {
    public static final UniverseResetCracksPayload CLEAR = new UniverseResetCracksPayload(-1, 0f);

    public static final Type<UniverseResetCracksPayload> TYPE = new Type<>(CraftingRequiem.id("universe_reset_cracks"));

    public static final StreamCodec<ByteBuf, UniverseResetCracksPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, UniverseResetCracksPayload::entity,
            ByteBufCodecs.FLOAT, UniverseResetCracksPayload::share,
            UniverseResetCracksPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
