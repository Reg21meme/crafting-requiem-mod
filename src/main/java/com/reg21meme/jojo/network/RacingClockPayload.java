package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the user of Accelerated World or Universe Reset: show the racing clock, which lasts {@code duration} ticks
 * and has {@code ticksLeft} of them to go, its glass cracking as it goes if it {@code breaks} (Universe Reset's); or,
 * with no ticks left, it is over and the clock goes away: it fades ({@link #OVER}), or at a reset it shatters
 * ({@link #SHATTER}).
 */
public record RacingClockPayload(int duration, int ticksLeft, boolean breaks) implements CustomPacketPayload {
    public static final RacingClockPayload OVER = new RacingClockPayload(0, 0, false);
    public static final RacingClockPayload SHATTER = new RacingClockPayload(0, 0, true);
    /**
     * How far through a clock that {@code breaks} each stage of cracks comes (the racing clock's script's CRACK_AT; a
     * frame each in its cracks.png): the client shows them ({@code RacingClock}), the server plays the crack sound at
     * each (UniverseReset).
     */
    public static final float[] CRACK_AT = {0.30f, 0.45f, 0.58f, 0.70f, 0.81f, 0.91f};

    /** How many stages of cracks show {@code run} (0..1) of the way through. */
    public static int crackStage(float run) {
        int stage = 0;
        while (stage < CRACK_AT.length && run >= CRACK_AT[stage]) {
            stage++;
        }
        return stage;
    }

    public static final Type<RacingClockPayload> TYPE = new Type<>(CraftingRequiem.id("racing_clock"));

    public static final StreamCodec<ByteBuf, RacingClockPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RacingClockPayload::duration,
            ByteBufCodecs.VAR_INT, RacingClockPayload::ticksLeft,
            ByteBufCodecs.BOOL, RacingClockPayload::breaks,
            RacingClockPayload::new);

    /** The clock for something that has just started and lasts {@code duration} ticks; whether its glass cracks. */
    public static RacingClockPayload starting(int duration, boolean breaks) {
        return new RacingClockPayload(duration, duration, breaks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
