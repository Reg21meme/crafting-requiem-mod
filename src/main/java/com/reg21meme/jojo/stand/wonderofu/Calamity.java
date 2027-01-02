package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.item.Omamori;
import com.reg21meme.jojo.mixin.LivingEntityAccessor;
import com.reg21meme.jojo.network.CalamityChasersPayload;
import com.reg21meme.jojo.stand.StandPassive;
import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Wonder of U's passive, Calamity: nobody can chase its user. Whoever does meets bad luck from whatever is around them,
 * an accident, never an attack.
 *
 * <p><b>Chasing</b> (only chasers are struck, within {@code calamityRange}): a mob whose target is the user, a player
 * looking at them (their crosshair within {@code calamityLookDegrees}, in clear sight; remembered for
 * {@code calamityLookMemoryTicks}), or anyone who hit them in the last {@code calamityHitMemoryTicks} (even a hit Block
 * stopped). Never: their own pets, teammates, anyone their Omamori protects, spectators and creative players, anyone
 * erased by Time Erase (nobody can see them), Stands.
 *
 * <p><b>The misfortune meter:</b> each chaser fills one, in {@code calamityNearTicks} right next to the user up to
 * {@code calamityFarTicks} at the edge of the range; when it is full a {@link BadLuck} that fits where they are strikes
 * them ({@link Surroundings}) and it starts over. Stop chasing and it drains in {@code calamityDrainTicks}.
 *
 * <p>Bad luck has no attacker (nobody did it): Block doesn't stop it, Epitaph and Afterimages can't dodge it. The kill
 * still goes to the Wonder of U user, like Bleeding. Only the user sees who chases them: a faint dark stream behind each
 * ({@link CalamityChasersPayload}, client {@code CalamityClient}). On while they have Wonder of U, out or put away.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Calamity implements StandPassive {
    public static final Calamity PASSIVE = new Calamity();
    /** How often the user's client hears who chases them (ticks), at the most. */
    private static final int SEND_EVERY = 5;
    /** The meter starts filling at the near rate from this close (blocks). */
    private static final double NEAR = 2.0;

    /** The players it is on for, and whom they are being chased by. Server thread only. */
    private static final Map<UUID, User> USERS = new HashMap<>();
    /** Things bad luck does a moment later (a kick after the rear, a creeper's blast, a door swinging back). */
    private static final List<Later> LATER = new ArrayList<>();

    private record Later(ServerLevel level, long at, Runnable task) {}

    /** One Wonder of U user's chasers, by UUID. */
    static final class User {
        final Map<UUID, Chase> chases = new HashMap<>();
        /** What the client was last told (entity id -> meter, 0..255), so it is only told again when it changes. */
        Map<Integer, Integer> sent = Map.of();
        long sentAt;
    }

    /** One chaser of one user. */
    public static final class Chase {
        /** 0 to 1: full strikes. */
        public double meter;
        /** Game time a look or a hit stops counting. */
        long lookUntil = Long.MIN_VALUE;
        long hitUntil = Long.MIN_VALUE;
        /** Whether they chased the user this tick. */
        public boolean chasing;
        /** The last bad luck they met (never the same twice in a row). */
        @Nullable public BadLuck last;
        int entityId;

        @Override
        public String toString() {
            return "Chase[meter=" + meter + ", chasing=" + chasing + ", lookUntil=" + lookUntil + ", hitUntil=" + hitUntil
                    + ", last=" + last + "]";
        }
    }

    private Calamity() {}

    @Override
    public String name() {
        return "calamity";
    }

    @Override
    public void update(ServerPlayer player, boolean on) {
        if (on) {
            User user = USERS.computeIfAbsent(player.getUUID(), id -> new User());
            tick(player, user);
        } else {
            User user = USERS.remove(player.getUUID());
            if (user != null) {
                send(player, Map.of());
            }
        }
    }

    /** Whether Calamity is on for the player (they have Wonder of U). */
    public static boolean isOn(Player player) {
        return USERS.containsKey(player.getUUID());
    }

    /** The player's chase by {@code chaser}, or null (none). For tests and the tour. */
    @Nullable
    public static Chase chase(Player user, Entity chaser) {
        User state = USERS.get(user.getUUID());
        return state == null ? null : state.chases.get(chaser.getUUID());
    }

    /** Whether {@code entity} was chasing the user on the last tick (what Wonder of U's abilities work on). */
    public static boolean isChasing(Player user, Entity entity) {
        Chase chase = chase(user, entity);
        return chase != null && chase.chasing || FlowOfCalamity.isVictim(user, entity); // its victims still chase them
    }

    /** Everyone chasing the user as of the last tick, by UUID (a copy). */
    public static Set<UUID> chasers(Player user) {
        User state = USERS.get(user.getUUID());
        Set<UUID> chasers = new HashSet<>();
        if (state != null) {
            state.chases.forEach((id, chase) -> {
                if (chase.chasing) {
                    chasers.add(id);
                }
            });
        }
        chasers.addAll(FlowOfCalamity.victims(user)); // a victim of Flow of Calamity chases them still
        return chasers;
    }

    private static void tick(ServerPlayer player, User user) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        double range = ModCommonConfig.CALAMITY_RANGE.get();
        Set<UUID> seen = new HashSet<>();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                entity -> entity != player && entity.distanceToSqr(player) <= range * range && canChase(player, entity))) {
            Chase chase = user.chases.get(entity.getUUID());
            // a player the user is hidden from (Akefu Step) can't start chasing them by guessing where they are
            if (entity instanceof Player other && !AkefuStep.isHiddenFrom(player, other) && looksAt(other, player, range)) {
                chase = chase != null ? chase : user.chases.computeIfAbsent(entity.getUUID(), id -> new Chase());
                chase.lookUntil = now + ModCommonConfig.CALAMITY_LOOK_MEMORY_TICKS.get();
            }
            boolean chasing = entity instanceof Mob mob && mob.getTarget() == player
                    || entity instanceof TrainingDummy dummy && dummy.chases() // its menu's Chase: after everyone near
                    || chase != null && (now < chase.lookUntil || now < chase.hitUntil);
            if (!chasing) {
                continue;
            }
            chase = chase != null ? chase : user.chases.computeIfAbsent(entity.getUUID(), id -> new Chase());
            seen.add(entity.getUUID());
            chase.chasing = true;
            chase.entityId = entity.getId();
            if (FlowOfCalamity.isVictim(player, entity)) {
                continue; // its bad luck comes from Flow of Calamity meanwhile, and the meter stands still
            }
            chase.meter += Rainfall.meterRate(player) / fillTicks(entity.distanceTo(player), range); // faster in its rain
            if (chase.meter >= 1.0) {
                chase.meter = 0;
                strike(player, entity, chase);
            }
        }
        double drain = 1.0 / ModCommonConfig.CALAMITY_DRAIN_TICKS.get();
        for (Iterator<Map.Entry<UUID, Chase>> it = user.chases.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Chase> entry = it.next();
            if (seen.contains(entry.getKey())) {
                continue;
            }
            Chase chase = entry.getValue();
            chase.chasing = false;
            chase.meter = Math.max(0, chase.meter - drain);
            if (chase.meter <= 0 && now >= chase.lookUntil && now >= chase.hitUntil) {
                it.remove();
            }
        }
        if (now - user.sentAt >= SEND_EVERY) {
            Map<Integer, Integer> chasers = new HashMap<>();
            for (Chase chase : user.chases.values()) {
                if (chase.chasing) {
                    chasers.put(chase.entityId, Mth.clamp((int) (chase.meter * 255), 0, 255));
                }
            }
            FlowOfCalamity.addStreams(player, chasers);
            if (!chasers.equals(user.sent)) {
                send(player, chasers);
                user.sent = chasers;
            }
            user.sentAt = now;
        }
    }

    /** Ticks a chaser {@code distance} blocks away takes to fill the meter. */
    public static double fillTicks(double distance, double range) {
        double near = ModCommonConfig.CALAMITY_NEAR_TICKS.get();
        double far = ModCommonConfig.CALAMITY_FAR_TICKS.get();
        double t = Mth.clamp((distance - NEAR) / Math.max(1.0e-3, range - NEAR), 0, 1);
        return Math.max(1, Mth.lerp(t, near, far));
    }

    /** Whether {@code entity} can chase {@code user} at all (not their pet, friend, a spectator, ...). */
    public static boolean canChase(Player user, LivingEntity entity) {
        if (!entity.isAlive() || !(entity instanceof Mob || entity instanceof Player || entity instanceof TrainingDummy)) { // not Stands or armor stands
            return false;
        }
        if (entity instanceof Player player && !(player instanceof ServerPlayer server
                ? server.gameMode.getGameModeForPlayer().isSurvival() // what GameTest mock players really are
                : !player.isSpectator() && !player.isCreative())) {
            return false;
        }
        if (entity instanceof OwnableEntity pet && user.getUUID().equals(pet.getOwnerUUID())) {
            return false;
        }
        return !user.isAlliedTo(entity) && !Omamori.protects(user, entity) && !ErasedPlayers.isErased(entity);
    }

    /** Whether {@code viewer}'s crosshair is on (or near) {@code user}, with nothing in between. */
    public static boolean looksAt(Player viewer, LivingEntity user, double range) {
        Vec3 eye = viewer.getEyePosition();
        Vec3 to = user.getBoundingBox().getCenter().subtract(eye);
        double distance = to.length();
        if (distance < 1.0e-3) {
            return true;
        }
        if (distance > range) {
            return false;
        }
        double cos = viewer.getViewVector(1f).dot(to) / distance;
        double degrees = Math.toDegrees(Math.acos(Mth.clamp(cos, -1, 1)));
        // the user's own size counts: from close by, looking at their feet still looks at them
        double body = Math.toDegrees(Math.atan2(user.getBbHeight() * 0.5, distance));
        return degrees <= ModCommonConfig.CALAMITY_LOOK_DEGREES.get() + body && viewer.hasLineOfSight(user);
    }

    /** Bad luck strikes {@code chaser}: one that fits where they are. */
    static void strike(ServerPlayer user, LivingEntity chaser, Chase chase) {
        Surroundings where = Surroundings.of(chaser);
        BadLuck luck = Rainfall.rainsOn(user, chaser) ? BadLuck.RAINDROPS // out in the user's Rainfall: always the raindrops
                : BadLuck.pick(where, chase.last, chaser.getRandom());
        if (luck != null) {
            chase.last = luck;
            luck.strike(user, where);
        }
    }

    /** Strikes {@code chaser} with {@code luck} now, whether it fits or not (tests and the tour). */
    public static void strike(ServerPlayer user, LivingEntity chaser, BadLuck luck) {
        luck.strike(user, Surroundings.of(chaser));
    }

    /** Someone hit the user: they chase them for a while (their meter keeps going even if they stop looking). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getSource().getEntity() instanceof LivingEntity attacker)
                || attacker == player) {
            return;
        }
        User user = USERS.get(player.getUUID());
        if (user != null && canChase(player, attacker)) {
            user.chases.computeIfAbsent(attacker.getUUID(), id -> new Chase()).hitUntil =
                    player.level().getGameTime() + ModCommonConfig.CALAMITY_HIT_MEMORY_TICKS.get();
        }
    }

    // ---------------------------------------------------------------- what every bad luck uses

    /** The kill goes to the Wonder of U user if {@code target} dies of this (as a real hit's credit lasts). */
    static void credit(ServerPlayer user, LivingEntity target) {
        target.setLastHurtByPlayer(user);
        ((LivingEntityAccessor) target).craftingrequiem$setLastHurtByPlayerTime(Bleeding.KILL_CREDIT_TICKS);
    }

    /**
     * {@code amount} of {@code type} to {@code target}: no attacker, no position, the kill to {@code user}. Its hurt
     * cooldown and last hurt are put back afterwards, like Bleeding's, so it changes nothing about the next real hit.
     */
    static boolean hurt(ServerPlayer user, LivingEntity target, ResourceKey<DamageType> type, double amount) {
        if (amount <= 0) {
            return false;
        }
        credit(user, target);
        LivingEntityAccessor state = (LivingEntityAccessor) target;
        int cooldown = target.invulnerableTime;
        float lastHurt = state.craftingrequiem$getLastHurt();
        boolean hurt = target.hurt(source(target.level().registryAccess(), type), (float) amount);
        target.invulnerableTime = cooldown;
        state.craftingrequiem$setLastHurt(lastHurt);
        return hurt;
    }

    static DamageSource source(net.minecraft.core.RegistryAccess registries, ResourceKey<DamageType> type) {
        return new DamageSource(registries.registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type));
    }

    /** Pushes {@code entity} along {@code direction} (flattened) at {@code speed}, lifting it {@code up}. */
    static void push(LivingEntity entity, Vec3 direction, double speed, double up) {
        Vec3 flat = new Vec3(direction.x, 0, direction.z);
        if (flat.lengthSqr() < 1.0e-6) {
            double angle = entity.getRandom().nextDouble() * Math.PI * 2;
            flat = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        }
        flat = flat.normalize().scale(speed);
        entity.setDeltaMovement(flat.x, Math.max(entity.getDeltaMovement().y, up), flat.z);
        entity.hasImpulse = true;
        entity.hurtMarked = true; // a player's client moves them: it has to be told
    }

    /** Pushes {@code entity} so it stumbles as far as {@code target} (a hop that lands about there). */
    static void pushToward(LivingEntity entity, Vec3 target) {
        Vec3 to = target.subtract(entity.position());
        double across = Math.sqrt(to.x * to.x + to.z * to.z);
        push(entity, to, Mth.clamp(0.2 * across + 0.2, 0.35, 1.1), 0.32);
    }

    /** Runs {@code task} {@code ticks} from now (on the server thread). */
    static void later(ServerLevel level, int ticks, Runnable task) {
        LATER.add(new Later(level, level.getGameTime() + ticks, task));
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (LATER.isEmpty()) {
            return;
        }
        List<Later> due = new ArrayList<>();
        for (Iterator<Later> it = LATER.iterator(); it.hasNext(); ) {
            Later later = it.next();
            if (later.level.getGameTime() >= later.at) {
                due.add(later);
                it.remove();
            }
        }
        due.forEach(later -> later.task.run());
    }

    private static void send(ServerPlayer player, Map<Integer, Integer> chasers) {
        CalamityChasersPayload payload = CalamityChasersPayload.of(chasers);
        if (player.connection != null && player.connection.hasChannel(payload)) { // not GameTest mock players
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /** A bolt of bad luck only looks like lightning: no sculk sensor or warden hears it strike. */
    @SubscribeEvent
    static void onGameEvent(VanillaGameEvent event) {
        if (BadLuck.isCalamityBolt(event.getCause())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        USERS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        USERS.clear();
        LATER.clear();
    }
}
