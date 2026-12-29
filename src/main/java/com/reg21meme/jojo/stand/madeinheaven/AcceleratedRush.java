package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.AcceleratedRushPayload;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.MovementBoosts;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import com.reg21meme.jojo.stand.Stun;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * Made in Heaven's Accelerated Rush (Z): {@code acceleratedRushDashes} dashes (9) at a speed nothing can follow, through
 * an area in front of the
 * user ({@code acceleratedRushLength} ahead, {@code acceleratedRushHalfWidth} to each side, set by where they face as
 * they press Z), one every {@code acceleratedRushDashTicks}, each crossing in {@code acceleratedRushDashTravelTicks}
 * (the rest is the bounce), and back to where they set off.
 *
 * <ul>
 *   <li>The dashes are the sides of a star round the middle of the area (as many points as dashes), from the user's
 *       spot and back to it (its points jiggled a little every time, and it turns either way): every one passes within
 *       {@link #PASS} of the middle, so whatever stands there is hit by all of them. A wall stops a dash short.</li>
 *   <li>Each dash hits whatever it passes within {@code acceleratedRushHitRadius} of, once: {@code acceleratedRushDamage}
 *       (armor lowers it), no knockback, even right after another hit, and Block does nothing against it
 *       ({@code craftingrequiem:ignores_block}). Each hit stuns ({@link Stun}) for {@code acceleratedRushStunTicks}.</li>
 *   <li>Meanwhile the user is gone from their spot: invisible to everyone (clients hide them, their armor and their
 *       Stand, {@link AcceleratedRushPayload}), held there, and nothing hurts them (except the void and /kill).
 *       Then they are back where they were, in a burst of light blue.</li>
 *   <li>Everyone sees the beams of white light the dashes leave, and sparks where they hit.</li>
 * </ul>
 * A toggle that refuses everything else while it runs (no chop, Block or other ability; Z again does nothing). G, death
 * or leaving ends it early. The cooldown starts when it ends. An Epitaph user dodges the first dash that hits them, like
 * any hit, and whoever got dodged can't hurt them for a while: the rest of the rush passes through them.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class AcceleratedRush {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_1;
    /** The most dashes a rush can have ({@code acceleratedRushDashes} is kept to this, and to an odd number). */
    public static final int MAX_DASHES = 15;
    /** How high above the user's feet the dashes go (the user's middle). */
    public static final double HEIGHT = 1.0;
    /**
     * No dash passes further than this from the middle of the area. A star jiggled at random passes this close often
     * (with 9 points, most do; with 5, about one in ten), so it tries up to {@link #STAR_TRIES}.
     */
    public static final double PASS = 0.8;
    private static final int STAR_TRIES = 128;
    /** How far the star's points (but the first and last, the user's spot) may move up or down. */
    private static final double JIGGLE_HEIGHT = 0.3;
    /** A dash that runs into a wall stops this far short of it. */
    private static final double WALL_GAP = 0.3;
    /** Players within this many blocks see the streaks. */
    private static final double VIEW_RANGE = 160;

    public static final ResourceLocation HOLD_SPEED_ID = CraftingRequiem.id("accelerated_rush_hold");
    public static final ResourceLocation HOLD_JUMP_ID = CraftingRequiem.id("accelerated_rush_hold_jump");

    private static final DustParticleOptions SPARK = new DustParticleOptions(rgb(ModColors.ACCELERATED_RUSH_SPARK), 0.7f);
    private static final DustParticleOptions BURST = new DustParticleOptions(rgb(ModColors.ACCELERATED_RUSH_SPARK), 1.1f);

    private static final class Rush {
        final ServerLevel level;
        final Vec3 start;
        final List<Vec3> points;
        /** Ticks from one dash to the next. */
        final int dashTicks;
        /** Ticks each dash takes to cross (the first of its dashTicks; the rest is the bounce). */
        final int travelTicks;
        /** What each dash already hit (by entity id), so a dash hits each thing once. */
        final List<Set<Integer>> hit = new ArrayList<>();
        int ticks;

        Rush(ServerLevel level, Vec3 start, List<Vec3> points, int dashTicks, int travelTicks) {
            this.level = level;
            this.start = start;
            this.points = points;
            this.dashTicks = dashTicks;
            this.travelTicks = Math.min(travelTicks, dashTicks);
            for (int dash = 0; dash < dashes(); dash++) {
                hit.add(new HashSet<>());
            }
        }

        int dashes() {
            return points.size() - 1;
        }

        int totalTicks() {
            return dashes() * dashTicks;
        }
    }

    /** The rushes going on, by user. Server thread only. */
    private static final Map<UUID, Rush> RUSHING = new HashMap<>();
    /** Who this client has been told is rushing ({@link #setRushingOnClient}). */
    private static final Set<UUID> RUSHING_ON_CLIENT = ConcurrentHashMap.newKeySet();

    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return RUSHING.containsKey(player.getUUID());
        }

        @Override
        public void stop(ServerPlayer player) {
            end(player);
        }

        @Override
        public boolean keyStopsIt() {
            return false;
        }

        @Override
        public boolean attackStopsIt() {
            return false;
        }
    };

    private AcceleratedRush() {}

    /** The ability's action: off they go. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        ServerLevel level = player.serverLevel();
        Vec3 start = player.position();
        List<Vec3> points = path(level, player, start, player.getYRot(), player.getRandom(), dashes(),
                ModCommonConfig.ACCELERATED_RUSH_LENGTH.get(), ModCommonConfig.ACCELERATED_RUSH_HALF_WIDTH.get());
        Rush rush = new Rush(level, start, points, ModCommonConfig.ACCELERATED_RUSH_DASH_TICKS.get(),
                ModCommonConfig.ACCELERATED_RUSH_TRAVEL_TICKS.get());
        RUSHING.put(player.getUUID(), rush);
        MovementBoosts.hold(player, HOLD_SPEED_ID, HOLD_JUMP_ID);
        player.setInvisible(true); // no shadow left behind on anyone's screen
        burst(player);
        StandSounds.playVoice(player, ModSounds.MADE_IN_HEAVEN_RUSH_VOICE); // the user's line, for everyone nearby
        AcceleratedRushPayload payload = new AcceleratedRushPayload(player.getUUID(), points, rush.dashTicks,
                rush.travelTicks);
        for (ServerPlayer viewer : level.players()) {
            if (viewer == player || viewer.distanceToSqr(player) < VIEW_RANGE * VIEW_RANGE) {
                send(viewer, payload);
            }
        }
        return true; // the cooldown starts when it ends
    }

    /**
     * How many dashes a rush has: {@code acceleratedRushDashes}, or the odd number above it (a star with an even number
     * of points can't run through the middle every time and still end where it began), at most {@link #MAX_DASHES}.
     */
    public static int dashes() {
        return Math.min(MAX_DASHES, ModCommonConfig.ACCELERATED_RUSH_DASHES.get() | 1);
    }

    /** Whether the player is in the middle of an Accelerated Rush (on either side). */
    public static boolean isRushing(Entity entity) {
        if (entity.level().isClientSide()) {
            return !RUSHING_ON_CLIENT.isEmpty() && RUSHING_ON_CLIENT.contains(entity.getUUID());
        }
        return !RUSHING.isEmpty() && RUSHING.containsKey(entity.getUUID());
    }

    /** What a client was told ({@link AcceleratedRushPayload}). */
    public static void setRushingOnClient(UUID player, boolean rushing) {
        if (rushing) {
            RUSHING_ON_CLIENT.add(player);
        } else {
            RUSHING_ON_CLIENT.remove(player);
        }
    }

    public static void clearOnClient() {
        RUSHING_ON_CLIENT.clear();
    }

    // ------------------------------------------------------------------ the path

    /**
     * Where the dashes go, for a user standing at {@code feet} and facing {@code yaw}: where the first starts (the
     * user's middle), then where each ends, the last back at the start. Stopped short by walls.
     */
    public static List<Vec3> path(Level level, Entity user, Vec3 feet, float yaw, RandomSource random, int dashes,
                                  double length, double halfWidth) {
        double rad = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 origin = feet.add(0, HEIGHT, 0);
        Vec3 middle = origin.add(forward.scale(length / 2));
        List<Vec3> corners = star(random, dashes, length / 2, halfWidth);

        List<Vec3> points = new ArrayList<>();
        points.add(origin);
        Vec3 at = origin;
        for (int dash = 1; dash <= dashes; dash++) {
            Vec3 corner = corners.get(dash);
            Vec3 target = dash == dashes ? origin
                    : middle.add(forward.scale(corner.x)).add(right.scale(corner.z)).add(0, corner.y, 0);
            at = stopAtWalls(level, user, at, target);
            points.add(at);
        }
        return points;
    }

    /**
     * The star's points round the middle of the area (on an ellipse that fills it), in its own frame (x ahead of the
     * middle, z to the right, y up): the user's spot (straight back), one point for each dash but the last, and the
     * user's spot again. Each dash turns back across the middle, short of straight back by 180 / dashes degrees on
     * average (a star with an odd number of points turns a whole number of times round, so it ends where it began),
     * so every one passes close to the middle. Jiggled at random until every dash passes within {@link #PASS} of it.
     * {@code dashes} must be odd.
     */
    public static List<Vec3> star(RandomSource random, int dashes, double halfLength, double halfWidth) {
        for (int attempt = 0; attempt < STAR_TRIES; attempt++) {
            List<Vec3> corners = star(random, dashes, halfLength, halfWidth, true);
            if (furthestPass(corners) <= PASS) {
                return corners;
            }
        }
        // the even star (9 points in 6 x 7: 0.6 from the middle; 5 points in 6 x 4: 0.93)
        return star(random, dashes, halfLength, halfWidth, false);
    }

    private static List<Vec3> star(RandomSource random, int dashes, double halfLength, double halfWidth, boolean jiggle) {
        double[] shortOf = new double[dashes];
        double average = 180.0 / dashes;
        double sum = 0;
        for (int dash = 0; dash < dashes; dash++) {
            shortOf[dash] = average + (jiggle ? (random.nextDouble() * 2 - 1) * average * 0.5 : 0);
            sum += shortOf[dash];
        }
        double fix = (sum - 180) / dashes; // they add up to 180, so the star closes
        int turn = random.nextBoolean() ? 1 : -1;
        List<Vec3> corners = new ArrayList<>();
        corners.add(new Vec3(-halfLength, 0, 0));
        double angle = 0;
        for (int dash = 0; dash < dashes - 1; dash++) {
            angle += turn * (180 - (shortOf[dash] - fix));
            double rad = Math.toRadians(angle);
            double out = jiggle ? 0.82 + random.nextDouble() * 0.18 : 1;
            double y = jiggle ? (random.nextDouble() * 2 - 1) * JIGGLE_HEIGHT : 0;
            corners.add(new Vec3(-halfLength * Math.cos(rad) * out, y, halfWidth * Math.sin(rad) * out));
        }
        corners.add(new Vec3(-halfLength, 0, 0));
        return corners;
    }

    /** How far from the middle (seen from above) the dash that passes furthest from it does. */
    public static double furthestPass(List<Vec3> corners) {
        double furthest = 0;
        for (int i = 0; i + 1 < corners.size(); i++) {
            furthest = Math.max(furthest, distanceFromMiddle(corners.get(i), corners.get(i + 1)));
        }
        return furthest;
    }

    /** How far the line from {@code a} to {@code b} passes from the origin, seen from above. */
    private static double distanceFromMiddle(Vec3 a, Vec3 b) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        double lengthSqr = dx * dx + dz * dz;
        double t = lengthSqr < 1.0e-9 ? 0 : Math.clamp(-(a.x * dx + a.z * dz) / lengthSqr, 0, 1);
        return Math.hypot(a.x + dx * t, a.z + dz * t);
    }

    private static Vec3 stopAtWalls(Level level, Entity user, Vec3 from, Vec3 to) {
        HitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
        if (wall.getType() == HitResult.Type.MISS) {
            return to;
        }
        Vec3 along = to.subtract(from);
        double length = along.length();
        double stop = Math.max(0, from.distanceTo(wall.getLocation()) - WALL_GAP);
        return length < 1.0e-6 ? from : from.add(along.scale(stop / length));
    }

    // ------------------------------------------------------------------ while it runs

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (RUSHING.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(RUSHING.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
            Rush rush = RUSHING.get(id);
            if (player == null) {
                RUSHING.remove(id); // left without a logout event
                continue;
            }
            StandEntity stand = StandManager.getSummoned(player);
            if (stand == null || stand.isRetracting() || !player.isAlive() || player.level() != rush.level) {
                end(player);
                continue;
            }
            rush.ticks++;
            int dash = (rush.ticks - 1) / rush.dashTicks;
            int into = (rush.ticks - 1) % rush.dashTicks; // ticks into this dash
            if (dash < rush.dashes() && into < rush.travelTicks) {
                if (into == 0) {
                    swish(rush, dash);
                }
                strike(player, stand, rush, dash, into / (double) rush.travelTicks, (into + 1) / (double) rush.travelTicks);
            }
            if (rush.ticks >= rush.totalTicks()) {
                end(player);
            } else {
                player.setInvisible(true); // an effect changing would turn it back off
                player.resetFallDistance();
            }
        }
    }

    /**
     * A dash setting off: its own swish, the three taking turns (the user's ask: nine short swishes you can hear), where
     * it sets off from. Everyone nearby hears it.
     */
    private static void swish(Rush rush, int dash) {
        Vec3 from = rush.points.get(dash);
        rush.level.playSound(null, from.x, from.y, from.z,
                ModSounds.MADE_IN_HEAVEN_RUSH_SWISH.take(dash % ModSounds.MADE_IN_HEAVEN_RUSH_SWISH.size()),
                SoundSource.PLAYERS, 1f, 1f);
    }

    /** Hits what dash {@code dash} went through this tick: from {@code from} to {@code to} of its way (0..1). */
    private static void strike(ServerPlayer player, StandEntity stand, Rush rush, int dash, double from, double to) {
        double radius = ModCommonConfig.ACCELERATED_RUSH_HIT_RADIUS.get();
        Vec3 p = rush.points.get(dash);
        Vec3 q = rush.points.get(dash + 1);
        Vec3 start = p.lerp(q, from);
        Vec3 end = p.lerp(q, to);
        AABB area = new AABB(start, end).inflate(radius + 2);
        for (Entity entity : rush.level.getEntities(player, area, StandCombat::canBeHit)) {
            AABB box = entity.getBoundingBox().inflate(radius);
            if (!box.contains(start) && box.clip(start, end).isEmpty()) {
                continue;
            }
            LivingEntity living = StandCombat.livingTarget(entity);
            if (living == null || spared(player, living) || !rush.hit.get(dash).add(living.getId())) {
                continue;
            }
            hit(player, stand, entity, living, closestOnLine(start, end, entity.getBoundingBox().getCenter()));
        }
    }

    /** The user, their pets and allies, and whatever they ride (or rides them) are never hit. */
    private static boolean spared(ServerPlayer player, LivingEntity living) {
        return living == player || player.isAlliedTo(living) || living.getRootVehicle() == player.getRootVehicle()
                || living instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID());
    }

    private static void hit(ServerPlayer player, StandEntity stand, Entity target, LivingEntity living, Vec3 at) {
        DamageSource source = StandCombat.standDamage(player, stand, ModDamageTypes.MADE_IN_HEAVEN_ACCELERATED_RUSH);
        if (target.hurt(source, ModCommonConfig.ACCELERATED_RUSH_DAMAGE.get().floatValue())) {
            Stun.apply(living, ModCommonConfig.ACCELERATED_RUSH_STUN_TICKS.get());
            ServerLevel level = player.serverLevel();
            level.sendParticles(SPARK, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.0);
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.1, 0.1, 0.1, 0.5);
        }
    }

    private static Vec3 closestOnLine(Vec3 a, Vec3 b, Vec3 point) {
        Vec3 along = b.subtract(a);
        double lengthSqr = along.lengthSqr();
        double t = lengthSqr < 1.0e-9 ? 0 : Math.clamp(point.subtract(a).dot(along) / lengthSqr, 0, 1);
        return a.add(along.scale(t));
    }

    /** Ends the player's rush (if they are rushing): they are back where they set off, and the cooldown starts. */
    public static void end(ServerPlayer player) {
        Rush rush = RUSHING.remove(player.getUUID());
        if (rush == null) {
            return;
        }
        letGo(player);
        if (player.isAlive() && player.level() == rush.level) {
            // only something pushing them (a current, a piston) could have moved them; a fall stays a fall
            Vec3 at = player.position();
            if (Math.hypot(at.x - rush.start.x, at.z - rush.start.z) > 0.05) {
                player.teleportTo(rush.start.x, at.y, rush.start.z);
            }
            burst(player);
        }
        StandAbilities.startCooldown(player, SLOT);
        // to everyone: whoever saw it start may have gone out of range or to another dimension since
        AcceleratedRushPayload over = AcceleratedRushPayload.over(player.getUUID());
        for (ServerPlayer viewer : player.server.getPlayerList().getPlayers()) {
            send(viewer, over);
        }
    }

    private static void send(ServerPlayer player, AcceleratedRushPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    private static void letGo(ServerPlayer player) {
        MovementBoosts.remove(player, HOLD_SPEED_ID, HOLD_JUMP_ID);
        player.setInvisible(player.hasEffect(MobEffects.INVISIBILITY));
    }

    /**
     * A burst of light blue where the user vanishes and comes back. Everyone else sees it (the user would only see it fill
     * their own camera; they get a flash on their screen instead).
     */
    private static void burst(ServerPlayer player) {
        Vec3 c = player.position().add(0, player.getBbHeight() / 2, 0);
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if (viewer != player) {
                player.serverLevel().sendParticles(viewer, BURST, false, c.x, c.y, c.z, 20, 0.3, 0.55, 0.3, 0.0);
                player.serverLevel().sendParticles(viewer, ParticleTypes.END_ROD, false, c.x, c.y, c.z, 4, 0.15, 0.35, 0.15, 0.03);
            }
        }
    }

    private static Vector3f rgb(int colour) {
        return new Vector3f((colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f);
    }

    // ------------------------------------------------------------------ the user is elsewhere

    /** Nothing hurts the user mid-rush (except what goes through invulnerability: the void, /kill). */
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (isRushing(event.getEntity()) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    /** Projectiles fly through the spot the user left. */
    @SubscribeEvent
    static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && isRushing(hit.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Explosions don't push the user. */
    @SubscribeEvent
    static void onExplosion(ExplosionEvent.Detonate event) {
        if (!RUSHING.isEmpty()) {
            event.getAffectedEntities().removeIf(AcceleratedRush::isRushing);
        }
    }

    // The user can't hit, use, break or pick up anything meanwhile (checked on both sides, so the client doesn't
    // predict it)

    @SubscribeEvent
    static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (isRushing(event.getPlayer())) {
            event.setCanPickup(TriState.FALSE);
        }
    }

    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        cancelIfRushing(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        cancelIfRushing(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        cancelIfRushing(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        cancelIfRushing(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        cancelIfRushing(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        cancelIfRushing(event.getEntity(), event);
    }

    private static void cancelIfRushing(Entity player, ICancellableEvent event) {
        if (isRushing(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (RUSHING.remove(event.getEntity().getUUID()) != null && event.getEntity() instanceof ServerPlayer player) {
            letGo(player);
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        RUSHING.clear();
    }
}
