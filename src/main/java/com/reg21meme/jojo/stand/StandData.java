package com.reg21meme.jojo.stand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.reg21meme.jojo.registry.ModStands;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Per-player Stand data (a NeoForge data attachment, see ModAttachments.STAND_DATA).
 * Saved with the player and kept through death. The server sends the Stand id to the owner's client.
 *
 * <p>Ability cooldowns are stored as the game time each slot is ready again, so they keep running
 * while the player is dead or offline.
 */
public final class StandData {
    public static final Codec<StandData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("stand").forGetter(data -> Optional.ofNullable(data.standId)),
            Codec.unboundedMap(AbilitySlot.CODEC, Codec.LONG).optionalFieldOf("cooldowns", Map.of())
                    .forGetter(data -> data.cooldowns)
    ).apply(instance, (stand, cooldowns) -> {
        StandData data = new StandData(stand.orElse(null));
        data.cooldowns.putAll(cooldowns);
        return data;
    }));

    @Nullable
    private ResourceLocation standId;
    /** Server only, never saved: entity id of the summoned Stand, or -1. */
    private int summonedEntityId = -1;
    /** Server: game time from which each ability slot can be used again (missing = ready). */
    private final Map<AbilitySlot, Long> cooldowns = new EnumMap<>(AbilitySlot.class);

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

    /** Game time from which the slot's ability can be used again (0 = ready). */
    public long cooldownReadyAt(AbilitySlot slot) {
        return cooldowns.getOrDefault(slot, 0L);
    }

    public void setCooldownReadyAt(AbilitySlot slot, long gameTime) {
        cooldowns.put(slot, gameTime);
    }

    public void clearCooldowns() {
        cooldowns.clear();
    }

    public int summonedEntityId() {
        return summonedEntityId;
    }

    public void setSummonedEntityId(int summonedEntityId) {
        this.summonedEntityId = summonedEntityId;
    }
}
