package com.reg21meme.jojo.network;

import com.reg21meme.jojo.CraftingRequiem;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to the players near a Training Dummy: it took a hit of {@code damage} (after armor, Protection and
 * Resistance; {@code beforeArmor} without them) of damage type {@code damageType} (its id, e.g.
 * "craftingrequiem:made_in_heaven_strike"), coming from the way opposite ({@code awayX}, {@code awayZ}) (a unit
 * vector the dummy rocks along; zero when the hit came from nowhere, like bleeding).
 */
public record TrainingDummyHitPayload(int dummy, float damage, float beforeArmor, String damageType, float awayX, float awayZ)
        implements CustomPacketPayload {
    public static final Type<TrainingDummyHitPayload> TYPE = new Type<>(CraftingRequiem.id("training_dummy_hit"));

    public static final StreamCodec<ByteBuf, TrainingDummyHitPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TrainingDummyHitPayload::dummy,
            ByteBufCodecs.FLOAT, TrainingDummyHitPayload::damage,
            ByteBufCodecs.FLOAT, TrainingDummyHitPayload::beforeArmor,
            ByteBufCodecs.STRING_UTF8, TrainingDummyHitPayload::damageType,
            ByteBufCodecs.FLOAT, TrainingDummyHitPayload::awayX,
            ByteBufCodecs.FLOAT, TrainingDummyHitPayload::awayZ,
            TrainingDummyHitPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
