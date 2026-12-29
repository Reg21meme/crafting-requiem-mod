package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.network.AfterimagePayload;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.StandPassive;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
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
 * Made in Heaven's second passive: it moves so fast that hits land where its user just was.
 *
 * <p>Whenever its user has Made in Heaven (out or put away), a share of the hits that have an attacker (melee, mobs,
 * projectiles, other Stands) go through them, running or standing, blocking or not: {@code afterimagesChance} (25%),
 * {@code afterimagesWorldChance} (75%) while Accelerated World is on and {@code afterimagesResetChance} (100%) while
 * Universe Reset is (the user's numbers). Never dodged: explosions, anything with no attacker (bleeding, falls,
 * fire), /kill and the void, thorns, the user's own projectiles, and another Made in Heaven's Universe Reset hit (it
 * already happened). An arrow or trident that goes through flies on through them (in creative too); its chance is
 * rolled as it touches them, and one that doesn't go through lands as usual.
 *
 * <p>Each one shows the mirage: everyone near sees a light blue see-through copy of the user, frozen in their pose,
 * flicker a block toward where the hit came from (so the user sees their own in front of them) and break into dust
 * ({@link AfterimagePayload}, client {@code AfterimageClient}), and everyone near hears the hit go through
 * ({@link ModSounds#MADE_IN_HEAVEN_AFTERIMAGE}; at most every {@link #SOUND_GAP_TICKS}, so a crowd of hits is one sound).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Afterimages implements StandPassive {
    public static final Afterimages PASSIVE = new Afterimages();
    /** Blocks within which players see the mirage. */
    private static final double VIEW_RANGE = 96;
    /** How far toward where the hit came from the copy stands, in blocks: out of the user's body, so they see it. */
    public static final double MIRAGE_OFFSET = 1.0;
    /** Ticks an arrow that went through the user keeps passing through them (it may touch them again next tick). */
    private static final int PASS_TICKS = 10;

    /** The players it is on for (Made in Heaven out). Server thread only. */
    private static final Set<UUID> ON = new HashSet<>();
    /** At most one sound this often per user (ticks). */
    private static final int SOUND_GAP_TICKS = 4;
    /** When each user's last sound played (game time). */
    private static final Map<UUID, Long> LAST_SOUND = new HashMap<>();
    /** Arrows that went through a user: the user and until when (game time). Server thread only. */
    private static final Map<Entity, Pass> PASSING = new WeakHashMap<>();
    /** Arrows whose roll said they land on a user: their hit isn't rolled again. Server thread only. */
    private static final Map<Entity, UUID> LANDING = new WeakHashMap<>();

    private record Pass(UUID user, long until) {}

    private Afterimages() {}

    @Override
    public String name() {
        return "afterimages";
    }

    @Override
    public void update(ServerPlayer player, boolean on) {
        if (on) {
            ON.add(player.getUUID());
        } else {
            ON.remove(player.getUUID());
        }
    }

    /** Whether hits can go through the player now: they have Made in Heaven (and aren't mid-rush, untouchable anyway). */
    public static boolean isOn(ServerPlayer player) {
        return ON.contains(player.getUUID()) && player.isAlive() && !AcceleratedRush.isRushing(player);
    }

    /** The share of hits that go through the player now (0 while it is off). */
    public static double chance(ServerPlayer player) {
        return isOn(player) ? chance(AcceleratedWorld.isActive(player), UniverseReset.isActive(player)) : 0;
    }

    /** The share of hits that go through: during Accelerated World, during Universe Reset, or neither. */
    public static double chance(boolean world, boolean reset) {
        if (reset) {
            return ModCommonConfig.AFTERIMAGES_RESET_CHANCE.get();
        }
        return world ? ModCommonConfig.AFTERIMAGES_WORLD_CHANCE.get() : ModCommonConfig.AFTERIMAGES_CHANCE.get();
    }

    /** One roll of the chance: whether this hit goes through. */
    private static boolean rolls(ServerPlayer player) {
        double chance = chance(player);
        return chance >= 1 || chance > 0 && player.getRandom().nextDouble() < chance;
    }

    /** Whether this hit is one that goes through: it has an attacker, and isn't an explosion, ... */
    public static boolean canDodge(ServerPlayer player, DamageSource source) {
        if (source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.THORNS) || source.is(ModDamageTypes.MADE_IN_HEAVEN_UNIVERSE_RESET)) {
            return false; // explosions; /kill and the void; the thorns of what they hit; stored hits (they already happened)
        }
        Entity attacker = source.getEntity();
        return attacker != null && attacker != player; // not bleeding, falls, fire, ... nor their own arrow
    }

    /** Whether this hit goes through the player now (rolls the chance). */
    public static boolean dodges(ServerPlayer player, DamageSource source, float amount) {
        if (amount <= 0f || !isOn(player) || !canDodge(player, source)) {
            return false;
        }
        Entity direct = source.getDirectEntity();
        if (direct != null && player.getUUID().equals(LANDING.get(direct))) {
            return false; // an arrow already rolled as it touched them, and lands
        }
        return rolls(player);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && dodges(player, event.getSource(), event.getAmount())) {
            event.setCanceled(true);
            DamageSource source = event.getSource();
            Vec3 from = source.getDirectEntity() instanceof Projectile projectile
                    ? player.position().subtract(projectile.getDeltaMovement()) // where it flew in from
                    : source.getSourcePosition();
            mirage(player, from);
        }
    }

    /** An arrow or trident about to hit: it flies on through them. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ServerPlayer player)
                || !(event.getProjectile() instanceof AbstractArrow arrow) || !isOn(player)) {
            return;
        }
        long now = player.level().getGameTime();
        Pass pass = PASSING.get(arrow);
        if (pass != null && pass.user().equals(player.getUUID()) && now <= pass.until()) {
            event.setCanceled(true); // still going through
            return;
        }
        Entity owner = arrow.getOwner();
        if (owner == null || owner == player) {
            return; // from a dispenser (no attacker), or their own
        }
        if (!rolls(player)) {
            LANDING.put(arrow, player.getUUID()); // it hits them: its damage isn't rolled again
            return;
        }
        event.setCanceled(true);
        PASSING.put(arrow, new Pass(player.getUUID(), now + PASS_TICKS));
        mirage(player, player.position().subtract(arrow.getDeltaMovement()));
    }

    /**
     * Everyone near sees the user's mirage: where the server has them, moved {@link #MIRAGE_OFFSET} toward {@code from}
     * (where the hit came from) along the ground.
     */
    private static void mirage(ServerPlayer player, @Nullable Vec3 from) {
        long now = player.level().getGameTime();
        Long last = LAST_SOUND.get(player.getUUID());
        if (last == null || now - last >= SOUND_GAP_TICKS || now < last) {
            LAST_SOUND.put(player.getUUID(), now);
            StandSounds.playForEveryone(player, ModSounds.MADE_IN_HEAVEN_AFTERIMAGE);
        }
        Vec3 toward = from == null ? Vec3.ZERO : new Vec3(from.x - player.getX(), 0, from.z - player.getZ());
        Vec3 offset = toward.lengthSqr() < 1.0e-6 ? Vec3.ZERO : toward.normalize().scale(MIRAGE_OFFSET);
        AfterimagePayload payload = new AfterimagePayload(player.getId(), player.getX(), player.getY(), player.getZ(),
                (float) offset.x, (float) offset.z);
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if ((viewer == player || viewer.distanceToSqr(player) < VIEW_RANGE * VIEW_RANGE)
                    && viewer.connection != null && viewer.connection.hasChannel(payload)) { // not GameTest mock players
                PacketDistributor.sendToPlayer(viewer, payload);
            }
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ON.remove(event.getEntity().getUUID());
        LAST_SOUND.remove(event.getEntity().getUUID());
    }
}
