package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the user of a Knife Throw and the players around them: {@code user} starts throwing ({@code throwing}:
 * their arm reaches for their pocket now, and the knives leave it {@code KnifeThrow.RELEASE_TICKS} later), or the throw
 * was cancelled before the knives left.
 */
public record KnifeThrowPayload(UUID user, boolean throwing) implements CustomPacketPayload {
    public static final Type<KnifeThrowPayload> TYPE = new Type<>(CraftingRequiem.id("knife_throw"));

    public static final StreamCodec<ByteBuf, KnifeThrowPayload> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, KnifeThrowPayload::user,
            ByteBufCodecs.BOOL, KnifeThrowPayload::throwing,
            KnifeThrowPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
