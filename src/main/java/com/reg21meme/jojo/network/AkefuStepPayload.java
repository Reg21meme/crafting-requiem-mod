package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to one player: a Wonder of U user is hidden from them after an Akefu Step for {@code ticks} more ticks (their
 * client doesn't draw the user or their Stand meanwhile), or 0: they see the user again (the time ran out, or the user hit
 * them). Only sent to the players the user is hidden from (client {@code AkefuStepClient}).
 */
public record AkefuStepPayload(UUID user, int ticks) implements CustomPacketPayload {
    public static final Type<AkefuStepPayload> TYPE = new Type<>(CraftingRequiem.id("akefu_step"));
    public static final StreamCodec<ByteBuf, AkefuStepPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, AkefuStepPayload::user,
            ByteBufCodecs.VAR_INT, AkefuStepPayload::ticks,
            AkefuStepPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
