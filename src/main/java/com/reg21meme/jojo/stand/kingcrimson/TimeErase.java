package com.reg21meme.jojo.stand.kingcrimson;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.TimeEraseFlashPayload;
import com.reg21meme.jojo.network.TimeEraseStatePayload;
import com.reg21meme.jojo.network.TimeEraseViewPayload;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * King Crimson's Time Erase (V, S tier). Press V: every mob and player within {@code timeEraseRadius}
 * is captured where it stands. For up to {@code timeEraseDurationTicks} the user is erased from time:
 * <ul>
 *   <li>nobody can see or hear them, or their Stand ({@link ErasedPlayers}, the mixins, the client);</li>
 *   <li>nothing can hurt, hit, push or target them (hits, arrows and explosions pass through);</li>
 *   <li>they move {@code timeEraseSpeedBonus} faster and jump {@code timeEraseJumpBonus} blocks higher
 *       (attribute modifiers, so there are no potion particles), and never take fall damage;</li>
 *   <li>they can't break, place or use blocks, use items, interact with or pick up anything, block, or
 *       use the Stand's other abilities.</li>
 * </ul>
 * It ends when V is pressed again, the time runs out, the user attacks (the attack still goes through,
 * as time comes back), puts the Stand away, dies, changes dimension (leaving the End too) or leaves. Then every captured mob
 * and player that is still alive is snapped back to where it was, however far it went (a player who died and
 * respawned meanwhile is someone new, and stays put); projectiles fired meanwhile vanish (an arrow or trident
 * that could be picked up goes back to whoever fired it, so nothing is lost); the user stays where they walked;
 * and the cooldown starts. Health, blocks and items are not reset. Entities that arrive after the start are not
 * captured.
 *
 * <p>Sounds: at the start everyone nearby hears the user shout (one of King Crimson's summon voices); the
 * user also hears a long effect under it, which ends as the time runs out. Nobody else notices anything
 * until it ends: then Stand users near the user, and captured Stand users, see the pink sweep across their
 * screen ({@link TimeEraseFlashPayload}) and hear the ending effect. The user hears that ending effect only
 * if they end it early: then their long effect stops and the ending effect plays instead.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class TimeErase {
    public static final AbilitySlot SLOT = AbilitySlot.S_TIER;
    public static final ResourceLocation SPEED_ID = CraftingRequiem.id("time_erase_speed");
    public static final ResourceLocation JUMP_ID = CraftingRequiem.id("time_erase_jump");
    /** Mobs hunting the user this far beyond the radius forget them too. */
    private static final double FORGET_MARGIN = 16.0;
    /** Projectiles fired this far beyond the radius during Time Erase vanish too. */
    private static final double PROJECTILE_MARGIN = 16.0;

    /** On/off for {@link StandAbility}: pressing V again ends it. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return TimeErase.isActive(player);
        }

        @Override
        public void stop(ServerPlayer player) {
            end(player);
        }
    };

    /** Captured: where an entity will be snapped back to. */
    record Captured(UUID uuid, int entityId, Vec3 pos, float yRot, float xRot, float headRot) {}

    static final class Session {
        final ResourceKey<Level> dimension;
        final long startTick;
        final long endTick;
        final Vec3 center;
        final double radius;
        final List<Captured> captured;
        /** The long effect the user hears (stopped if they end it early). */
        final SoundEvent userSound;
        /** Projectiles that appeared during it, removed when it ends. */
        final Set<UUID> projectiles = new HashSet<>();

        Session(ResourceKey<Level> dimension, long startTick, long endTick, Vec3 center, double radius, List<Captured> captured,
                SoundEvent userSound) {
            this.dimension = dimension;
            this.userSound = userSound;
            this.startTick = startTick;
            this.endTick = endTick;
            this.center = center;
            this.radius = radius;
            this.captured = captured;
        }
    }

    /** Active Time Erases by user. Server thread only. */
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private TimeErase() {}

    /** The ability's action: starts Time Erase (turning it off is {@link #TOGGLE}'s job). */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        start(player);
        stand.playAbility(ANIMATION, false);
        return true;
    }

    /** King Crimson's move for it: arms thrown out wide, where it floats (only its user sees it: it is erased too). */
    public static final String ANIMATION = "time_erase";

    public static boolean isActive(ServerPlayer player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    /** The UUIDs of the mobs and players the player's active Time Erase captured (empty if none). */
    public static List<UUID> captured(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session == null ? List.of() : session.captured.stream().map(Captured::uuid).toList();
    }

    /** Game time at which the player's active Time Erase runs out, or -1. */
    public static long endsAt(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session == null ? -1 : session.endTick;
    }

    // ------------------------------------------------------------------ start and end

    private static void start(ServerPlayer player) {
        StandSounds.playVoice(player, ModSounds.KING_CRIMSON_SUMMON_VOICE); // "King Crimson!", heard by everyone
        // the long effect, for the user only: it ends as the time runs out (ending early swaps it for the ending effect)
        SoundEvent userSound = ModSounds.KING_CRIMSON_TIME_ERASE_USER_EFFECT.next(player.getRandom());
        StandSounds.playTo(player, userSound);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        double radius = ModCommonConfig.TIME_ERASE_RADIUS.get();
        int duration = ModCommonConfig.TIME_ERASE_DURATION.get();

        List<Captured> captured = new ArrayList<>();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                entity -> isCapturable(player, entity, radius))) {
            if (captured.size() == TimeEraseViewPayload.MAX_GHOSTS) {
                break;
            }
            captured.add(new Captured(entity.getUUID(), entity.getId(), entity.position(),
                    entity.getYRot(), entity.getXRot(), entity.getYHeadRot()));
        }
        Session session = new Session(level.dimension(), now, now + duration, player.position(), radius, List.copyOf(captured),
                userSound);
        SESSIONS.put(player.getUUID(), session);
        ErasedPlayers.setOnServer(player.getUUID(), true);

        addModifiers(player);
        player.setInvisible(true); // no shadow on anyone's screen
        player.resetFallDistance();
        forgetUser(player, radius + FORGET_MARGIN);

        sendToAll(player.getServer(), new TimeEraseStatePayload(player.getUUID(), true));
        send(player, new TimeEraseViewPayload(true, duration, captured.stream()
                .map(c -> new TimeEraseViewPayload.Ghost(c.entityId(), c.pos().x, c.pos().y, c.pos().z, c.yRot(), c.xRot(), c.headRot()))
                .toList()));
    }

    private static boolean isCapturable(ServerPlayer user, LivingEntity entity, double radius) {
        if (entity == user || !entity.isAlive() || entity.distanceToSqr(user) > radius * radius || ErasedPlayers.isErased(entity)) {
            return false;
        }
        return entity instanceof Mob || entity instanceof Player other && !other.isSpectator();
    }

    /** Ends the player's Time Erase, if it is on: everything captured snaps back and the cooldown starts. */
    public static void end(ServerPlayer player) {
        Session session = SESSIONS.remove(player.getUUID());
        if (session == null) {
            return;
        }
        boolean early = player.serverLevel().getGameTime() < session.endTick; // V again, an attack, G, death, ...
        ErasedPlayers.setOnServer(player.getUUID(), false);
        removeModifiers(player);
        player.setInvisible(player.hasEffect(MobEffects.INVISIBILITY));
        player.resetFallDistance();
        snapBack(player.getServer(), session);

        sendToAll(player.getServer(), new TimeEraseStatePayload(player.getUUID(), false));
        send(player, TimeEraseViewPayload.ended());
        flashEnding(player, session, early);
        StandAbilities.startCooldown(player, SLOT);
    }

    private static void snapBack(MinecraftServer server, Session session) {
        ServerLevel level = server.getLevel(session.dimension);
        if (level == null) {
            return;
        }
        for (Captured captured : session.captured) {
            Entity entity = find(level, captured);
            if (entity == null || !entity.isAlive() || entity.isPassenger()) {
                continue; // dead, gone to another dimension, or carried (its vehicle moves it)
            }
            Vec3 pos = captured.pos();
            if (entity instanceof ServerPlayer player) {
                player.teleportTo(level, pos.x, pos.y, pos.z, captured.yRot(), captured.xRot());
            } else {
                entity.teleportTo(pos.x, pos.y, pos.z);
                entity.setYRot(captured.yRot());
                entity.setXRot(captured.xRot());
                entity.setYHeadRot(captured.headRot());
                if (entity instanceof LivingEntity living) {
                    living.setYBodyRot(captured.yRot());
                }
                if (entity instanceof Mob mob) {
                    mob.getNavigation().stop();
                }
            }
            entity.setDeltaMovement(Vec3.ZERO);
            entity.resetFallDistance();
        }
        for (UUID id : session.projectiles) {
            Entity projectile = level.getEntity(id);
            if (projectile != null) {
                giveBack(projectile);
                projectile.discard();
            }
        }
    }

    /**
     * The captured entity, if it is still the one that was captured: a player who died and respawned (or left and
     * came back) since has the same UUID but is a new entity, and isn't pulled back to where the old one was.
     */
    @Nullable
    private static Entity find(ServerLevel level, Captured captured) {
        Entity entity = level.getEntity(captured.uuid());
        return entity instanceof Player && entity.getId() != captured.entityId() ? null : entity;
    }

    /**
     * A vanishing arrow or trident that could have been picked up goes back to whoever fired it (or, with them
     * gone, drops where it is): it was never fired, and a trident mustn't be lost.
     */
    private static void giveBack(Entity projectile) {
        if (!(projectile instanceof AbstractArrow arrow) || arrow.pickup != AbstractArrow.Pickup.ALLOWED) {
            return;
        }
        ItemStack item = arrow.getPickupItemStackOrigin().copy();
        if (item.isEmpty()) {
            return;
        }
        if (arrow.getOwner() instanceof Player owner && owner.isAlive() && !owner.isRemoved()) {
            if (!owner.getInventory().add(item)) {
                owner.drop(item, false);
            }
        } else {
            arrow.spawnAtLocation(item);
        }
    }

    // ------------------------------------------------------------------ the user's speed and jump

    private static void addModifiers(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ID);
            speed.addTransientModifier(new AttributeModifier(SPEED_ID, ModCommonConfig.TIME_ERASE_SPEED_BONUS.get(),
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(JUMP_ID);
            double gravity = player.getAttributeValue(Attributes.GRAVITY);
            double strength = jump.getValue();
            double higher = strengthForHeight(jumpHeight(strength, gravity) + ModCommonConfig.TIME_ERASE_JUMP_BONUS.get(), gravity);
            jump.addTransientModifier(new AttributeModifier(JUMP_ID, higher - strength, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void removeModifiers(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ID);
        }
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(JUMP_ID);
        }
    }

    /** How many blocks high a jump of this strength goes (Minecraft's jump: drag 0.98 every tick). */
    public static double jumpHeight(double strength, double gravity) {
        double y = 0;
        double best = 0;
        double velocity = strength;
        for (int tick = 0; tick < 200 && velocity > 0; tick++) {
            y += velocity;
            best = Math.max(best, y);
            velocity = (velocity - gravity) * 0.98;
        }
        return best;
    }

    /** The jump strength that jumps {@code height} blocks high. */
    public static double strengthForHeight(double height, double gravity) {
        double low = 0;
        double high = 4;
        for (int step = 0; step < 50; step++) {
            double middle = (low + high) / 2;
            if (jumpHeight(middle, gravity) < height) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return (low + high) / 2;
    }

    // ------------------------------------------------------------------ who knows about it

    /** Mobs hunting the user lose them (they can't find them again while it lasts: see the events below). */
    private static void forgetUser(ServerPlayer player, double range) {
        for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range))) {
            if (mob.getTarget() == player) {
                mob.setTarget(null);
            }
            if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                    && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player) {
                mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            }
        }
    }

    /**
     * The ending flash: for Stand users within the radius of the user, and captured Stand users (snapped back).
     * The user gets their own sweep (the view payload). Their long effect ends with the time; if they ended it
     * {@code early}, it stops and they hear the ending effect instead.
     */
    private static void flashEnding(ServerPlayer player, Session session, boolean early) {
        Set<ServerPlayer> users = new LinkedHashSet<>();
        ServerLevel level = player.getServer().getLevel(session.dimension);
        if (level != null) {
            // around the user, or where it started if they have left that dimension (a portal, leaving the End)
            Vec3 at = player.level() == level ? player.position() : session.center;
            users.addAll(StandSounds.standUsersInRange(level, at, session.radius));
            for (Captured captured : session.captured) {
                if (find(level, captured) instanceof ServerPlayer user && StandManager.getStand(user).isPresent()) {
                    users.add(user);
                }
            }
        }
        users.remove(player); // the user has their own ending (the view payload)
        SoundEvent sound = ModSounds.KING_CRIMSON_TIME_ERASE_END_EFFECT.next(player.getRandom()); // the same take for all
        for (ServerPlayer user : users) {
            send(user, TimeEraseFlashPayload.INSTANCE);
            StandSounds.playTo(user, sound);
        }
        if (early && !player.hasDisconnected()) {
            StandSounds.stopFor(player, session.userSound);
            StandSounds.playTo(player, sound);
        }
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /** Every client must know who is erased (they stop drawing them), wherever they are. */
    private static void sendToAll(@Nullable MinecraftServer server, CustomPacketPayload payload) {
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                send(player, payload);
            }
        }
    }

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(SESSIONS.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
            Session session = SESSIONS.get(id);
            if (player == null) { // gone without a logout event: still put everything back
                SESSIONS.remove(id);
                ErasedPlayers.setOnServer(id, false);
                snapBack(event.getServer(), session);
                sendToAll(event.getServer(), new TimeEraseStatePayload(id, false));
                continue;
            }
            long now = player.serverLevel().getGameTime();
            if (now >= session.endTick) {
                end(player);
                continue;
            }
            player.setInvisible(true); // an effect running out would turn it back off
            player.resetFallDistance(); // no fall damage, and no landing dust that would give them away
        }
    }

    @SubscribeEvent
    static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer joined) {
            for (UUID id : SESSIONS.keySet()) {
                send(joined, new TimeEraseStatePayload(id, true));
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
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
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

    /** Leaving the End through its exit portal is a respawn, not a dimension change. */
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player);
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        for (UUID id : List.copyOf(SESSIONS.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
            if (player != null) {
                end(player);
            }
        }
        SESSIONS.clear();
        ErasedPlayers.clearOnServer();
    }

    /** Nothing hurts an erased player (except what goes through invulnerability: the void, /kill). */
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (ErasedPlayers.isErased(event.getEntity()) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    /** Projectiles fly straight through an erased player. */
    @SubscribeEvent
    static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && ErasedPlayers.isErased(hit.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Explosions don't touch an erased player (no damage, no knockback). */
    @SubscribeEvent
    static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedEntities().removeIf(ErasedPlayers::isErased);
    }

    /** Mobs can't pick an erased player as a target... */
    @SubscribeEvent
    static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target != null && ErasedPlayers.isErased(target)) {
            event.setCanceled(true);
        }
    }

    /** ...or even notice them. */
    @SubscribeEvent
    static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (ErasedPlayers.isErased(event.getEntity())) {
            event.modifyVisibility(0);
        }
    }

    /** The user attacking ends it first; the attack goes through if the target is still in reach after the snap back. */
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isActive(player)) {
            return;
        }
        end(player);
        Entity target = event.getTarget();
        if (!target.isAlive() || !player.canInteractWithEntity(target, 1.0)) {
            event.setCanceled(true);
        }
    }

    // An erased player can't change anything (checked on both sides, so the client doesn't predict it either)

    @SubscribeEvent
    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        cancelIfErased(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        cancelIfErased(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        cancelIfErased(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        cancelIfErased(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        cancelIfErased(event.getEntity(), event);
    }

    @SubscribeEvent
    static void onBreakBlock(BlockEvent.BreakEvent event) {
        cancelIfErased(event.getPlayer(), event);
    }

    @SubscribeEvent
    static void onPlaceBlock(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() != null) {
            cancelIfErased(event.getEntity(), event);
        }
    }

    @SubscribeEvent
    static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (ErasedPlayers.isErased(event.getPlayer())) {
            event.setCanPickup(TriState.FALSE);
        }
    }

    private static void cancelIfErased(Entity entity, ICancellableEvent event) {
        if (ErasedPlayers.isErased(entity)) {
            event.setCanceled(true);
        }
    }

    /** Projectiles fired near a Time Erase while it lasts vanish when it ends. */
    @SubscribeEvent
    static void onEntityJoin(EntityJoinLevelEvent event) {
        if (SESSIONS.isEmpty() || event.loadedFromDisk() || !(event.getEntity() instanceof Projectile projectile)
                || event.getLevel().isClientSide()) {
            return;
        }
        for (Session session : SESSIONS.values()) {
            double range = session.radius + PROJECTILE_MARGIN;
            if (session.dimension == event.getLevel().dimension() && projectile.position().distanceToSqr(session.center) <= range * range) {
                session.projectiles.add(projectile.getUUID());
            }
        }
    }
}
