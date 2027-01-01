package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.item.JosephGlove;
import com.reg21meme.jojo.registry.ModAttachments;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The shared Stand combat rules, all on the server. The client only reports what the mouse is doing
 * ({@link #setInput}); everything else is decided here.
 *
 * <p>Both only work while the player's Stand is out and their main hand is empty (with something in
 * the hand, the mouse does what it normally does).
 * <ul>
 *   <li><b>Basic attack</b> (left click): the Stand darts forward and hits what the player aims at,
 *       {@link #HIT_DELAY_TICKS} after the swing. Like a vanilla attack, the client says which living
 *       thing is under the crosshair; the server checks it is within reach (plus {@link #CLICK_SLACK}) and
 *       hits it even if the player looked away meanwhile. With nothing under the crosshair, the server
 *       looks along the player's line of sight when the hit lands. Holding the button keeps attacking every cooldown.
 *       Attacking again within the combo window after the cooldown continues the combo (chop 1, 2, 3
 *       for King Crimson); after the last step, or after a pause, it starts again. A combo may end in a finisher
 *       (Made in Heaven's fifth strike): its own damage and hit delay, then a rest before the next combo.</li>
 *   <li><b>Block</b> (hold right click): the Stand stands guard in front and the player walks slower.
 *       Hits from the front half are reduced: Stand attacks are stopped, other damage is multiplied by
 *       the config's block multiplier. Block breakers go straight through and slow the blocker
 *       (guard break). Hits from behind, and damage with no source position (falling, fire, ...), are
 *       not blocked. A blocking player cannot attack. A guard break also stops the player blocking again
 *       for {@code guardBreakBlockCooldownTicks}.</li>
 * </ul>
 * While a toggle ability that refuses everything else is on (Time Erase, a Donut Punch wind-up) the player
 * can't block. Attacking turns Time Erase off ({@link StandAbilities#stopTogglesOnAttack}) before the swing,
 * but only a click made after it started does (see {@link #forgetEarlierAttacks}); during a Donut Punch
 * wind-up the basic attack is refused.
 *
 * <p>Stand hits come from where the Stand's user stands ({@link #standDamage}), so Block and knockback treat
 * the user as the attacker, however far out in front the Stand is.
 * Everyone nearby hears the swing, hit and block sounds.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class StandCombat {
    /**
     * Ticks from the swing to the hit, so the hit lands with the animation's strike (King Crimson's swipes: 0.15 s in);
     * the default, a Stand's basic attack may have its own ({@link StandType.BasicAttack#hitDelayTicks}).
     */
    public static final int HIT_DELAY_TICKS = 3;
    /** No entity under the crosshair (or not reported). */
    public static final int NO_TARGET = -1;
    /**
     * Blocks a target the client clicked may be beyond the reach: the client draws mobs a little behind where
     * they really are, and they keep moving until the hit lands.
     */
    public static final double CLICK_SLACK = 1.0;
    private static final ResourceLocation BLOCK_SLOW_ID = CraftingRequiem.id("stand_block_slow");
    private static final Component BLOCK_NAME = Component.translatable("ability." + CraftingRequiem.MODID + ".block");

    private StandCombat() {}

    /** Per-player combat state on the server. Never saved; it resets when the player respawns or rejoins. */
    public static final class State {
        boolean attackHeld;
        /** A click that has not turned into an attack yet (waits for the cooldown, then attacks once). */
        boolean attackQueued;
        boolean blockHeld;
        boolean blocking;
        /** Game time from which the next basic attack may start. */
        long attackReadyAt;
        /** Game time of the latest basic attack, and its combo step. */
        long lastAttackAt = Long.MIN_VALUE;
        int comboStep = -1;
        /** Ticks until the latest attack's hit lands; 0 = no hit pending. */
        int hitIn;
        /** The entity under the client's crosshair (its id), as last reported. */
        int aimedAt = NO_TARGET;
        /** Whether the client saw {@link #aimedAt} within the basic attack's reach (else only a longer strike reaches it). */
        boolean aimedClose;
        /** The attack button was already held when a toggle that an attack ends started: it counts again once let go. */
        boolean ignoreHeldAttack;
        /** The entity the latest swing is going to hit (its id); {@link #NO_TARGET}: whatever is aimed at when it lands. */
        int swingTarget = NO_TARGET;
        /** Game time from which the player may block again (after a guard break). */
        long blockReadyAt;

        public boolean isBlocking() {
            return blocking;
        }

        public int comboStep() {
            return comboStep;
        }

        /** Game time of the latest basic attack ({@link Long#MIN_VALUE} before the first). */
        public long lastAttackAt() {
            return lastAttackAt;
        }
    }

    public static State state(ServerPlayer player) {
        return player.getData(ModAttachments.STAND_COMBAT);
    }

    /** What the player's mouse is doing, with nothing reported under the crosshair. */
    public static void setInput(ServerPlayer player, boolean attackHeld, boolean attackPressed, boolean blockHeld) {
        setInput(player, attackHeld, attackPressed, blockHeld, NO_TARGET);
    }

    /** What the player's mouse is doing, with {@code aimedAt} under the crosshair within the basic attack's reach. */
    public static void setInput(ServerPlayer player, boolean attackHeld, boolean attackPressed, boolean blockHeld, int aimedAt) {
        setInput(player, attackHeld, attackPressed, blockHeld, aimedAt, true);
    }

    /**
     * What the player's mouse is doing (from their client). {@code attackPressed}: clicked since the last
     * report; {@code aimedAt}: the id of the entity under the crosshair, or {@link #NO_TARGET}; {@code aimedClose}:
     * whether the client saw it within the basic attack's reach (it reports targets out to the Stand's longest
     * strike, {@link StandType#aimReach}).
     */
    public static void setInput(ServerPlayer player, boolean attackHeld, boolean attackPressed, boolean blockHeld, int aimedAt,
                                boolean aimedClose) {
        State state = state(player);
        state.aimedAt = aimedAt;
        state.aimedClose = aimedClose;
        if (!attackHeld) {
            state.ignoreHeldAttack = false;
        }
        long left = state.blockReadyAt - player.level().getGameTime();
        if (blockHeld && !state.blockHeld && left > 0 && JosephGlove.handFree(player) && StandManager.getSummoned(player) != null) {
            StandAbilities.showCooldown(player, BLOCK_NAME, left); // tried to block with the guard still broken
        }
        state.attackHeld = attackHeld;
        state.attackQueued |= attackPressed;
        state.blockHeld = blockHeld;
    }

    public static boolean isBlocking(ServerPlayer player) {
        return state(player).blocking;
    }

    /**
     * A toggle that an attack ends (Time Erase) has just started: clicks from before it (a click waiting for the
     * cooldown, the button still held, a hit about to land) must not end it at once. A new click does.
     */
    public static void forgetEarlierAttacks(ServerPlayer player) {
        State state = state(player);
        state.attackQueued = false;
        state.ignoreHeldAttack = state.attackHeld;
        state.hitIn = 0;
    }

    /** Game time from which the player may block again (after a guard break). */
    public static long blockReadyAt(ServerPlayer player) {
        return state(player).blockReadyAt;
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            tick(player);
        }
    }

    private static void tick(ServerPlayer player) {
        State state = state(player);
        StandEntity stand = StandManager.getSummoned(player);
        StandType type = StandManager.getStand(player).orElse(null);
        boolean ready = stand != null && type != null && !stand.isRetracting() && !player.isSpectator()
                && JosephGlove.handFree(player); // empty, or Joseph's Glove

        long now = player.level().getGameTime();
        // a toggle ability that refuses everything else (Time Erase, a Donut Punch wind-up) also stops Block
        StandAbility busy = ready ? StandAbilities.activeToggle(player).orElse(null) : null;
        setBlocking(player, stand, state, ready && state.blockHeld && busy == null && now >= state.blockReadyAt);

        if (state.hitIn > 0 && --state.hitIn == 0 && ready) {
            type.basicAttack().ifPresent(attack -> landHit(player, stand, state, attack));
        }

        if (!ready || state.blocking || type.basicAttack().isEmpty() || Stun.isStunned(player)
                || UniverseReset.isSlowed(player)) { // stunned, or nearly frozen by someone's Universe Reset
            state.attackQueued = false;
            return;
        }
        boolean attacking = state.attackHeld && !state.ignoreHeldAttack || state.attackQueued;
        if (attacking && now >= state.attackReadyAt) {
            state.attackQueued = false;
            if (busy != null && !busy.toggle().attackStopsIt()) {
                return; // e.g. King Crimson is winding up a Donut Punch
            }
            StandAbilities.stopTogglesOnAttack(player); // e.g. attacking ends Time Erase, then the swing goes on
            swing(player, stand, state, type.basicAttack().get(), now);
        }
    }

    // ------------------------------------------------------------------ basic attack

    private static void swing(ServerPlayer player, StandEntity stand, State state, StandType.BasicAttack attack, long now) {
        if (state.hitIn > 0) { // a cooldown shorter than the hit delay: the last swing's hit lands now
            state.hitIn = 0;
            landHit(player, stand, state, attack);
        }
        int cooldown = attack.cooldownTicks().getAsInt();
        // after a finisher's rest the combo has run out anyway: the next one starts again at step 0
        boolean continuesCombo = now - state.lastAttackAt <= cooldown + ModCommonConfig.CHOP_COMBO_WINDOW.get();
        state.comboStep = continuesCombo ? (state.comboStep + 1) % attack.comboAnimations().size() : 0;
        state.lastAttackAt = now;
        state.attackReadyAt = now + attack.readyAfter(state.comboStep);
        state.hitIn = attack.hitDelay(state.comboStep);
        // only a target the client saw within the chop's reach (it also reports ones only a longer strike reaches)
        Entity clicked = state.aimedClose ? clickedTarget(player, state.aimedAt, attack.reach().applyAsDouble(player)) : null;
        state.swingTarget = clicked == null ? NO_TARGET : clicked.getId();
        stand.attack(state.comboStep);
        StandSounds.playForEveryone(stand, attack.swing());
    }

    private static void landHit(ServerPlayer player, StandEntity stand, State state, StandType.BasicAttack attack) {
        double reach = attack.reach().applyAsDouble(player);
        Entity target = clickedTarget(player, state.swingTarget, reach); // still there and close enough?
        if (target == null) {
            target = findTarget(player, reach);
        }
        if (target == null) {
            StandSounds.playForEveryone(stand, attack.miss()); // a swing at the air
            return;
        }
        if (target.hurt(standDamage(player, stand, attack.damageType(state.comboStep)), (float) attack.damage(state.comboStep))) {
            StandSounds.playForEveryone(target, attack.hit());
            if (attack.onHit() != null) {
                attack.onHit().onHit(player, target, state.comboStep);
            }
        }
    }

    /**
     * How far a Stand's melee attacks reach from its user's eyes: the user's own melee reach (3 blocks in survival)
     * plus {@code standExtraReach} (1), since a Stand fights about a block in front of its user.
     */
    public static double standReach(Player owner) {
        return owner.entityInteractionRange() + ModCommonConfig.STAND_EXTRA_REACH.get();
    }

    /**
     * Damage from the player's Stand: the Stand strikes, the player is the attacker, and it comes from where the
     * player stands. Block's front/back check and the knockback go by that spot; the Stand itself can be out past
     * a target the player stands right next to.
     */
    public static DamageSource standDamage(ServerPlayer player, StandEntity stand, ResourceKey<DamageType> type) {
        return new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type),
                stand, player, player.position());
    }

    /**
     * What the player's Stand hits with a strike that lands now, within {@code reach}: the entity under their
     * crosshair as their client last reported it (if still close enough), else the first along their line of sight.
     */
    @Nullable
    public static Entity strikeTarget(ServerPlayer player, double reach) {
        Entity clicked = clickedTarget(player, state(player).aimedAt, reach);
        return clicked != null ? clicked : findTarget(player, reach);
    }

    /**
     * The entity with id {@code id} if it can be hit and is within {@code reach} (plus {@link #CLICK_SLACK})
     * of the player's eyes, else null. For a target the client says it clicked.
     */
    @Nullable
    @SuppressWarnings("deprecation") // getEntityOrPart: the only way the server finds a dragon part by its id
    public static Entity clickedTarget(Player player, int id, double reach) {
        if (id == NO_TARGET) {
            return null;
        }
        // the Ender Dragon is hit through its parts, which the server only finds this way
        Entity entity = player.level() instanceof ServerLevel server ? server.getEntityOrPart(id) : player.level().getEntity(id);
        if (entity == null || entity == player || !canBeHit(entity)) {
            return null;
        }
        double range = reach + CLICK_SLACK;
        return entity.getBoundingBox().inflate(entity.getPickRadius()).distanceToSqr(player.getEyePosition()) <= range * range
                ? entity : null;
    }

    /**
     * The living thing the player aims at within {@code reach} blocks of their eyes (not through walls),
     * picked like the player's own attacks: the first hitbox along their line of sight. Works on both sides.
     */
    @Nullable
    public static Entity findTarget(Player player, double reach) {
        return findTarget(player, reach, StandCombat::canBeHit);
    }

    /** {@link #findTarget(Player, double)}, among the things {@code canTarget} takes (the Omamori: whom it can mark). */
    @Nullable
    public static Entity findTarget(Player player, double reach, java.util.function.Predicate<Entity> canTarget) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1f).scale(reach));
        HitResult wall = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) {
            end = wall.getLocation();
        }
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        AABB area = new AABB(eye, end).inflate(1.0);
        for (Entity entity : player.level().getEntities(player, area, canTarget)) {
            AABB box = entity.getBoundingBox().inflate(entity.getPickRadius());
            Vec3 at = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
            if (at != null && eye.distanceToSqr(at) < bestDistance) {
                best = entity;
                bestDistance = eye.distanceToSqr(at);
            }
        }
        return best;
    }

    /**
     * Whether a Stand's strike can hit this: living, aimable and not a Stand; or a piece of a big mob (the Ender
     * Dragon's head, body, wings, ...), which takes the hit for it (the dragon itself can't be aimed at).
     */
    public static boolean canBeHit(Entity entity) {
        if (entity instanceof PartEntity<?> part) {
            return part.isPickable() && part.getParent() instanceof LivingEntity parent && parent.isAlive();
        }
        return entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator() && entity.isPickable()
                && !(entity instanceof StandEntity);
    }

    /** The living thing a strike on {@code target} hurts: the mob a part belongs to, else the target itself (if living). */
    @Nullable
    public static LivingEntity livingTarget(Entity target) {
        Entity hurt = target instanceof PartEntity<?> part ? part.getParent() : target;
        return hurt instanceof LivingEntity living ? living : null;
    }

    // ------------------------------------------------------------------ block

    private static void setBlocking(ServerPlayer player, @Nullable StandEntity stand, State state, boolean blocking) {
        if (stand != null && stand.isBlocking() != blocking) {
            stand.setBlocking(blocking);
        }
        if (state.blocking == blocking) {
            return;
        }
        state.blocking = blocking;
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(BLOCK_SLOW_ID);
            if (blocking) {
                speed.addTransientModifier(new AttributeModifier(BLOCK_SLOW_ID,
                        -ModCommonConfig.BLOCK_SPEED_PENALTY.get(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        if (blocking) {
            player.setSprinting(false);
            StandSounds.playForEveryone(player, ModSounds.STAND_BLOCK);
        }
    }

    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isBlocking(player)) {
            return;
        }
        DamageSource source = event.getSource();
        Vec3 from = source.getSourcePosition();
        if (from == null || !isInFront(player, from) || source.is(ModDamageTypes.IGNORES_BLOCK)) {
            return; // from behind, from nowhere, or straight through it without breaking it (Accelerated Rush)
        }
        if (source.is(ModDamageTypes.BLOCK_BREAKER)) {
            int ticks = ModCommonConfig.GUARD_BREAK_SLOW_TICKS.get();
            if (ticks > 0) {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 2));
            }
            int noBlock = ModCommonConfig.GUARD_BREAK_BLOCK_COOLDOWN.get();
            if (noBlock > 0) {
                State state = state(player);
                state.blockReadyAt = player.level().getGameTime() + noBlock;
                setBlocking(player, StandManager.getSummoned(player), state, false); // the guard drops at once
                StandAbilities.showCooldown(player, BLOCK_NAME, noBlock);
            }
            StandSounds.playForEveryone(player, ModSounds.STAND_GUARD_BREAK);
            return;
        }
        if (source.is(ModDamageTypes.STAND_ATTACK)) {
            event.setCanceled(true);
        } else {
            event.setAmount(event.getAmount() * ModCommonConfig.BLOCK_DAMAGE_MULTIPLIER.get().floatValue());
        }
        StandSounds.playForEveryone(player, ModSounds.STAND_BLOCK_HIT);
    }

    /** Whether {@code from} is in the front half of where the player faces (within 90 degrees, ignoring height). */
    public static boolean isInFront(Entity player, Vec3 from) {
        Vec3 facing = Vec3.directionFromRotation(0f, player.getYRot());
        Vec3 toward = new Vec3(from.x - player.getX(), 0, from.z - player.getZ());
        return toward.lengthSqr() < 1.0e-4 || facing.dot(toward) >= 0;
    }
}
