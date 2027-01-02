package com.reg21meme.jojo.stand.kingcrimson;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.EpitaphPayload;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * King Crimson's Epitaph (C): it opens a window of {@code epitaphWindowTicks}, shown on the user's screen
 * (a red pulse on the edges and Epitaph's face at the top, looking around). The first hit in the window
 * is cancelled, and then:
 * <ul>
 *   <li>a hit from a mob or player (or their Stand) within {@link #BEHIND_RANGE}: the user is put behind the
 *       attacker, facing its back, {@code epitaphBehindGap} from it (or at its side if its back is in a wall; never
 *       in mid-air, as behind a flying mob; if nothing fits, they just take nothing);</li>
 *   <li>a projectile: the user sidesteps {@code epitaphSidestepDistance} blocks across its path, stopping at
 *       walls, and it flies on past them;</li>
 *   <li>any other hit with an attacker (from further off, or through something else: a lingering potion's
 *       cloud, evoker fangs, a falling anvil): the user sidesteps it the same way.</li>
 * </ul>
 * The user's own projectiles, and arrows that couldn't hurt them (in creative), aren't dodged.
 * Explosions, damage with no attacker (falling, fire, lava, bleeding, ...), and hits that do no damage are
 * not dodged, and don't use up the window. Whoever was dodged (the attacker, or whoever shot the projectile) gets
 * {@code epitaphSlownessTicks} of Slowness, so the user can hit back, and is dazed for {@code epitaphDazeTicks}: its
 * hits on the user do nothing, and a mob loses the user as its target and can't pick them again (a mob doesn't
 * need to face what it hits, so without this it hit the user again a second after the dodge). One dodge per press:
 * the window closes
 * after it. The user can
 * still move, chop, block and use the other abilities meanwhile. Pressing C again closes it, as do putting
 * the Stand away, death, changing dimension and leaving. The cooldown starts when it closes.
 *
 * <p>Stand users near the old spot see a red afterimage there.
 *
 * <p>Sounds: as it opens, everyone nearby hears the user's line ({@link ModSounds#KING_CRIMSON_EPITAPH_VOICE}) and
 * only the user hears the effect ({@link ModSounds#KING_CRIMSON_EPITAPH_EFFECT}). The effect plays to its end if the
 * window runs its course, and stops the moment the window closes early (C again, a dodge, G, death, ...).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Epitaph {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_3;
    /** Blocks from the old spot within which Stand users see the afterimage. */
    private static final double AFTERIMAGE_RANGE = 48;
    /** How far the attacker's hitbox may be from the user's eyes for the user to be put behind it, in blocks. */
    public static final double BEHIND_RANGE = 6.0;
    /** A spot behind the attacker needs ground (or water) this close below it, in blocks. */
    private static final double MAX_DROP = 3.0;
    /** King Crimson's move for it: the head tipped so the forehead face glares ahead, tense, where it floats. */
    public static final String ANIMATION = "epitaph";

    /** Until when (server tick) each dodged attacker is dazed, by attacker and user. Server thread only. */
    private static final Map<Daze, Integer> DAZED = new HashMap<>();

    private record Daze(UUID attacker, UUID user) {}

    /** Each open window, by user. Server thread only. */
    private static final Map<UUID, Window> OPEN = new HashMap<>();

    /** An open window: the game time it runs out, and the effect take the user hears (stopped if it closes early). */
    private record Window(long closesAt, SoundEvent effect) {}

    /** The window: pressing C again closes it; everything else goes on as usual meanwhile. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return OPEN.containsKey(player.getUUID());
        }

        @Override
        public void stop(ServerPlayer player) {
            close(player, false, false);
        }

        @Override
        public boolean blocksOthers() {
            return false;
        }

        @Override
        public boolean attackStopsIt() {
            return false;
        }
    };

    private Epitaph() {}

    /** The ability's action: opens the window. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        int window = ModCommonConfig.EPITAPH_WINDOW.get();
        SoundEvent effect = ModSounds.KING_CRIMSON_EPITAPH_EFFECT.next(player.getRandom());
        OPEN.put(player.getUUID(), new Window(player.level().getGameTime() + window, effect));
        StandSounds.playVoice(player, ModSounds.KING_CRIMSON_EPITAPH_VOICE); // everyone nearby
        StandSounds.playTo(player, effect); // the user only
        int seed = 1 + player.getRandom().nextInt(Integer.MAX_VALUE - 1); // never 0, which means closed
        stand.openEpitaph(seed, window);
        stand.playAbility(ANIMATION, false);
        send(player, new EpitaphPayload(window, false, seed));
        return true;
    }

    public static boolean isOpen(ServerPlayer player) {
        return OPEN.containsKey(player.getUUID());
    }

    /**
     * Closes the player's window, if it is open, and starts the cooldown. Its effect plays on to its end if the
     * window {@code ranOut}, and stops now if it closed early.
     */
    private static void close(ServerPlayer player, boolean dodged, boolean ranOut) {
        Window open = OPEN.remove(player.getUUID());
        if (open == null) {
            return;
        }
        if (!ranOut) {
            StandSounds.stopFor(player, open.effect());
        }
        StandEntity stand = StandManager.getSummoned(player);
        if (stand != null) {
            stand.closeEpitaph();
        }
        send(player, new EpitaphPayload(0, dodged, 0));
        StandAbilities.startCooldown(player, SLOT);
    }

    // ------------------------------------------------------------------ the dodge

    /** Before Block and anything else: the first hit that Epitaph can dodge is cancelled. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        if (event.getEntity() instanceof ServerPlayer user && source.getEntity() != null && isDazed(source.getEntity(), user)
                && !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !source.is(ModDamageTypes.MADE_IN_HEAVEN_UNIVERSE_RESET)) {
            event.setCanceled(true); // dazed after a dodge: its hits (and its Stand's, and its arrows) do nothing
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !isOpen(player) || ErasedPlayers.isErased(player)
                || event.getAmount() <= 0f) {
            return;
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.THORNS) || source.is(ModDamageTypes.MADE_IN_HEAVEN_UNIVERSE_RESET)) {
            // explosions can't be dodged; nor can /kill, the void, the thorns of what the user hit, or the hits a
            // Universe Reset stored (they already happened)
            return;
        }
        if (source.getDirectEntity() instanceof Projectile projectile) {
            if (projectile.getOwner() != player) { // not their own arrow coming back down
                event.setCanceled(true);
                dodgeProjectile(player, projectile);
            }
            return;
        }
        Entity attacker = source.getEntity();
        if (attacker == null || attacker == player) {
            return; // falling, fire, lava, bleeding, ...: nothing to dodge
        }
        event.setCanceled(true);
        Vec3 from = player.position();
        if (isCloseHit(player, source, attacker)) {
            moveBehind(player, attacker);
        } else {
            // from further off, or through something else (a cloud, fangs, an anvil): step aside
            Vec3 at = source.getSourcePosition();
            sidestep(player, at == null ? Vec3.ZERO : player.position().subtract(at));
        }
        if (attacker.level() == player.level()) {
            slow(attacker);
            daze(attacker, player);
        }
        afterimage(player, from);
        close(player, true, false);
    }

    /**
     * Whether the user can get behind the attacker: it hit them itself (or with its Stand), it is a mob or player,
     * and it is within {@link #BEHIND_RANGE}. Not a lingering cloud's thrower, the dragon's breath, a falling block, ...
     */
    private static boolean isCloseHit(ServerPlayer player, DamageSource source, Entity attacker) {
        Entity direct = source.getDirectEntity();
        boolean itself = direct == attacker || direct instanceof StandEntity stand && stand.getOwner() == attacker;
        return itself && attacker instanceof LivingEntity && attacker.level() == player.level()
                && attacker.getBoundingBox().distanceToSqr(player.getEyePosition()) <= BEHIND_RANGE * BEHIND_RANGE;
    }

    /** An arrow or trident about to hit: sidestep it, and it flies on past. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer player
                && event.getProjectile() instanceof AbstractArrow && isOpen(player) && !ErasedPlayers.isErased(player)
                && event.getProjectile().getOwner() != player // their own arrow
                && !player.getAbilities().invulnerable) { // in creative it would just bounce off
            event.setCanceled(true);
            dodgeProjectile(player, event.getProjectile());
        }
    }

    private static void dodgeProjectile(ServerPlayer player, Projectile projectile) {
        Vec3 from = player.position();
        sidestep(player, projectile.getDeltaMovement());
        Entity shooter = projectile.getOwner();
        if (shooter != null && shooter != player) {
            slow(shooter);
            daze(shooter, player);
        }
        afterimage(player, from);
        close(player, true, false);
    }

    /** Whoever hit (or shot) the user and got dodged is slowed for a moment, so the user can hit back. */
    public static void slow(Entity attacker) {
        int ticks = ModCommonConfig.EPITAPH_SLOWNESS_TICKS.get();
        if (ticks > 0 && attacker instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks,
                    ModCommonConfig.EPITAPH_SLOWNESS_LEVEL.get() - 1));
        }
    }

    /**
     * Whoever got dodged loses the user for {@code epitaphDazeTicks}: its hits on them do nothing, and a mob drops
     * them as its target and can't pick them again meanwhile ({@link #onChangeTarget}), so it stops chasing and
     * turning and keeps its back to them.
     */
    public static void daze(Entity attacker, ServerPlayer player) {
        int ticks = ModCommonConfig.EPITAPH_DAZE_TICKS.get();
        if (ticks <= 0) {
            return;
        }
        DAZED.put(new Daze(attacker.getUUID(), player.getUUID()), player.getServer().getTickCount() + ticks);
        if (attacker instanceof Mob mob) {
            if (mob.getTarget() == player) {
                mob.setTarget(null);
            }
            if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET) // getMemory throws if it has none
                    && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player) {
                mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET); // mobs run by a brain (piglins, ...)
            }
        }
    }

    /** Whether {@code attacker} is still dazed after {@code user} dodged it. */
    public static boolean isDazed(Entity attacker, Entity user) {
        Integer until = DAZED.get(new Daze(attacker.getUUID(), user.getUUID()));
        return until != null && attacker.getServer() != null && attacker.getServer().getTickCount() < until;
    }

    /** A dazed mob can't pick the user as its target again, even when the user hits it. */
    @SubscribeEvent
    static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target instanceof ServerPlayer user && isDazed(event.getEntity(), user)) {
            event.setCanceled(true);
        }
    }

    /**
     * Puts the player behind {@code attacker} (or at its side), facing it, on a spot with ground not far below (so
     * never in mid-air behind a flying mob). Returns whether there was room.
     */
    public static boolean moveBehind(ServerPlayer player, Entity attacker) {
        return moveBehind(player, attacker, ModCommonConfig.EPITAPH_BEHIND_GAP.get());
    }

    /**
     * {@link #moveBehind(ServerPlayer, Entity)}, {@code backGap} blocks from the attacker's back (Wonder of U's Akefu
     * Step has its own).
     */
    public static boolean moveBehind(ServerPlayer player, Entity attacker, double backGap) {
        float yaw = attacker instanceof LivingEntity living ? living.getYHeadRot() : attacker.getYRot();
        Vec3 facing = Vec3.directionFromRotation(0f, yaw);
        Vec3 back = facing.reverse();
        Vec3 side = new Vec3(-facing.z, 0, facing.x);
        double gap = attacker.getBbWidth() / 2 + player.getBbWidth() / 2 + backGap;
        Vec3[] directions = {back, back.add(side).normalize(), back.subtract(side).normalize(), side, side.reverse()};
        for (Vec3 direction : directions) {
            for (double up : new double[] {0.0, 0.5, 1.0}) {
                Vec3 spot = attacker.position().add(direction.scale(gap)).add(0, up, 0);
                if (fits(player, spot) && grounded(player, spot)) {
                    Vec3 eye = spot.add(0, player.getEyeHeight(), 0);
                    Vec3 aim = attacker.position().add(0, attacker.getBbHeight() * 0.75, 0).subtract(eye);
                    float lookYaw = (float) (Mth.atan2(aim.z, aim.x) * Mth.RAD_TO_DEG) - 90f;
                    float lookPitch = (float) -(Mth.atan2(aim.y, Math.sqrt(aim.x * aim.x + aim.z * aim.z)) * Mth.RAD_TO_DEG);
                    teleport(player, spot, lookYaw, lookPitch);
                    return true;
                }
            }
        }
        return false;
    }

    /** Steps the player across a projectile's path (to a random side first), stopping at walls. */
    public static void sidestep(ServerPlayer player, Vec3 projectileMotion) {
        Vec3 along = projectileMotion.multiply(1, 0, 1);
        along = along.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0f, player.getYRot()) : along.normalize();
        Vec3 left = new Vec3(along.z, 0, -along.x);
        Vec3[] sides = player.getRandom().nextBoolean() ? new Vec3[] {left, left.reverse()} : new Vec3[] {left.reverse(), left};
        double distance = ModCommonConfig.EPITAPH_SIDESTEP.get();
        Vec3 best = player.position();
        for (Vec3 side : sides) {
            Vec3 to = TimeSkip.destination(player, side, distance);
            if (to.distanceToSqr(player.position()) > best.distanceToSqr(player.position()) + 1.0e-6) {
                best = to;
            }
            if (to.distanceTo(player.position()) >= distance - 0.3) {
                break; // a clear step on the first side
            }
        }
        teleport(player, best, player.getYRot(), player.getXRot());
    }

    private static boolean fits(Entity user, Vec3 spot) {
        // a hair smaller, so a spot that only touches a wall (rounding errors) still fits
        AABB box = user.getBoundingBox().move(spot.subtract(user.position())).deflate(1.0e-7);
        return user.level().noCollision(user, box);
    }

    /** Whether there is something to land on (or water) within {@link #MAX_DROP} below the user standing at {@code spot}. */
    private static boolean grounded(Entity user, Vec3 spot) {
        AABB box = user.getBoundingBox().move(spot.subtract(user.position()));
        AABB below = new AABB(box.minX, box.minY - MAX_DROP, box.minZ, box.maxX, box.minY, box.maxZ);
        return !user.level().noCollision(user, below) || user.level().containsAnyLiquid(below);
    }

    private static void teleport(ServerPlayer player, Vec3 to, float yaw, float pitch) {
        player.teleportTo(player.serverLevel(), to.x, to.y, to.z, yaw, pitch);
        player.setYHeadRot(yaw);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    /** A red outline of the user left where they were, for the Stand users near it. */
    private static void afterimage(ServerPlayer player, Vec3 at) {
        ServerLevel level = player.serverLevel();
        int colour = ModColors.EPITAPH_AFTERIMAGE;
        DustParticleOptions dust = new DustParticleOptions(
                new Vector3f((colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f), 1.0f);
        double half = player.getBbHeight() / 2;
        for (ServerPlayer viewer : StandSounds.standUsersInRange(level, at, AFTERIMAGE_RANGE)) {
            level.sendParticles(viewer, dust, true, at.x, at.y + half, at.z, 40, player.getBbWidth() / 3, half / 2, player.getBbWidth() / 3, 0.0);
        }
    }

    // ------------------------------------------------------------------ the window running out, and ending

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (!DAZED.isEmpty()) {
            int now = event.getServer().getTickCount();
            DAZED.values().removeIf(until -> until <= now);
        }
        if (OPEN.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(OPEN.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
            if (player == null) {
                OPEN.remove(id);
            } else if (player.level().getGameTime() >= OPEN.get(id).closesAt()) {
                close(player, false, true);
            }
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            close(player, false, false);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            close(player, false, false);
        }
    }

    /** Leaving the End through its exit portal is a respawn, not a dimension change. */
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            close(player, false, false);
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        OPEN.remove(event.getEntity().getUUID());
    }

    private static void send(ServerPlayer player, EpitaphPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
