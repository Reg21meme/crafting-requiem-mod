package com.reg21meme.jojo.stand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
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
    ABILITY_1("ability_1", "attack_1"),
    /** X by default. */
    ABILITY_2("ability_2", "attack_2"),
    /** C by default. */
    ABILITY_3("ability_3", "utility"),
    /** V by default: the S-tier ability (only Stands of tier A or higher have one). */
    ULTIMATE("ultimate", "s_tier");

    /** Also reads the old names, so cooldowns saved before the slots were renamed still load. */
    public static final Codec<AbilitySlot> CODEC = Codec.STRING.comapFlatMap(AbilitySlot::byName, AbilitySlot::getSerializedName);
    private static final IntFunction<AbilitySlot> BY_ID =
            ByIdMap.continuous(AbilitySlot::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final StreamCodec<ByteBuf, AbilitySlot> STREAM_CODEC = ByteBufCodecs.idMapper(BY_ID, AbilitySlot::ordinal);

    private final String name;
    /** The name saved before the rename (attack_1, attack_2, utility, s_tier). */
    private final String oldName;

    AbilitySlot(String name, String oldName) {
        this.name = name;
        this.oldName = oldName;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    private static DataResult<AbilitySlot> byName(String name) {
        for (AbilitySlot slot : values()) {
            if (slot.name.equals(name) || slot.oldName.equals(name)) {
                return DataResult.success(slot);
            }
        }
        return DataResult.error(() -> "Unknown ability slot: " + name);
    }
}
