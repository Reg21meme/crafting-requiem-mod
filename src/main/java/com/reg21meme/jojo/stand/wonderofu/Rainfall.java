package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.RainfallPayload;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Wonder of U's Rainfall (C): for {@code rainfallDurationTicks} it rains within {@code rainfallRadius} of its user,
 * moving with them, and only there: the real weather never changes. It rains there for everything, not only for the
 * eye: {@code mixin.LevelMixin} makes {@code Level.isRainingAt} answer {@link #rainingAt} inside the circle, so whatever
 * real rain does to living things it does (fires go out, endermen and snow golems get hurt, zombies don't burn in the
 * sun, Riptide works, fish bite faster, Calamity's rain bad luck fits), while blocks, which only react when the level
 * itself rains ({@code isRaining}), never change. In deserts it rains too; where it is cold enough it snows, which like
 * vanilla's snow isn't rain. Meanwhile its user's chasers' misfortune meters fill {@code rainfallMeterRate} times as
 * fast, and bad luck that strikes a chaser under the open sky within it is always the bullet raindrops
 * ({@link #rainsOn}, read by {@link Calamity}).
 *
 * <p>A toggle that blocks nothing (attacks don't end it); C again ends it early. G (or the Stand given or cleared), death,
 * a dimension change or a respawn end it too, and the cooldown starts when it ends; logout drops it. Free to start (no
 * chaser needed), but not where there's no weather (the Nether, the End).
 *
 * <p>The players near it are told ({@link RainfallPayload}, client {@code RainfallClient}): their client draws the rain
 * (and snow) in the circle only, darkens their sky as they come near and plays the rain's sound, and answers
 * {@code isRainingAt} the same way for itself ({@link #clientRain}), so Riptide agrees.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Rainfall {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_3;
    /** Players this much further off than the rain's edge are told about it (so their sky darkens as they come). */
    static final double TELL_MARGIN = 48;
    /** ...and told it's gone for them once this much further off (a little more, so walking along the line doesn't flicker). */
    static final double FORGET_MARGIN = 64;

    /** The users it rains round, by UUID. Server thread only. */
    private static final Map<UUID, Session> ACTIVE = new LinkedHashMap<>();
    /** A copy of {@link #ACTIVE}'s sessions for {@link #rainingAt}, which anything may call. */
    private static volatile List<Session> raining = List.of();

    /**
     * The client's own answer to {@code isRainingAt} for its level (null: as vanilla answers), set by
     * {@code RainfallClient} on the client. Nothing on a dedicated server.
     */
    public static volatile BiFunction<Level, BlockPos, Boolean> clientRain = (level, pos) -> null;

    private static final class Session {
        final ServerPlayer user;
        final long endsAt;
        /** The radius as it started (a setting changed meanwhile doesn't move the edge under everyone). */
        final double radius;
        /** The players told it rains. */
        final Set<UUID> told = new HashSet<>();

        Session(ServerPlayer user, long endsAt, double radius) {
            this.user = user;
            this.endsAt = endsAt;
            this.radius = radius;
        }

        boolean covers(Level level, double x, double z) {
            if (user.level() != level) {
                return false;
            }
            double dx = x - user.getX();
            double dz = z - user.getZ();
            return dx * dx + dz * dz <= radius * radius;
        }
    }

    /** On until it runs out; C again ends it; blocks nothing and attacks don't end it. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return Rainfall.isActive(player);
        }

        @Override
        public void stop(ServerPlayer player) {
            end(player);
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

    private Rainfall() {}

    /** The ability's action: it starts raining round the user, unless there's no weather where they are. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        if (!canRainIn(player.level())) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.rainfall.no_weather"), true);
            return false;
        }
        ACTIVE.put(player.getUUID(), new Session(player, player.level().getGameTime()
                + ModCommonConfig.RAINFALL_DURATION.get(), ModCommonConfig.RAINFALL_RADIUS.get()));
        raining = List.copyOf(ACTIVE.values());
        tellNear(ACTIVE.get(player.getUUID())); // at once, not on the next tick
        StandSounds.playVoice(player, ModSounds.WONDER_OF_U_RAINFALL_VOICE); // the user's line
        return true;
    }

    /** Whether it can rain in {@code level} at all: not in the Nether or the End, whose skies have no weather. */
    public static boolean canRainIn(Level level) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
    }

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** How many times as fast the user's chasers' meters fill now. */
    public static double meterRate(ServerPlayer user) {
        return isActive(user) ? ModCommonConfig.RAINFALL_METER_RATE.get() : 1.0;
    }

    /** Whether the user's Rainfall rains on {@code entity}: within it and under the open sky (in snow too). */
    public static boolean rainsOn(ServerPlayer user, Entity entity) {
        Session session = ACTIVE.get(user.getUUID());
        return session != null && session.covers(entity.level(), entity.getX(), entity.getZ())
                && openSky(entity.level(), BlockPos.containing(entity.getX(), entity.getBoundingBox().maxY, entity.getZ()));
    }

    /**
     * The server's answer to {@code level.isRainingAt(pos)} where a Rainfall covers it (see {@link #rainsAt}); null where
     * none does, so vanilla answers from the real weather.
     */
    @Nullable
    public static Boolean rainingAt(Level level, BlockPos pos) {
        List<Session> sessions = raining;
        if (sessions.isEmpty()) {
            return null;
        }
        for (Session session : sessions) {
            if (session.covers(level, pos.getX() + 0.5, pos.getZ() + 0.5)) {
                return rainsAt(level, pos);
            }
        }
        return null;
    }

    /**
     * Whether it rains at {@code pos} inside a Rainfall: vanilla's test with the level raining and every biome wet, so
     * under the open sky, unless it's cold enough there to snow (snow isn't rain, as in vanilla).
     */
    public static boolean rainsAt(Level level, BlockPos pos) {
        return openSky(level, pos) && !level.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    /** Nothing over {@code pos} but sky: vanilla's test for rain reaching a spot. */
    public static boolean openSky(Level level, BlockPos pos) {
        return level.canSeeSky(pos) && level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).getY() <= pos.getY();
    }

    /** Ends it for the user (it ran out, C, G, death, ...) and starts the cooldown. */
    private static void end(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session != null) {
            raining = List.copyOf(ACTIVE.values());
            forgetAll(player.server, session);
            StandAbilities.startCooldown(player, SLOT);
        }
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
            if (player == null || player != session.user) { // left (logout drops it without a cooldown)
                ACTIVE.remove(id);
                raining = List.copyOf(ACTIVE.values());
                forgetAll(server, session);
            } else if (player.level().getGameTime() >= session.endsAt) {
                end(player);
            } else {
                tellNear(session);
            }
        }
    }

    /** Tells the players who came near that it rains there, and those who went off that it doesn't for them. */
    private static void tellNear(Session session) {
        ServerPlayer user = session.user;
        int left = (int) Math.max(1, session.endsAt - user.level().getGameTime());
        double tell = session.radius + TELL_MARGIN;
        double forget = session.radius + FORGET_MARGIN;
        for (ServerPlayer player : user.serverLevel().players()) {
            double dx = player.getX() - user.getX();
            double dz = player.getZ() - user.getZ();
            double distanceSqr = dx * dx + dz * dz;
            if (!session.told.contains(player.getUUID()) && distanceSqr <= tell * tell) {
                session.told.add(player.getUUID());
                send(player, new RainfallPayload(user.getId(), (float) session.radius, left));
            }
        }
        for (UUID id : List.copyOf(session.told)) {
            ServerPlayer player = user.server.getPlayerList().getPlayer(id);
            if (player == null) {
                session.told.remove(id);
            } else if (player.level() != user.level() || player.distanceToSqr(user.getX(), player.getY(), user.getZ()) > forget * forget) {
                session.told.remove(id);
                send(player, RainfallPayload.over(user.getId()));
            }
        }
    }

    private static void forgetAll(MinecraftServer server, Session session) {
        for (UUID id : session.told) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                send(player, RainfallPayload.over(session.user.getId()));
            }
        }
        session.told.clear();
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
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player);
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        Session session = ACTIVE.remove(event.getEntity().getUUID());
        if (session != null) {
            raining = List.copyOf(ACTIVE.values());
            forgetAll(event.getEntity().getServer(), session);
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
        raining = List.of();
    }
}
