package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.network.AfterimagePayload;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandPassive;
import com.reg21meme.jojo.stand.StandPassives;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Made in Heaven's second passive: it moves so fast that hits sometimes land where its user just was.
 *
 * <p>While its user runs faster than {@code afterimagesMinSpeed} (blocks a second along the ground, over the last
 * {@link #WINDOW} ticks) and isn't blocking, each hit that has an attacker (melee, mobs, projectiles, other Stands) is
 * cancelled with a chance: {@code afterimagesChance} (25%), {@code afterimagesWorldChance} (50%) while Accelerated
 * World is on, {@code afterimagesResetChance} (75%) while Universe Reset is. Never dodged: explosions, anything with no
 * attacker (bleeding, falls, fire), /kill and the void, thorns, the user's own projectiles, and another Made in
 * Heaven's Universe Reset hit (it already happened). An arrow or trident it dodges flies on through where they were.
 *
 * <p>On a dodge everyone near sees a light blue see-through copy of the user, frozen in their pose, flicker where they
 * stood and break into dust ({@link AfterimagePayload}, client {@code AfterimageClient}). No sound yet.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Afterimages implements StandPassive {
    public static final Afterimages PASSIVE = new Afterimages();
    /** Ticks over which the user's speed is measured (a quarter second). */
    public static final int WINDOW = 5;
    /** A move longer than this in one tick is a teleport, not running: the measuring starts over. */
    private static final double TELEPORT = 8.0;
    /** Blocks within which players see the afterimage. */
    private static final double VIEW_RANGE = 96;
    /** Ticks an arrow that went through an afterimage keeps passing through that user (it may touch them next tick). */
    private static final int PASS_TICKS = 10;

    /** How far each user ran in each of the last ticks, while the passive is on. Server thread only. */
    private static final Map<UUID, Runner> RUNNERS = new HashMap<>();
    /** Arrows that went through an afterimage: the user and until when (game time). Server thread only. */
    private static final Map<Entity, Pass> PASSING = new WeakHashMap<>();
    /** The arrow that just rolled to hit, and when: its damage, which follows at once, isn't rolled again. */
    @Nullable
    private static Entity landing;
    private static long landingAt;

    private record Pass(UUID user, long until) {}

    private Afterimages() {}

    @Override
    public String name() {
        return "afterimages";
    }

    @Override
    public void update(ServerPlayer player, boolean on) {
        if (!on) {
            RUNNERS.remove(player.getUUID());
            return;
        }
        RUNNERS.computeIfAbsent(player.getUUID(), uuid -> new Runner()).step(player);
    }

    /** How fast the player ran over the last {@link #WINDOW} ticks, in blocks a second along the ground; 0 while off. */
    public static double speed(ServerPlayer player) {
        Runner runner = RUNNERS.get(player.getUUID());
        return runner == null ? 0 : runner.speed();
    }

    /**
     * The share of hits the player dodges now: 0 unless Made in Heaven is out, they run fast enough and aren't
     * blocking; else the chance for Universe Reset, Accelerated World or neither.
     */
    public static double chance(ServerPlayer player) {
        Runner runner = RUNNERS.get(player.getUUID());
        if (runner == null || !StandPassives.isOut(player) || runner.speed() < ModCommonConfig.AFTERIMAGES_MIN_SPEED.get()
                || StandCombat.isBlocking(player) || player.isBlocking()
                || AcceleratedRush.isRushing(player)) { // nothing touches them then anyway, and they're out of sight
            return 0;
        }
        if (UniverseReset.isActive(player)) {
            return ModCommonConfig.AFTERIMAGES_RESET_CHANCE.get();
        }
        if (AcceleratedWorld.isActive(player)) {
            return ModCommonConfig.AFTERIMAGES_WORLD_CHANCE.get();
        }
        return ModCommonConfig.AFTERIMAGES_CHANCE.get();
    }

    /** Whether this hit is one Afterimages could dodge at all: it has an attacker, and isn't an explosion, ... */
    public static boolean canDodge(ServerPlayer player, DamageSource source) {
        if (source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.THORNS) || source.is(ModDamageTypes.MADE_IN_HEAVEN_UNIVERSE_RESET)) {
            return false; // explosions; /kill and the void; the thorns of what they hit; stored hits (they already happened)
        }
        Entity attacker = source.getEntity();
        return attacker != null && attacker != player; // not bleeding, falls, fire, ... nor their own arrow
    }

    /** Rolls whether this hit is dodged. */
    public static boolean dodges(ServerPlayer player, DamageSource source, float amount) {
        if (amount <= 0f || !canDodge(player, source)) {
            return false;
        }
        double chance = chance(player);
        return chance > 0 && player.getRandom().nextDouble() < chance;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !RUNNERS.containsKey(player.getUUID())) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.getDirectEntity() != null && source.getDirectEntity() == landing
                && player.level().getGameTime() == landingAt) {
            landing = null; // an arrow that already rolled to hit as it touched them
            return;
        }
        if (dodges(player, source, event.getAmount())) {
            event.setCanceled(true);
            afterimage(player);
        }
    }

    /** An arrow or trident about to hit: rolled here, so one that is dodged flies on through where they were. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ServerPlayer player)
                || !(event.getProjectile() instanceof AbstractArrow arrow) || !RUNNERS.containsKey(player.getUUID())
                || player.getAbilities().invulnerable) { // in creative it would just bounce off
            return;
        }
        long now = player.level().getGameTime();
        Pass pass = PASSING.get(arrow);
        if (pass != null && pass.user().equals(player.getUUID()) && now <= pass.until()) {
            event.setCanceled(true); // still going through the afterimage
            return;
        }
        Entity owner = arrow.getOwner();
        if (owner == null || owner == player) {
            return; // from a dispenser (no attacker), or their own
        }
        double chance = chance(player);
        if (chance > 0 && player.getRandom().nextDouble() < chance) {
            event.setCanceled(true);
            PASSING.put(arrow, new Pass(player.getUUID(), now + PASS_TICKS));
            afterimage(player);
        } else {
            landing = arrow;
            landingAt = now;
        }
    }

    /** Everyone near sees the user's afterimage where the server has them. */
    private static void afterimage(ServerPlayer player) {
        AfterimagePayload payload = new AfterimagePayload(player.getId(), player.getX(), player.getY(), player.getZ());
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if ((viewer == player || viewer.distanceToSqr(player) < VIEW_RANGE * VIEW_RANGE)
                    && viewer.connection != null && viewer.connection.hasChannel(payload)) { // not GameTest mock players
                PacketDistributor.sendToPlayer(viewer, payload);
            }
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        RUNNERS.remove(event.getEntity().getUUID());
    }

    /** One user's recent running: how far they went along the ground in each of the last {@link #WINDOW} ticks. */
    private static final class Runner {
        private final double[] steps = new double[WINDOW];
        private int next;
        @Nullable
        private ResourceKey<Level> level;
        @Nullable
        private Vec3 last;

        void step(ServerPlayer player) {
            Vec3 now = player.position();
            if (last == null || level != player.level().dimension()) {
                restart(player, now);
                return;
            }
            double step = Math.hypot(now.x - last.x, now.z - last.z);
            if (step > TELEPORT) {
                restart(player, now);
                return;
            }
            steps[next] = step;
            next = (next + 1) % WINDOW;
            last = now;
        }

        private void restart(ServerPlayer player, Vec3 now) {
            java.util.Arrays.fill(steps, 0);
            level = player.level().dimension();
            last = now;
        }

        double speed() {
            double sum = 0;
            for (double step : steps) {
                sum += step;
            }
            return sum / WINDOW * 20;
        }
    }
}
