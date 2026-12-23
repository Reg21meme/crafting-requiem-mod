package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the user of Accelerated World or Universe Reset: show the racing clock, which lasts {@code duration} ticks
 * and has {@code ticksLeft} of them to go; or, with no ticks left ({@link #OVER}), it is over and the clock goes away.
 */
public record RacingClockPayload(int duration, int ticksLeft) implements CustomPacketPayload {
    public static final RacingClockPayload OVER = new RacingClockPayload(0, 0);

    public static final Type<RacingClockPayload> TYPE = new Type<>(CraftingRequiem.id("racing_clock"));

    public static final StreamCodec<ByteBuf, RacingClockPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RacingClockPayload::duration,
            ByteBufCodecs.VAR_INT, RacingClockPayload::ticksLeft,
            RacingClockPayload::new);

    /** The clock for something that has just started and lasts {@code duration} ticks. */
    public static RacingClockPayload starting(int duration) {
        return new RacingClockPayload(duration, duration);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
