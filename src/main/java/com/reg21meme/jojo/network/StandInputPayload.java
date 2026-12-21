package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> server: what the Stand attack and block buttons are doing. Sent only when something
 * changes (including the target under the crosshair, while the Stand is out); the server ({@link com.reg21meme.jojo.stand.StandCombat}) decides what happens.
 *
 * @param attackHeld    the attack button is held (keep attacking every cooldown)
 * @param attackPressed it was clicked since the last report (attack once, even if already let go)
 * @param blockHeld     the block button is held
 * @param aimedAt       the id of the entity under the crosshair (the one to hit), or {@code StandCombat.NO_TARGET},
 *                      out to the Stand's longest strike ({@code StandType.aimReach})
 * @param aimedClose    whether {@code aimedAt} is within the basic attack's reach on the client's screen
 */
public record StandInputPayload(boolean attackHeld, boolean attackPressed, boolean blockHeld, int aimedAt, boolean aimedClose)
        implements CustomPacketPayload {
    public static final Type<StandInputPayload> TYPE = new Type<>(CraftingRequiem.id("stand_input"));
    public static final StreamCodec<ByteBuf, StandInputPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StandInputPayload::attackHeld,
            ByteBufCodecs.BOOL, StandInputPayload::attackPressed,
            ByteBufCodecs.BOOL, StandInputPayload::blockHeld,
            ByteBufCodecs.INT, StandInputPayload::aimedAt,
            ByteBufCodecs.BOOL, StandInputPayload::aimedClose,
            StandInputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
