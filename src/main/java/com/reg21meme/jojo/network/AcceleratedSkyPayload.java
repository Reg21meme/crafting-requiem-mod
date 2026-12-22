package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to a player near an Accelerated World: their sky races at {@code dayTicksPerTick} (the sun and moon only; the
 * real time never changes; the clouds drift with it) with a weather of its own ({@code raining}, {@code thundering}: its
 * racing weather's, sent again whenever they change), or, at 0, it is over for them and their sky glides back to the
 * real time, their weather back to the real one.
 */
public record AcceleratedSkyPayload(float dayTicksPerTick, boolean raining, boolean thundering) implements CustomPacketPayload {
    public static final AcceleratedSkyPayload OVER = new AcceleratedSkyPayload(0, false, false);

    public static final Type<AcceleratedSkyPayload> TYPE = new Type<>(CraftingRequiem.id("accelerated_sky"));

    public static final StreamCodec<ByteBuf, AcceleratedSkyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, AcceleratedSkyPayload::dayTicksPerTick,
            ByteBufCodecs.BOOL, AcceleratedSkyPayload::raining,
            ByteBufCodecs.BOOL, AcceleratedSkyPayload::thundering,
            AcceleratedSkyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
