package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.AkefuStepPayload;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandSounds;
import com.reg21meme.jojo.stand.kingcrimson.Epitaph;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * Wonder of U's Akefu Step (Z): its user steps behind the chaser they look at, within {@code akefuStepReach}, the way
 * Epitaph puts King Crimson's user behind an attacker ({@link Epitaph#moveBehind}), with a puff of maroon dust where they
 * leave and where they land (that one for everyone but the user) and, as they land, the user's line (for everyone who
 * can still see them) and its effect (for the Stand users who can).
 *
 * <p><b>The chaser:</b> the one under the crosshair (as the client reports it, like a strike), else the chaser nearest
 * the crosshair within {@code akefuStepAimDegrees}, in clear sight (aiming exactly at a mob 16 blocks off is hard). Only
 * a chaser, as {@link Calamity} counts them: at anyone else it is refused ("X isn't chasing you.") with no cooldown, as it
 * is when nobody is there or there is no room behind them.
 *
 * <p><b>Hidden:</b> then for {@code akefuStepHiddenTicks} the user is hidden from everyone who wasn't chasing them at the
 * step (the chasers then, the one stepped behind and any mob after them are the only ones who still see them), so
 * nothing new can start chasing them: a mob can't make them its target, and a player's client doesn't draw them or their
 * Stand ({@link AkefuStepPayload}, client {@code AkefuStepClient}) and their look doesn't count as chasing. Whoever the
 * user hurts sees them again (and can go after them), and so does whoever hurts the user. Those who can never chase them
 * (their pets, allies, anyone their Omamori protects, creative players) are never hidden from. It ends when the time runs
 * out, on death, a dimension change, a respawn or logout. Not a toggle: it blocks nothing, and the cooldown starts at the
 * step.
 *
 * <p>No Stand move yet.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class AkefuStep {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_1;

    /** Each hidden user's state, by user. Server thread only. */
    private static final Map<UUID, Hidden> HIDDEN = new HashMap<>();

    /** One user hidden after a step. */
    private static final class Hidden {
        /** Game time it ends. */
        final long endsAt;
        /** Who still sees the user: the chasers at the step, the one stepped behind, whoever hit or was hit since. */
        final Set<UUID> seenBy;
        /** The players whose clients were told the user is hidden (they are told again when they see them). */
        final Set<UUID> told = new HashSet<>();

        Hidden(long endsAt, Set<UUID> seenBy) {
            this.endsAt = endsAt;
            this.seenBy = seenBy;
        }
    }

    private AkefuStep() {}

    /** How far away the chaser can be; also how far out the client reports what is under its crosshair. */
    public static double reach(Player player) {
        return ModCommonConfig.AKEFU_STEP_REACH.get();
    }

    /** The ability's action: the step. False (no cooldown) if there is no chaser there, or no room behind them. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        double reach = reach(player);
        Entity aimed = StandCombat.strikeTarget(player, reach);
        LivingEntity atCrosshair = aimed == null ? null : StandCombat.livingTarget(aimed);
        LivingEntity target = atCrosshair != null && Calamity.isChasing(player, atCrosshair) ? atCrosshair
                : nearestChaser(player, reach);
        if (target == null) {
            player.displayClientMessage(atCrosshair == null
                    ? Component.translatable("message.craftingrequiem.akefu_step.no_chaser")
                    : Component.translatable("message.craftingrequiem.akefu_step.not_chasing", atCrosshair.getDisplayName()), true);
            return false;
        }
        Vec3 from = player.position();
        if (!Epitaph.moveBehind(player, target, ModCommonConfig.AKEFU_STEP_BEHIND_GAP.get())) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.akefu_step.no_room",
                    target.getDisplayName()), true);
            return false;
        }
        puff(player, from, true);
        puff(player, player.position(), false); // in the user's own face it filled their view
        hide(player, target);
        // as they land, following them: only those who can still see them (it would give them away)
        StandSounds.playVoice(player, ModSounds.WONDER_OF_U_AKEFU_STEP_VOICE, listener -> !isHiddenFrom(player, listener));
        StandSounds.playStandSound(player, ModSounds.WONDER_OF_U_AKEFU_STEP_EFFECT, listener -> !isHiddenFrom(player, listener));
        return true;
    }

    /**
     * The chaser nearest the player's crosshair within {@code akefuStepAimDegrees} (the angle to its middle, less its
     * own size as seen from there), within {@code reach} and in clear sight; null if none.
     */
    @Nullable
    static LivingEntity nearestChaser(ServerPlayer player, double reach) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1f);
        double limit = ModCommonConfig.AKEFU_STEP_AIM_DEGREES.get();
        LivingEntity best = null;
        double bestAngle = Double.MAX_VALUE;
        for (LivingEntity entity : player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(reach), entity -> entity != player && Calamity.isChasing(player, entity))) {
            AABB box = entity.getBoundingBox();
            if (box.distanceToSqr(eye) > reach * reach) {
                continue;
            }
            Vec3 to = box.getCenter().subtract(eye);
            double distance = to.length();
            double angle = 0;
            if (distance > 1.0e-3) {
                double size = Math.toDegrees(Math.atan2(Math.max(entity.getBbWidth(), entity.getBbHeight()) * 0.5, distance));
                angle = Math.max(0, Math.toDegrees(Math.acos(Mth.clamp(look.dot(to) / distance, -1, 1))) - size);
            }
            if (angle <= limit && angle < bestAngle && player.hasLineOfSight(entity)) {
                best = entity;
                bestAngle = angle;
            }
        }
        return best;
    }

    /** A puff of maroon dust and smoke where the user stands (or stood), for everyone near (the user too if {@code toUser}). */
    private static void puff(ServerPlayer player, Vec3 at, boolean toUser) {
        ServerLevel level = player.serverLevel();
        int colour = ModColors.AKEFU_STEP_PUFF;
        DustParticleOptions dust = new DustParticleOptions(
                new Vector3f((colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f), 1.4f);
        double half = player.getBbHeight() / 2;
        double width = player.getBbWidth();
        for (ServerPlayer viewer : level.players()) {
            if (viewer != player || toUser) {
                level.sendParticles(viewer, dust, false, at.x, at.y + half, at.z, 28, width / 2, half / 2, width / 2, 0.02);
                level.sendParticles(viewer, ParticleTypes.POOF, false, at.x, at.y + half, at.z, 8, width / 3, half / 2,
                        width / 3, 0.02);
            }
        }
    }

    // ------------------------------------------------------------------ hidden

    /** Hides the player from everyone who isn't chasing them (or {@code target}) now. */
    private static void hide(ServerPlayer player, LivingEntity target) {
        end(player); // a step while still hidden (cooldowns off) starts over
        int ticks = ModCommonConfig.AKEFU_STEP_HIDDEN_TICKS.get();
        if (ticks <= 0) {
            return;
        }
        Set<UUID> seenBy = Calamity.chasers(player);
        seenBy.add(target.getUUID());
        double range = ModCommonConfig.CALAMITY_RANGE.get();
        // a mob that made them its target this tick chases them too (Calamity counts it from its next tick)
        for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range),
                mob -> targets(mob, player))) {
            seenBy.add(mob.getUUID());
        }
        Hidden hidden = new Hidden(player.level().getGameTime() + ticks, seenBy);
        HIDDEN.put(player.getUUID(), hidden);
        for (ServerPlayer viewer : player.getServer().getPlayerList().getPlayers()) {
            tell(player, hidden, viewer);
        }
    }

    private static boolean targets(Mob mob, Player user) {
        return mob.getTarget() == user || mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET) // getMemory throws if it has none
                && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == user;
    }

    /** Whether the player is hidden after an Akefu Step (from anyone at all). */
    public static boolean isHidden(Player user) {
        return !user.level().isClientSide() && HIDDEN.containsKey(user.getUUID());
    }

    /**
     * Whether {@code user} is hidden from {@code viewer}: hidden after a step, and {@code viewer} wasn't chasing them then
     * and hasn't hit or been hit by them since, but could chase them (not their pet, ally, ...). Server side.
     */
    public static boolean isHiddenFrom(Player user, Entity viewer) {
        Hidden hidden = user.level().isClientSide() ? null : HIDDEN.get(user.getUUID());
        return hidden != null && viewer != user && !hidden.seenBy.contains(viewer.getUUID())
                && viewer instanceof LivingEntity living && Calamity.canChase(user, living);
    }

    /** Tells {@code viewer}'s client to stop drawing the user, if the user is hidden from them. */
    private static void tell(ServerPlayer user, Hidden hidden, ServerPlayer viewer) {
        int left = (int) (hidden.endsAt - user.level().getGameTime());
        if (left > 0 && isHiddenFrom(user, viewer) && send(viewer, new AkefuStepPayload(user.getUUID(), left))) {
            hidden.told.add(viewer.getUUID());
        }
    }

    /** {@code seer} sees the user again (they hit it, or it hit them): a mob can go after them, a player draws them. */
    private static void reveal(ServerPlayer user, LivingEntity seer) {
        Hidden hidden = HIDDEN.get(user.getUUID());
        if (hidden == null || !hidden.seenBy.add(seer.getUUID())) {
            return;
        }
        if (seer instanceof ServerPlayer viewer && hidden.told.remove(viewer.getUUID())) {
            send(viewer, new AkefuStepPayload(user.getUUID(), 0));
        }
    }

    /** Ends the player's hidden time, if they are hidden: everyone sees them again. */
    public static void end(ServerPlayer player) {
        end(player.getServer(), player.getUUID());
    }

    private static void end(@Nullable MinecraftServer server, UUID id) {
        Hidden hidden = HIDDEN.remove(id);
        if (hidden == null || server == null) {
            return;
        }
        for (UUID viewerId : hidden.told) {
            ServerPlayer viewer = server.getPlayerList().getPlayer(viewerId);
            if (viewer != null) {
                send(viewer, new AkefuStepPayload(id, 0));
            }
        }
    }

    /** Only over connections that have the channel (not GameTest mock players). Returns whether it was sent. */
    private static boolean send(ServerPlayer player, AkefuStepPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ events

    /** A mob the user is hidden from can't make them its target. */
    @SubscribeEvent
    static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!HIDDEN.isEmpty() && event.getNewAboutToBeSetTarget() instanceof ServerPlayer user
                && isHiddenFrom(user, event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /**
     * Whatever the hidden user hurts (their Stand, their own hit, their arrows) sees them again, and so does whoever
     * hurts them: it found them. A hit stopped by Block or dodged counts too.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (HIDDEN.isEmpty()) {
            return;
        }
        LivingEntity hurt = event.getEntity();
        Entity attacker = event.getSource().getEntity();
        if (attacker == null || attacker == hurt) {
            return;
        }
        if (attacker instanceof ServerPlayer user && HIDDEN.containsKey(user.getUUID())) {
            reveal(user, hurt);
        }
        if (hurt instanceof ServerPlayer user && attacker instanceof LivingEntity living && HIDDEN.containsKey(user.getUUID())) {
            reveal(user, living);
        }
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (HIDDEN.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (UUID id : List.copyOf(HIDDEN.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || player.level().getGameTime() >= HIDDEN.get(id).endsAt) {
                end(server, id);
            }
        }
    }

    /** Someone joining while a user is hidden doesn't see them either. */
    @SubscribeEvent
    static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (HIDDEN.isEmpty() || !(event.getEntity() instanceof ServerPlayer joined)) {
            return;
        }
        for (Map.Entry<UUID, Hidden> entry : HIDDEN.entrySet()) {
            ServerPlayer user = joined.getServer().getPlayerList().getPlayer(entry.getKey());
            if (user != null && user != joined) {
                tell(user, entry.getValue(), joined);
            }
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player);
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player);
        }
    }

    /** Leaving the End through its exit portal is a respawn, not a dimension change. */
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player);
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        HIDDEN.clear();
    }
}
