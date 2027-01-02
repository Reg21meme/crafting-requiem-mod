package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.FlowOfCalamityPayload;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Wonder of U's Flow of Calamity (V): for {@code flowOfCalamityDurationTicks}, bad luck comes to everyone who chases its
 * user, faster and faster, then each meets a {@link Disaster}.
 * <ul>
 *   <li><b>Its victims:</b> everyone chasing the user as V is pressed (as {@link Calamity} counts them) within
 *   {@code flowOfCalamityRadius}, and anyone who starts chasing them meanwhile: a player who looks at them or hits them,
 *   a mob that tries to make them its target. Never those who can't chase them at all ({@link Calamity#canChase}).
 *   Needs at least one chaser there, or it is refused ("No one is chasing you.") with no cooldown.</li>
 *   <li><b>Nothing can make the user its target</b> meanwhile: a mob that has them drops them, and one that tries is
 *   refused (and becomes a victim).</li>
 *   <li><b>The bad luck:</b> each victim's first a second in (a little apart, so they don't all go at once), then one
 *   every {@code flowOfCalamityStartTicks} at first down to every {@code flowOfCalamityEndTicks} by the end, the gap
 *   shrinking steadily, about 7 each by default. One that fits where they are, never the same twice in a row, as
 *   Calamity's passive picks ({@link Calamity#strike}), its meter standing still meanwhile. A victim further off than the
 *   radius is spared while they are.</li>
 *   <li><b>The end:</b> when its time runs out, or at once on V again, every victim still alive within the radius meets
 *   one big {@link Disaster}. G (or the Stand given or cleared), death, a dimension change or a respawn cancel it with
 *   none; logout drops it. The cooldown starts when it ends, either way.</li>
 * </ul>
 * A toggle that blocks nothing (attacks don't end it). Only its user sees it, besides the bad luck: their screen's
 * edges pulse a dark red ({@link FlowOfCalamityPayload}, client {@code FlowOfCalamityClient}) and their victims' dark
 * streams thicken (through {@link Calamity}'s chasers payload).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class FlowOfCalamity {
    public static final AbilitySlot SLOT = AbilitySlot.ULTIMATE;
    /** Ticks from V (or from becoming a victim) to the first bad luck... */
    static final int FIRST_TICKS = 20;
    /** ...give or take this many, so they don't all go at once. */
    static final int FIRST_SPREAD = 10;
    /** A victim's stream for its user: past a full meter (255), so it is drawn thicker. */
    static final int STREAM = 510;
    /**
     * The start effect's volume under the long start line (take 2, 3.7 s): the effect's hit, 1 to 2 s in, comes after
     * the short line but in the middle of the long one, so there it plays 9 dB down (the import script's
     * {@code EFFECT_UNDER} must match).
     */
    static final float EFFECT_UNDER_LONG_LINE = 0.35f;

    /** The users with it on, by UUID. Server thread only. */
    private static final Map<UUID, Session> ACTIVE = new LinkedHashMap<>();
    /** The disaster each victim last met, by UUID (tests and the tour). */
    private static final Map<UUID, Disaster> LAST_DISASTER = new HashMap<>();

    static final class Victim {
        /** Its own record of what it met (for "never the same twice in a row"); its meter isn't used. */
        final Calamity.Chase chase = new Calamity.Chase();
        long nextAt;
        /** The game times bad luck came to it. */
        final List<Long> strikes = new ArrayList<>();
    }

    private static final class Session {
        final long startedAt;
        final long endsAt;
        /** The settings as it started. */
        final double radius;
        final int startGap;
        final int endGap;
        final Map<UUID, Victim> victims = new LinkedHashMap<>();

        Session(long now) {
            startedAt = now;
            endsAt = now + ModCommonConfig.FLOW_OF_CALAMITY_DURATION.get();
            radius = ModCommonConfig.FLOW_OF_CALAMITY_RADIUS.get();
            startGap = ModCommonConfig.FLOW_OF_CALAMITY_START_TICKS.get();
            endGap = ModCommonConfig.FLOW_OF_CALAMITY_END_TICKS.get();
        }

        /** Ticks between bad lucks now: from the starting gap to the final one, steadily. */
        int gap(long now) {
            float progress = Mth.clamp((float) (now - startedAt) / Math.max(1, endsAt - startedAt), 0f, 1f);
            return Math.max(1, Math.round(Mth.lerp(progress, startGap, endGap)));
        }
    }

    /** V again brings the disasters at once; G and the rest cancel it with none. Blocks nothing; attacks don't end it. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return FlowOfCalamity.isActive(player);
        }

        @Override
        public void stop(ServerPlayer player) {
            end(player, false);
        }

        @Override
        public void stopWithKey(ServerPlayer player) {
            end(player, true);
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

    private FlowOfCalamity() {}

    /** The ability's action: bad luck starts coming to everyone chasing the user, unless no one is. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        long now = player.level().getGameTime();
        Session session = new Session(now);
        List<LivingEntity> chasers = chasersNear(player, session.radius);
        if (chasers.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.flow_of_calamity.no_chasers"), true);
            return false;
        }
        ACTIVE.put(player.getUUID(), session);
        for (LivingEntity chaser : chasers) {
            add(player, session, chaser);
        }
        dropAsTarget(player, session);
        send(player, new FlowOfCalamityPayload((int) (session.endsAt - now), false));
        SoundEvent line = StandSounds.playVoice(player, ModSounds.WONDER_OF_U_FLOW_VOICE); // the user's line
        float volume = line == ModSounds.WONDER_OF_U_FLOW_VOICE.take(1) ? EFFECT_UNDER_LONG_LINE : 1f;
        StandSounds.playStandSound(player, ModSounds.WONDER_OF_U_FLOW_START_EFFECT.next(player.getRandom()), volume, 1f);
        return true;
    }

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** Whether {@code entity} is a victim of {@code user}'s Flow of Calamity now. */
    public static boolean isVictim(Player user, Entity entity) {
        Session session = ACTIVE.get(user.getUUID());
        return session != null && session.victims.containsKey(entity.getUUID());
    }

    /** The victims of {@code user}'s Flow of Calamity, by UUID (a copy; empty while it isn't on). */
    public static Set<UUID> victims(Player user) {
        Session session = ACTIVE.get(user.getUUID());
        return session == null ? Set.of() : Set.copyOf(session.victims.keySet());
    }

    /** The game times bad luck came to {@code entity} from {@code user}'s Flow of Calamity (a copy; tests and the tour). */
    public static List<Long> strikes(Player user, Entity entity) {
        Session session = ACTIVE.get(user.getUUID());
        Victim victim = session == null ? null : session.victims.get(entity.getUUID());
        return victim == null ? List.of() : List.copyOf(victim.strikes);
    }

    /** The disaster {@code entity} last met (tests and the tour). */
    @Nullable
    public static Disaster lastDisaster(Entity entity) {
        return LAST_DISASTER.get(entity.getUUID());
    }

    /** Its victims' streams, drawn thicker for the user, over the chasers' (entity id to stream, for Calamity's payload). */
    static void addStreams(ServerPlayer user, Map<Integer, Integer> streams) {
        Session session = ACTIVE.get(user.getUUID());
        if (session == null) {
            return;
        }
        for (UUID id : session.victims.keySet()) {
            if (user.serverLevel().getEntity(id) instanceof LivingEntity victim && within(user, victim, session.radius)) {
                streams.put(victim.getId(), STREAM);
            }
        }
    }

    /** Everyone chasing the user, as Calamity counts them as of the last tick, within {@code radius}. */
    private static List<LivingEntity> chasersNear(ServerPlayer user, double radius) {
        List<LivingEntity> near = new ArrayList<>();
        for (UUID id : Calamity.chasers(user)) {
            if (user.serverLevel().getEntity(id) instanceof LivingEntity chaser && chaser.isAlive() && within(user, chaser, radius)) {
                near.add(chaser);
            }
        }
        return near;
    }

    private static boolean within(ServerPlayer user, Entity entity, double radius) {
        return entity.level() == user.level() && entity.distanceToSqr(user) <= radius * radius;
    }

    private static void add(ServerPlayer user, Session session, LivingEntity entity) {
        if (session.victims.containsKey(entity.getUUID()) || !Calamity.canChase(user, entity)) {
            return;
        }
        Victim victim = new Victim();
        victim.nextAt = user.level().getGameTime() + FIRST_TICKS + entity.getRandom().nextInt(FIRST_SPREAD + 1);
        session.victims.put(entity.getUUID(), victim);
    }

    /** Every mob round the user that has them as its target drops them (and, near enough, becomes a victim). */
    private static void dropAsTarget(ServerPlayer user, Session session) {
        for (Mob mob : user.serverLevel().getEntitiesOfClass(Mob.class, user.getBoundingBox().inflate(session.radius + 16))) {
            boolean after = mob.getTarget() == user;
            if (after) {
                mob.setTarget(null);
            }
            if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET) // getMemory throws if it has none
                    && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == user) {
                mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET); // mobs run by a brain (piglins, ...)
                after = true;
            }
            if (after && within(user, mob, session.radius)) {
                add(user, session, mob);
            }
        }
    }

    /** Ends it for the user: with a disaster for each victim ({@code disasters}) or none. The cooldown starts. */
    private static void end(ServerPlayer player, boolean disasters) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        if (disasters) {
            if (player.isAlive()) {
                StandSounds.playVoice(player, ModSounds.WONDER_OF_U_FLOW_END_VOICE); // the user's line, as they strike
                StandSounds.playStandSound(player, ModSounds.WONDER_OF_U_FLOW_END_EFFECT); // under it, for Stand users
            }
            for (UUID id : session.victims.keySet()) {
                if (player.serverLevel().getEntity(id) instanceof LivingEntity victim && victim.isAlive()
                        && within(player, victim, session.radius) && Calamity.canChase(player, victim)) {
                    Surroundings where = Surroundings.of(victim);
                    Disaster disaster = Disaster.pick(where, victim.getRandom());
                    disaster.strike(player, where);
                    LAST_DISASTER.put(id, disaster);
                }
            }
        }
        send(player, new FlowOfCalamityPayload(0, disasters));
        StandAbilities.startCooldown(player, SLOT);
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (UUID id : List.copyOf(ACTIVE.keySet())) {
            Session session = ACTIVE.get(id);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                ACTIVE.remove(id); // left: logout drops it without a cooldown
                continue;
            }
            long now = player.level().getGameTime();
            if (now >= session.endsAt) {
                end(player, true);
                continue;
            }
            for (LivingEntity chaser : chasersNear(player, session.radius)) { // those who started chasing meanwhile
                add(player, session, chaser);
            }
            dropAsTarget(player, session);
            strike(player, session, now);
        }
    }

    private static void strike(ServerPlayer user, Session session, long now) {
        ServerLevel level = user.serverLevel();
        int gap = session.gap(now);
        for (Map.Entry<UUID, Victim> entry : List.copyOf(session.victims.entrySet())) {
            Victim victim = entry.getValue();
            Entity entity = level.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || !Calamity.canChase(user, living)) {
                session.victims.remove(entry.getKey()); // dead, gone, in another world, or now a friend
                continue;
            }
            if (now < victim.nextAt || !within(user, living, session.radius)) {
                continue; // further off, they're spared while they are
            }
            victim.strikes.add(now);
            victim.nextAt = now + gap;
            Calamity.strike(user, living, victim.chase);
        }
    }

    /** Nothing can make the user its target meanwhile; whatever tries becomes a victim (near enough). */
    @SubscribeEvent
    static void onChangeTarget(LivingChangeTargetEvent event) {
        if (ACTIVE.isEmpty() || !(event.getNewAboutToBeSetTarget() instanceof ServerPlayer user)) {
            return;
        }
        Session session = ACTIVE.get(user.getUUID());
        if (session != null) {
            event.setCanceled(true);
            if (within(user, event.getEntity(), session.radius)) {
                add(user, session, event.getEntity());
            }
        }
    }

    /** Over connections that have the channel (GameTest mock players don't). */
    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player, false);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player, false);
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player, false);
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
        LAST_DISASTER.clear();
    }
}
