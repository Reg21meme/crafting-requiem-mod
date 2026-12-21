package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the Time Erase user only: their Time Erase started ({@code active}, lasting at most
 * {@code durationTicks}) with every captured mob and player and the spot it will be snapped back to
 * (drawn as red outlines and ghosts), or it ended ({@code active} false, no ghosts).
 */
public record TimeEraseViewPayload(boolean active, int durationTicks, List<Ghost> ghosts) implements CustomPacketPayload {
    public static final int MAX_GHOSTS = 512;
    public static final Type<TimeEraseViewPayload> TYPE = new Type<>(CraftingRequiem.id("time_erase_view"));

    /** A captured entity (network id) and where it will be snapped back to, facing which way. */
    public record Ghost(int entityId, double x, double y, double z, float yRot, float xRot, float headRot) {
        public static final StreamCodec<ByteBuf, Ghost> STREAM_CODEC = StreamCodec.of(
                (buf, ghost) -> {
                    ByteBufCodecs.VAR_INT.encode(buf, ghost.entityId());
                    buf.writeDouble(ghost.x());
                    buf.writeDouble(ghost.y());
                    buf.writeDouble(ghost.z());
                    buf.writeFloat(ghost.yRot());
                    buf.writeFloat(ghost.xRot());
                    buf.writeFloat(ghost.headRot());
                },
                buf -> new Ghost(ByteBufCodecs.VAR_INT.decode(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat()));
    }

    public static final StreamCodec<ByteBuf, TimeEraseViewPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TimeEraseViewPayload::active,
            ByteBufCodecs.VAR_INT, TimeEraseViewPayload::durationTicks,
            Ghost.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_GHOSTS)), TimeEraseViewPayload::ghosts,
            TimeEraseViewPayload::new);

    public static TimeEraseViewPayload ended() {
        return new TimeEraseViewPayload(false, 0, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
