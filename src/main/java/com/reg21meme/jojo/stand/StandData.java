package com.reg21meme.jojo.stand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.reg21meme.jojo.registry.ModStands;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Per-player Stand data (a NeoForge data attachment, see ModAttachments.STAND_DATA).
 * Saved with the player and kept through death. The server sends the Stand id to the owner's client.
 *
 * <p>Ability cooldowns are stored as the game time each slot is ready again, so they keep running
 * while the player is dead or offline. <b>Each Stand keeps its own</b> (the user's ask): switching Stands with a disc
 * neither clears them nor hands them to the next Stand, so a V used on Made in Heaven leaves King Crimson's V free, and
 * Made in Heaven's is still cooling down when they switch back. The slot accessors work on the current Stand's.
 */
public final class StandData {
    private static final Codec<Map<AbilitySlot, Long>> SLOTS = Codec.unboundedMap(AbilitySlot.CODEC, Codec.LONG);
    public static final Codec<StandData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("stand").forGetter(data -> Optional.ofNullable(data.standId)),
            Codec.unboundedMap(ResourceLocation.CODEC, SLOTS).optionalFieldOf("stand_cooldowns", Map.of())
                    .forGetter(data -> data.cooldowns),
            // saved before each Stand had its own: the current Stand's (read, never written)
            SLOTS.optionalFieldOf("cooldowns", Map.of()).forGetter(data -> Map.of())
    ).apply(instance, (stand, perStand, old) -> {
        StandData data = new StandData(stand.orElse(null));
        perStand.forEach((id, slots) -> data.slots(id).putAll(slots));
        if (data.standId != null) {
            old.forEach(data.slots(data.standId)::putIfAbsent);
        }
        return data;
    }));

    @Nullable
    private ResourceLocation standId;
    /** Server only, never saved: entity id of the summoned Stand, or -1. */
    private int summonedEntityId = -1;
    /** Server: per Stand, the game time from which each ability slot can be used again (missing = ready). */
    private final Map<ResourceLocation, Map<AbilitySlot, Long>> cooldowns = new HashMap<>();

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

    private Map<AbilitySlot, Long> slots(ResourceLocation stand) {
        return cooldowns.computeIfAbsent(stand, id -> new EnumMap<>(AbilitySlot.class));
    }

    /** Game time from which the current Stand's ability in the slot can be used again (0 = ready, or no Stand). */
    public long cooldownReadyAt(AbilitySlot slot) {
        Map<AbilitySlot, Long> slots = standId == null ? null : cooldowns.get(standId);
        return slots == null ? 0L : slots.getOrDefault(slot, 0L);
    }

    /** Sets the current Stand's cooldown for the slot (nothing without a Stand). */
    public void setCooldownReadyAt(AbilitySlot slot, long gameTime) {
        if (standId != null) {
            slots(standId).put(slot, gameTime);
        }
    }

    /** Every Stand's cooldowns, gone. */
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
