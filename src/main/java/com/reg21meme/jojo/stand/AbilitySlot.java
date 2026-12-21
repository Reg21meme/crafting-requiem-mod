package com.reg21meme.jojo.stand;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/**
 * The four ability keys every Stand shares (rebindable): Z, X, C and V. Left/right click (the basic
 * attack and Block) are not slots; see {@link StandCombat}.
 */
public enum AbilitySlot implements StringRepresentable {
    /** Z by default. */
    ATTACK_1("attack_1"),
    /** X by default. */
    ATTACK_2("attack_2"),
    /** C by default. */
    UTILITY("utility"),
    /** V by default: the S-tier ability (only Stands of tier A or higher have one). */
    S_TIER("s_tier");

    public static final Codec<AbilitySlot> CODEC = StringRepresentable.fromEnum(AbilitySlot::values);
    private static final IntFunction<AbilitySlot> BY_ID =
            ByIdMap.continuous(AbilitySlot::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final StreamCodec<ByteBuf, AbilitySlot> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, AbilitySlot::ordinal);

    private final String name;

    AbilitySlot(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
