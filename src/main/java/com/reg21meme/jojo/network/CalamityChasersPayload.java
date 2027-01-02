package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> a Wonder of U user: who is chasing them now (entity ids) and how full each one's misfortune meter is (0 to
 * 255), for the faint dark stream only they see behind each chaser (client {@code CalamityClient}). Empty = nobody.
 */
public record CalamityChasersPayload(List<Integer> ids, List<Integer> meters) implements CustomPacketPayload {
    public static final Type<CalamityChasersPayload> TYPE = new Type<>(CraftingRequiem.id("calamity_chasers"));
    public static final StreamCodec<ByteBuf, CalamityChasersPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), CalamityChasersPayload::ids,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), CalamityChasersPayload::meters,
            CalamityChasersPayload::new);

    /** From entity id -> meter (0..255). */
    public static CalamityChasersPayload of(Map<Integer, Integer> chasers) {
        List<Integer> ids = new ArrayList<>(chasers.keySet());
        return new CalamityChasersPayload(ids, ids.stream().map(chasers::get).toList());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
