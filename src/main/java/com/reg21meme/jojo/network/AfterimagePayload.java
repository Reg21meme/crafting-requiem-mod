package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to everyone who sees a Made in Heaven user (and the user): Afterimages dodged a hit, so a see-through copy of
 * the {@code user} (an entity id), frozen in their pose, flickers at ({@code x}, {@code y}, {@code z}), where the
 * server had them as the hit came, and breaks into dust.
 */
public record AfterimagePayload(int user, double x, double y, double z) implements CustomPacketPayload {
    public static final Type<AfterimagePayload> TYPE = new Type<>(CraftingRequiem.id("afterimage"));

    public static final StreamCodec<ByteBuf, AfterimagePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AfterimagePayload::user,
            ByteBufCodecs.DOUBLE, AfterimagePayload::x,
            ByteBufCodecs.DOUBLE, AfterimagePayload::y,
            ByteBufCodecs.DOUBLE, AfterimagePayload::z,
            AfterimagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
