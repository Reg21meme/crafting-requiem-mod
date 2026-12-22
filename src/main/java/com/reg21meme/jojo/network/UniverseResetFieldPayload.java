package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the players in a Universe Reset's dimension: within {@code radius} of the player with entity id
 * {@code user}, time runs at {@code rate} for everyone else, so the client flies projectiles there as slowly as the
 * server does. A rate of 1 (or more) means it is over.
 */
public record UniverseResetFieldPayload(int user, float radius, float rate) implements CustomPacketPayload {
    public static final Type<UniverseResetFieldPayload> TYPE = new Type<>(CraftingRequiem.id("universe_reset_field"));

    public static final StreamCodec<ByteBuf, UniverseResetFieldPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, UniverseResetFieldPayload::user,
            ByteBufCodecs.FLOAT, UniverseResetFieldPayload::radius,
            ByteBufCodecs.FLOAT, UniverseResetFieldPayload::rate,
            UniverseResetFieldPayload::new);

    public static UniverseResetFieldPayload over(int user) {
        return new UniverseResetFieldPayload(user, 0f, 1f);
    }

    public boolean isOver() {
        return rate >= 1f || radius <= 0f;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
