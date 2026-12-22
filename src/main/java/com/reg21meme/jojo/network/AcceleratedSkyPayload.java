package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to a player near an Accelerated World: their sky races at {@code dayTicksPerTick} (the sun and moon only; the
 * real time never changes) and their clouds drift {@code cloudSpeed} times as fast; or, both 0, it is over for them:
 * their sky glides back to the real time and the clouds ease back to their own speed.
 */
public record AcceleratedSkyPayload(float dayTicksPerTick, float cloudSpeed) implements CustomPacketPayload {
    public static final AcceleratedSkyPayload OVER = new AcceleratedSkyPayload(0, 0);

    public static final Type<AcceleratedSkyPayload> TYPE = new Type<>(CraftingRequiem.id("accelerated_sky"));

    public static final StreamCodec<ByteBuf, AcceleratedSkyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, AcceleratedSkyPayload::dayTicksPerTick,
            ByteBufCodecs.FLOAT, AcceleratedSkyPayload::cloudSpeed,
            AcceleratedSkyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
