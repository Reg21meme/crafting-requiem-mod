package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedRush;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * Server to the user of an Accelerated Rush and everyone who can see them: it starts, along these dashes
 * ({@code points}: where the first starts, then where each ends; one every {@code dashTicks}, each crossing in
 * {@code travelTicks}), or, with no points, it is over. Clients hide the user (and their Stand) meanwhile and draw
 * the beams of light the dashes leave.
 */
public record AcceleratedRushPayload(UUID user, List<Vec3> points, int dashTicks, int travelTicks)
        implements CustomPacketPayload {
    public static final Type<AcceleratedRushPayload> TYPE = new Type<>(CraftingRequiem.id("accelerated_rush"));

    private static final StreamCodec<ByteBuf, Vec3> POINT = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new);

    public static final StreamCodec<ByteBuf, AcceleratedRushPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, AcceleratedRushPayload::user,
            POINT.apply(ByteBufCodecs.list(AcceleratedRush.MAX_DASHES + 1)), AcceleratedRushPayload::points,
            ByteBufCodecs.VAR_INT, AcceleratedRushPayload::dashTicks,
            ByteBufCodecs.VAR_INT, AcceleratedRushPayload::travelTicks,
            AcceleratedRushPayload::new);

    public static AcceleratedRushPayload over(UUID user) {
        return new AcceleratedRushPayload(user, List.of(), 0, 0);
    }

    public boolean isOver() {
        return points.isEmpty();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
