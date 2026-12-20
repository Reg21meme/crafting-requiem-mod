package com.reg21meme.jojo.stand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.reg21meme.jojo.registry.ModStands;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Per-player Stand data (a NeoForge data attachment, see ModAttachments.STAND_DATA).
 * Saved with the player and kept through death. The server sends it to the owner's client.
 */
public final class StandData {
    public static final Codec<StandData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("stand").forGetter(data -> Optional.ofNullable(data.standId))
    ).apply(instance, stand -> new StandData(stand.orElse(null))));

    @Nullable
    private ResourceLocation standId;
    /** Server only, never saved: entity id of the summoned Stand, or -1. */
    private int summonedEntityId = -1;

    public StandData() {
        this(null);
    }

    public StandData(@Nullable ResourceLocation standId) {
        this.standId = standId;
    }

    @Nullable
    public ResourceLocation standId() {
        return standId;
    }

    public void setStandId(@Nullable ResourceLocation standId) {
        this.standId = standId;
    }

    public boolean hasStand() {
        return standType().isPresent();
    }

    public Optional<StandType> standType() {
        return standId == null ? Optional.empty() : ModStands.REGISTRY.getOptional(standId);
    }

    public int summonedEntityId() {
        return summonedEntityId;
    }

    public void setSummonedEntityId(int summonedEntityId) {
        this.summonedEntityId = summonedEntityId;
    }
}
