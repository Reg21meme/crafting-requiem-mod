package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to one player near a Wonder of U user's Rainfall: it rains within {@code radius} blocks of the entity
 * {@code user} (their entity id in this player's world) for {@code ticks} more ticks, or 0: it stopped (or this player
 * went too far from it). Sent to the players within reach of the rain as they come (client {@code RainfallClient}).
 */
public record RainfallPayload(int user, float radius, int ticks) implements CustomPacketPayload {
    public static final Type<RainfallPayload> TYPE = new Type<>(CraftingRequiem.id("rainfall"));
    public static final StreamCodec<ByteBuf, RainfallPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RainfallPayload::user,
            ByteBufCodecs.FLOAT, RainfallPayload::radius,
            ByteBufCodecs.VAR_INT, RainfallPayload::ticks,
            RainfallPayload::new);

    public static RainfallPayload over(int user) {
        return new RainfallPayload(user, 0f, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
