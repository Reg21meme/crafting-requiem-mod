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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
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
    private final Guard guard;
    @Nullable
    private final String greeting;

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
     *                        ("animation.&lt;entity&gt;.chop1" in the Stand's animation file); at most
     *                        {@link StandEntity#MAX_COMBO_STEPS}
     * @param damageType      what the hit counts as (also decides how Block treats it)
     * @param reach           how far the attack reaches from the user's eyes, in blocks; it depends on
     *                        the Stand (King Crimson: a block past the user's own melee reach, {@link StandCombat#standReach})
     * @param swing           played as the Stand swings; everyone nearby hears it
     * @param hit             played when the attack lands; everyone nearby hears it
     * @param hitDelayTicks   ticks from the swing to the hit, when its animation strikes (at least 1)
     * @param spot            where the Stand darts to, in front of its user, to attack
     * @param finisher        the last combo step, if it is a finisher with its own damage, timing and a rest after it
     * @param onHit           what else happens when a step's hit lands (particles, knockback, ...)
     * @param miss            played when a step's hit finds nothing to hit; everyone nearby hears it
     */
    public record BasicAttack(List<String> comboAnimations, ResourceKey<DamageType> damageType,
                              DoubleSupplier damage, IntSupplier cooldownTicks, ToDoubleFunction<Player> reach,
                              @Nullable SoundTakes swing, @Nullable SoundTakes hit, int hitDelayTicks, Spot spot,
                              @Nullable Finisher finisher, @Nullable HitEffect onHit, @Nullable SoundTakes miss) {
        public BasicAttack {
            comboAnimations = List.copyOf(comboAnimations);
            if (comboAnimations.isEmpty() || comboAnimations.size() > StandEntity.MAX_COMBO_STEPS) {
                throw new IllegalArgumentException("a basic attack needs 1 to " + StandEntity.MAX_COMBO_STEPS + " animations");
            }
            if (hitDelayTicks < 1 || finisher != null && finisher.hitDelayTicks() < 1) {
                throw new IllegalArgumentException("a hit lands at least a tick after its swing");
            }
        }

        /** Every step alike, hitting {@link StandCombat#HIT_DELAY_TICKS} after the swing from {@link Spot#IN_FRONT}. */
        public BasicAttack(List<String> comboAnimations, ResourceKey<DamageType> damageType,
                           DoubleSupplier damage, IntSupplier cooldownTicks, ToDoubleFunction<Player> reach,
                           @Nullable SoundTakes swing, @Nullable SoundTakes hit) {
            this(comboAnimations, damageType, damage, cooldownTicks, reach, swing, hit, StandCombat.HIT_DELAY_TICKS,
                    Spot.IN_FRONT, null, null, null);
        }

        public BasicAttack withHitDelay(int ticks) {
            return new BasicAttack(comboAnimations, damageType, damage, cooldownTicks, reach, swing, hit, ticks, spot, finisher, onHit, miss);
        }

        public BasicAttack withSpot(Spot spot) {
            return new BasicAttack(comboAnimations, damageType, damage, cooldownTicks, reach, swing, hit, hitDelayTicks, spot, finisher, onHit, miss);
        }

        public BasicAttack withFinisher(Finisher finisher) {
            return new BasicAttack(comboAnimations, damageType, damage, cooldownTicks, reach, swing, hit, hitDelayTicks, spot, finisher, onHit, miss);
        }

        public BasicAttack withOnHit(HitEffect onHit) {
            return new BasicAttack(comboAnimations, damageType, damage, cooldownTicks, reach, swing, hit, hitDelayTicks, spot, finisher, onHit, miss);
        }

        public BasicAttack withMiss(SoundTakes miss) {
            return new BasicAttack(comboAnimations, damageType, damage, cooldownTicks, reach, swing, hit, hitDelayTicks, spot, finisher, onHit, miss);
        }

        /** Whether combo step {@code step} (0 = first) is the finisher. */
        public boolean isFinisher(int step) {
            return finisher != null && step == comboAnimations.size() - 1;
        }

        /** Ticks from combo step {@code step}'s swing to its hit. */
        public int hitDelay(int step) {
            return isFinisher(step) ? finisher.hitDelayTicks() : hitDelayTicks;
        }

        /** What combo step {@code step}'s hit counts as: the finisher may have its own (a block breaker). */
        public ResourceKey<DamageType> damageType(int step) {
            return isFinisher(step) && finisher.damageType() != null ? finisher.damageType() : damageType;
        }

        /** Damage of combo step {@code step}'s hit. */
        public double damage(int step) {
            return isFinisher(step) ? finisher.damage().getAsDouble() : damage.getAsDouble();
        }

        /** Ticks from combo step {@code step}'s swing until the next swing may start. */
        public int readyAfter(int step) {
            return isFinisher(step) ? finisher.hitDelayTicks() + finisher.restTicks().getAsInt() : cooldownTicks.getAsInt();
        }
    }

    /**
     * Where a Stand darts to for its basic attack (and an ability that steps out, the Donut Punch), relative to its user,
     * who faces forward: the spot of its origin (its model may sit behind that).
     *
     * @param side    blocks to the user's right
     * @param forward blocks in front of the user
     */
    public record Spot(double side, double forward) {
        /** A little to the right, just in front (King Crimson). */
        public static final Spot IN_FRONT = new Spot(0.25, 0.8);
    }

    /**
     * A combo's last step when it is a big hit of its own (Made in Heaven's fifth strike).
     *
     * @param damage        its damage, instead of the basic attack's
     * @param hitDelayTicks ticks from its swing to its hit (its animation winds up for longer)
     * @param restTicks     ticks after its hit lands before the next combo can start
     * @param damageType    what its hit counts as, if not the basic attack's damage type (Made in Heaven's breaks a guard)
     */
    public record Finisher(DoubleSupplier damage, int hitDelayTicks, IntSupplier restTicks,
                           @Nullable ResourceKey<DamageType> damageType) {}

    /** What else happens when a basic attack's hit lands (it already hurt {@code target}). */
    @FunctionalInterface
    public interface HitEffect {
        void onHit(ServerPlayer user, Entity target, int comboStep);
    }

    /**
     * Where the Stand stands guard while its user blocks, and how it turns there (all relative to the user, who
     * faces forward).
     *
     * @param side         blocks to the user's right
     * @param forward      blocks in front of the user (of the Stand's origin; its model may sit behind that)
     * @param turn         degrees it turns there, eased in with its guard (positive = toward the user's right)
     * @param turnPivot    blocks behind its origin that it turns round (the middle of its body), so it turns on
     *                     the spot
     * @param keepsLooking whether its head still follows the user's look while it guards (King Crimson's stays
     *                     still behind its crossed arms)
     */
    public record Guard(double side, double forward, float turn, double turnPivot, boolean keepsLooking) {
        /** Right in front, to the right, facing where the user looks (King Crimson). */
        public static final Guard IN_FRONT = new Guard(0.45, 0.75, 0f, 0.0, false);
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
        this(tier, entityType, sounds, basicAttack, abilities, passives, Guard.IN_FRONT);
    }

    /** @param guard where it stands guard while its user blocks ({@link Guard}) */
    public StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType,
                     Sounds sounds, @Nullable BasicAttack basicAttack, Map<AbilitySlot, StandAbility> abilities,
                     List<StandPassive> passives, Guard guard) {
        this(tier, entityType, sounds, basicAttack, abilities, passives, guard, null);
    }

    private StandType(StandTier tier, Supplier<? extends EntityType<? extends StandEntity>> entityType,
                      Sounds sounds, @Nullable BasicAttack basicAttack, Map<AbilitySlot, StandAbility> abilities,
                      List<StandPassive> passives, Guard guard, @Nullable String greeting) {
        this.greeting = greeting;
        this.passives = List.copyOf(passives);
        this.guard = guard;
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

    /**
     * This Stand with a greeting: an animation ("animation.&lt;entity&gt;.&lt;greeting&gt;") played once when it
     * has come out, between its summon and its idle (Wonder of U finishes tipping its hat). Its summon then ends on
     * the greeting's first frame, and the greeting on the idle's. Anything else it does first (a block, a blow, an
     * ability) ends it, and it isn't played again until the next summon.
     */
    public StandType withGreeting(String greeting) {
        return new StandType(tier, entityType, sounds, basicAttack, abilities, passives, guard, greeting);
    }

    /** The animation it plays once after coming out, before its idle, if it has one ({@link #withGreeting}). */
    public Optional<String> greeting() {
        return Optional.ofNullable(greeting);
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

    /** Where it stands guard while its user blocks. */
    public Guard guard() {
        return guard;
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
