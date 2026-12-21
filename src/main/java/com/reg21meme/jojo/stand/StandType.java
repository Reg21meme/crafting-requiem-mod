package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModStands;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;

/** One kind of Stand (King Crimson, ...). Registered in {@link ModStands}. */
public final class StandType {
    private final StandTier tier;
    private final Supplier<? extends EntityType<? extends StandEntity>> entityType;
    private final Sounds sounds;
    @Nullable
    private final BasicAttack basicAttack;
    private final Map<AbilitySlot, StandAbility> abilities;
    private final List<StandPassive> passives;

    /**
     * What plays when the Stand comes out and goes back in (see {@link StandSounds} for who hears what).
     * Any of them may be null.
     *
     * @param summonVoice    the user calling the Stand out; everyone nearby hears it
     * @param summonEffect   the Stand coming out, at the same moment as the voice; only Stand users hear it
     * @param unsummonEffect the Stand going back in; only Stand users hear it
     */
    public record Sounds(@Nullable SoundTakes summonVoice, @Nullable SoundTakes summonEffect,
                         @Nullable SoundTakes unsummonEffect) {
        public static final Sounds NONE = new Sounds(null, null, null);
    }

    /**
     * The Stand's basic attack (left click with an empty hand while it is out), e.g. King Crimson's chop.
     * Clicking again soon after an attack continues a combo through {@code comboAnimations} (see
     * {@link StandCombat}). Numbers are suppliers so they can come from the config.
     *
     * @param comboAnimations the animation of each combo step, e.g. "chop1", "chop2", "chop3"
     *                        ("animation.&lt;entity&gt;.chop1" in the Stand's animation file)
     * @param damageType      what the hit counts as (also decides how Block treats it)
     * @param reach           how far the attack reaches from the user's eyes, in blocks; it depends on
     *                        the Stand (King Crimson: the user's own melee reach)
     * @param swing           played as the Stand swings; everyone nearby hears it
     * @param hit             played when the attack lands; everyone nearby hears it
     */
    public record BasicAttack(List<String> comboAnimations, ResourceKey<DamageType> damageType,
                              DoubleSupplier damage, IntSupplier cooldownTicks, ToDoubleFunction<Player> reach,
                              @Nullable SoundTakes swing, @Nullable SoundTakes hit) {
        public BasicAttack {
            comboAnimations = List.copyOf(comboAnimations);
            if (comboAnimations.isEmpty()) {
                throw new IllegalArgumentException("a basic attack needs at least one animation");
            }
        }
    }

    public StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType) {
        this(tier, entityType, Sounds.NONE, null, Map.of());
    }

    /**
     * @param abilities its Z/X/C/V abilities (slots it doesn't have do nothing). Only a Stand of tier
     *                  A or higher may have an S-tier ability.
     */
    public StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType,
                     Sounds sounds, @Nullable BasicAttack basicAttack, Map<AbilitySlot, StandAbility> abilities) {
        this(tier, entityType, sounds, basicAttack, abilities, List.of());
    }

    /** @param passives what it gives its user all the time while it is out ({@link StandPassive}) */
    public StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType,
                     Sounds sounds, @Nullable BasicAttack basicAttack, Map<AbilitySlot, StandAbility> abilities,
                     List<StandPassive> passives) {
        this.passives = List.copyOf(passives);
        this.tier = tier;
        this.entityType = entityType;
        this.sounds = sounds;
        this.basicAttack = basicAttack;
        this.abilities = abilities.isEmpty() ? Map.of() : new EnumMap<>(abilities);
        boolean hasSTier = abilities.values().stream().anyMatch(ability -> ability.tier() == AbilityTier.S);
        if (hasSTier && tier.ordinal() < StandTier.A.ordinal()) {
            throw new IllegalArgumentException("only Stands of tier A or higher may have an S-tier ability");
        }
    }

    /** The Stand type whose summoned entity has this entity type, if any. */
    public static Optional<StandType> forEntity(EntityType<?> type) {
        return ModStands.REGISTRY.stream().filter(stand -> stand.entityType() == type).findFirst();
    }

    public StandTier tier() {
        return tier;
    }

    /** The entity that appears when this Stand is summoned. */
    public EntityType<? extends StandEntity> entityType() {
        return entityType.get();
    }

    public Sounds sounds() {
        return sounds;
    }

    public Optional<BasicAttack> basicAttack() {
        return Optional.ofNullable(basicAttack);
    }

    /**
     * How far out the client reports what is under its crosshair: the longest reach of the basic attack and of
     * the abilities that strike what the user aims at (the server checks each strike against its own reach).
     */
    public double aimReach(net.minecraft.world.entity.player.Player owner) {
        double reach = basicAttack == null ? 0 : basicAttack.reach().applyAsDouble(owner);
        for (StandAbility ability : abilities.values()) {
            if (ability.reach() != null) {
                reach = Math.max(reach, ability.reach().applyAsDouble(owner));
            }
        }
        return reach;
    }

    /** Every ability the Stand has, by slot (read-only). */
    public Map<AbilitySlot, StandAbility> abilities() {
        return java.util.Collections.unmodifiableMap(abilities);
    }

    /** What it gives its user all the time while it is out (read-only). */
    public List<StandPassive> passives() {
        return passives;
    }

    /** The ability on a Z/X/C/V slot, if the Stand has one there. */
    public Optional<StandAbility> ability(AbilitySlot slot) {
        return Optional.ofNullable(abilities.get(slot));
    }

    public ResourceLocation id() {
        return ModStands.REGISTRY.getKey(this);
    }

    public Component displayName() {
        ResourceLocation id = id();
        return Component.translatable("stand." + id.getNamespace() + "." + id.getPath());
    }
}
