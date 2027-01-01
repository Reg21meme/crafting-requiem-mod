package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.mixin.StemBlockAccessor;
import com.reg21meme.jojo.network.AcceleratedSkyPayload;
import com.reg21meme.jojo.network.RacingClockPayload;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandData;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Made in Heaven's Accelerated World (C): for {@code acceleratedWorldDurationTicks} time runs faster round its user.
 *
 * <ul>
 *   <li>The user moves at {@code acceleratedWorldSpeedBonus} (7.5x, the user's ask) instead of Accelerated Time's 2.5x, still jumping a
 *       block higher ({@link AcceleratedTime} reads {@link #isActive}).</li>
 *   <li>Their other abilities' cooldowns run {@code acceleratedWorldCooldownRate} (2x) faster.</li>
 *   <li>The user and the players within {@code acceleratedWorldRadius} (32) see the sun and moon race (a day every 2 s,
 *       {@code client/AcceleratedSkyClient}), the clouds rushing past with it (601x, the same as the drawn time; the
 *       user's ask); when it ends for them, their sky glides on to the real time, the clouds slowing with it. Its
 *       weather races too (the user's ask: it comes and goes): a copy of the real weather's timers run at the sky's
 *       speed ({@link RacingWeather}), so rain, snow and thunder come and go for them. Only what they see: the real
 *       time and weather never change.</li>
 *   <li>Within that radius, plants (tag {@code craftingrequiem:accelerated_growth}: crops, saplings, cane, ...) get
 *       extra random ticks so they grow {@code acceleratedWorldGrowthRate} (7.5x) faster, and furnaces, smokers and blast
 *       furnaces run {@code acceleratedWorldFurnaceRate} (7.5x) faster (extra ticks of their own).</li>
 *   <li>When it runs out, all that time has passed for the plants round the user (the user's ask: they all grow in the
 *       last moment, as if the acceleration did it): every crop ({@link #MATURES}: crops, nether wart, berries, cocoa)
 *       within the radius is fully grown, melon and pumpkin stems with their fruit, and every sapling becomes a tree
 *       (where a tree fits, as with bone meal). Not when it is ended early.</li>
 * </ul>
 * A toggle that doesn't block anything but Universe Reset (the user can strike, block and use Z/X meanwhile, the user's
 * kit at full speed; V waits until it ends, the user's ask); C again ends it. It also ends when its time runs out, on G, death, a dimension change, a respawn or logout.
 * The cooldown ({@code acceleratedWorldCooldownTicks}) starts when it ends.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class AcceleratedWorld {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_3;
    /** The plants it grows faster. */
    public static final TagKey<Block> GROWS_FASTER = TagKey.create(Registries.BLOCK, CraftingRequiem.id("accelerated_growth"));
    /** The crops it leaves fully grown when it runs out (saplings, {@code #minecraft:saplings}, become trees). */
    public static final TagKey<Block> MATURES = TagKey.create(Registries.BLOCK, CraftingRequiem.id("accelerated_maturing"));
    /** How many times a sapling is bone-mealed at the end, at most: a stage, then a tree (retried if one didn't fit). */
    private static final int SAPLING_TRIES = 8;

    /** The users with it on, by UUID. Server thread only. */
    private static final Map<UUID, Session> ACTIVE = new LinkedHashMap<>();
    /** Players whose sky races, and what they were told. Server thread only. */
    private static final Map<UUID, AcceleratedSkyPayload> SKY_VIEWERS = new HashMap<>();
    /** The share of an extra furnace tick carried to the next tick (rates that aren't whole). */
    private static double furnaceCarry;
    /** The share of an extra random tick per chunk section carried to the next tick. */
    private static double growthCarry;

    private static final class Session {
        final long endsAt;
        /** Its sky's own weather (a copy of the real one when it started, run at the sky's speed); null where there is none. */
        @Nullable
        final RacingWeather weather;
        /** The share of an extra cooldown tick carried to the next tick. */
        double cooldownCarry;

        Session(long endsAt, @Nullable RacingWeather weather) {
            this.endsAt = endsAt;
            this.weather = weather;
        }
    }

    /** On until it runs out; C again ends it; blocks nothing and attacks don't end it. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return AcceleratedWorld.isActive(player);
        }

        @Override
        public void stop(ServerPlayer player) {
            end(player);
        }

        @Override
        public boolean refuses(AbilitySlot slot) {
            return slot == UniverseReset.SLOT; // the two never run together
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

    private AcceleratedWorld() {}

    /** The ability's action: time speeds up round the user. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        RacingWeather weather = RacingWeather.hasWeather(player.serverLevel())
                ? RacingWeather.of(player.server.getWorldData().overworldData()) : null;
        int duration = ModCommonConfig.ACCELERATED_WORLD_DURATION.get();
        ACTIVE.put(player.getUUID(), new Session(player.level().getGameTime() + duration, weather));
        send(player, RacingClockPayload.starting(duration, false)); // the racing clock on the user's screen
        if (!StandSounds.isHeldOff(player)) { // not over Universe Reset's line at the reset
            StandSounds.playForEveryone(player, ModSounds.MADE_IN_HEAVEN_WORLD_START);
            StandSounds.playVoice(player, ModSounds.MADE_IN_HEAVEN_WORLD_VOICE); // the user's line, over it
        }
        return true;
    }

    /** Whether its sky's own weather rains (false while it isn't on, or where there is no weather). */
    public static boolean skyRains(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        return session != null && session.weather != null && session.weather.raining();
    }

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** Whether the server has this player's sky racing. */
    public static boolean seesRacingSky(ServerPlayer player) {
        return SKY_VIEWERS.containsKey(player.getUUID());
    }

    /** Ends it for the user (its time ran out, C, G, death, ...) and starts the cooldown. */
    private static void end(ServerPlayer player) {
        if (ACTIVE.remove(player.getUUID()) != null) {
            send(player, RacingClockPayload.OVER);
            StandAbilities.startCooldown(player, SLOT);
            if (player.isAlive() && !StandSounds.isHeldOff(player)) {
                StandSounds.playForEveryone(player, ModSounds.MADE_IN_HEAVEN_WORLD_END);
            }
        }
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        Map<ServerLevel, List<Vec3>> centres = new HashMap<>();
        for (UUID id : List.copyOf(ACTIVE.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                ACTIVE.remove(id); // left (logout drops it without a cooldown, like Epitaph)
                continue;
            }
            Session session = ACTIVE.get(id);
            if (player.level().getGameTime() >= session.endsAt) {
                matureAround(player.serverLevel(), player.position(), ModCommonConfig.ACCELERATED_WORLD_RADIUS.get());
                end(player);
                continue;
            }
            speedUpCooldowns(player, session);
            if (session.weather != null) {
                session.weather.advance(player.getRandom(), Math.round(ModCommonConfig.ACCELERATED_WORLD_SKY_SPEED.get()));
            }
            centres.computeIfAbsent(player.serverLevel(), level -> new ArrayList<>()).add(player.position());
        }
        if (!centres.isEmpty()) {
            double radius = ModCommonConfig.ACCELERATED_WORLD_RADIUS.get();
            growthCarry += ModCommonConfig.ACCELERATED_WORLD_GROWTH_RATE.get() - 1;
            int growthTicks = (int) growthCarry;
            growthCarry -= growthTicks;
            furnaceCarry += ModCommonConfig.ACCELERATED_WORLD_FURNACE_RATE.get() - 1;
            int furnaceTicks = (int) furnaceCarry;
            furnaceCarry -= furnaceTicks;
            centres.forEach((level, around) -> {
                int picks = growthTicks * level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
                if (picks > 0) {
                    growPlants(level, around, radius, picks);
                }
                if (furnaceTicks > 0) {
                    runFurnaces(level, around, radius, furnaceTicks);
                }
            });
        }
        updateSky(server);
    }

    /** The user's other abilities' cooldowns run {@code acceleratedWorldCooldownRate} times as fast. */
    private static void speedUpCooldowns(ServerPlayer player, Session session) {
        session.cooldownCarry += ModCommonConfig.ACCELERATED_WORLD_COOLDOWN_RATE.get() - 1;
        int extra = (int) session.cooldownCarry;
        session.cooldownCarry -= extra;
        if (extra <= 0) {
            return;
        }
        StandData data = StandManager.data(player);
        long now = player.level().getGameTime();
        for (AbilitySlot slot : AbilitySlot.values()) {
            long readyAt = data.cooldownReadyAt(slot);
            if (slot != SLOT && readyAt > now) {
                data.setCooldownReadyAt(slot, Math.max(now, readyAt - extra));
            }
        }
    }

    /**
     * Gives the plants ({@link #GROWS_FASTER}) within {@code radius} of any of {@code centres} extra random ticks: like
     * the game's own, {@code picks} random spots in every chunk section round them, each section once however many
     * centres it is near. Only loaded chunks the game ticks blocks in.
     */
    public static void growPlants(ServerLevel level, List<Vec3> centres, double radius, int picks) {
        Set<Long> done = new HashSet<>();
        int minSection = level.getMinSection();
        int maxSection = level.getMaxSection() - 1;
        for (Vec3 centre : centres) {
            int fromX = SectionPos.blockToSectionCoord(centre.x - radius);
            int toX = SectionPos.blockToSectionCoord(centre.x + radius);
            int fromY = Math.max(minSection, SectionPos.blockToSectionCoord(centre.y - radius));
            int toY = Math.min(maxSection, SectionPos.blockToSectionCoord(centre.y + radius));
            int fromZ = SectionPos.blockToSectionCoord(centre.z - radius);
            int toZ = SectionPos.blockToSectionCoord(centre.z + radius);
            for (int cx = fromX; cx <= toX; cx++) {
                for (int cz = fromZ; cz <= toZ; cz++) {
                    LevelChunk chunk = level.shouldTickBlocksAt(ChunkPos.asLong(cx, cz))
                            ? level.getChunkSource().getChunkNow(cx, cz) : null;
                    if (chunk == null) {
                        continue;
                    }
                    for (int sy = fromY; sy <= toY; sy++) {
                        if (!done.add(SectionPos.asLong(cx, sy, cz))) {
                            continue;
                        }
                        LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                        if (!section.isRandomlyTicking()) {
                            continue;
                        }
                        int x0 = SectionPos.sectionToBlockCoord(cx);
                        int y0 = SectionPos.sectionToBlockCoord(sy);
                        int z0 = SectionPos.sectionToBlockCoord(cz);
                        for (int i = 0; i < picks; i++) {
                            BlockPos pos = level.getBlockRandomPos(x0, y0, z0, 15);
                            BlockState state = section.getBlockState(pos.getX() - x0, pos.getY() - y0, pos.getZ() - z0);
                            if (state.is(GROWS_FASTER) && state.isRandomlyTicking() && near(pos, centres, radius)) {
                                state.randomTick(level, pos, level.getRandom());
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Accelerated World ran out: every crop ({@link #MATURES}) within {@code radius} of {@code centre} is fully grown
     * (stems with their fruit) and every sapling becomes a tree. Light, water and the like don't matter. Only loaded
     * chunks the game ticks blocks in.
     */
    public static void matureAround(ServerLevel level, Vec3 centre, double radius) {
        Predicate<BlockState> grows = state -> state.is(MATURES) || state.is(BlockTags.SAPLINGS);
        List<BlockPos> plants = new ArrayList<>();
        int fromY = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(centre.y - radius));
        int toY = Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(centre.y + radius));
        for (int cx = SectionPos.blockToSectionCoord(centre.x - radius); cx <= SectionPos.blockToSectionCoord(centre.x + radius); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(centre.z - radius); cz <= SectionPos.blockToSectionCoord(centre.z + radius); cz++) {
                LevelChunk chunk = level.shouldTickBlocksAt(ChunkPos.asLong(cx, cz)) ? level.getChunkSource().getChunkNow(cx, cz) : null;
                if (chunk == null) {
                    continue;
                }
                for (int sy = fromY; sy <= toY; sy++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(grows)) {
                        continue;
                    }
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (grows.test(section.getBlockState(x, y, z))) {
                                    BlockPos pos = new BlockPos(SectionPos.sectionToBlockCoord(cx) + x,
                                            SectionPos.sectionToBlockCoord(sy) + y, SectionPos.sectionToBlockCoord(cz) + z);
                                    if (centre.distanceToSqr(pos.getCenter()) <= radius * radius) {
                                        plants.add(pos);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        for (BlockPos pos : plants) { // found first: a tree changes the blocks round it
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.SAPLINGS)) {
                growTree(level, pos);
            } else if (state.is(MATURES)) {
                growCrop(level, pos, state);
            }
        }
    }

    /** Bone-meals a sapling until it is a tree (its second stage first), or it gives up (no room for one). */
    private static void growTree(ServerLevel level, BlockPos pos) {
        for (int i = 0; i < SAPLING_TRIES; i++) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(BlockTags.SAPLINGS) || !(state.getBlock() instanceof BonemealableBlock sapling)
                    || !sapling.isValidBonemealTarget(level, pos, state)) {
                return; // a tree now, or as grown as it gets (a hanging mangrove propagule)
            }
            sapling.performBonemeal(level, level.getRandom(), pos, state);
        }
    }

    /** A crop at its last stage (a torchflower crop becomes the flower, a stem grows its fruit). */
    private static void growCrop(ServerLevel level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return; // a pitcher crop's top half grows with its bottom half
        }
        if (block instanceof CropBlock crop) {
            if (!crop.isMaxAge(state)) {
                level.setBlock(pos, crop.getStateForAge(crop.getMaxAge()), Block.UPDATE_CLIENTS);
            }
            return;
        }
        if (block instanceof PitcherCropBlock pitcher) { // its own growth puts up its top half
            for (int i = 0; i < PitcherCropBlock.MAX_AGE && pitcher.isValidBonemealTarget(level, pos, state); i++) {
                pitcher.performBonemeal(level, level.getRandom(), pos, state);
                state = level.getBlockState(pos);
            }
            return;
        }
        IntegerProperty age = ageOf(state);
        if (age == null) {
            return;
        }
        int max = Collections.max(age.getPossibleValues());
        if (state.getValue(age) < max) {
            state = state.setValue(age, max);
            level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
        if (block instanceof StemBlock && block instanceof StemBlockAccessor stem) {
            growFruit(level, pos, stem);
        }
    }

    /** A grown stem's melon or pumpkin, on a side with room and soil under it (as the stem itself would). */
    private static void growFruit(ServerLevel level, BlockPos pos, StemBlockAccessor stem) {
        Registry<Block> blocks = level.registryAccess().registryOrThrow(Registries.BLOCK);
        Optional<Block> fruit = blocks.getOptional(stem.craftingrequiem$getFruit());
        Optional<Block> attached = blocks.getOptional(stem.craftingrequiem$getAttachedStem());
        if (fruit.isEmpty() || attached.isEmpty()) {
            return;
        }
        for (Direction side : Direction.Plane.HORIZONTAL.shuffledCopy(level.getRandom())) {
            BlockPos at = pos.relative(side);
            BlockState below = level.getBlockState(at.below());
            if (level.isEmptyBlock(at) && (below.getBlock() instanceof FarmBlock || below.is(BlockTags.DIRT))) {
                level.setBlockAndUpdate(at, fruit.get().defaultBlockState());
                level.setBlockAndUpdate(pos, attached.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side));
                return;
            }
        }
    }

    /** A plant's "age" property, if it has one. */
    @Nullable
    private static IntegerProperty ageOf(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntegerProperty integer && property.getName().equals("age")) {
                return integer;
            }
        }
        return null;
    }

    /** Gives the furnaces (smokers, blast furnaces) within {@code radius} of any of {@code centres} extra ticks. */
    public static void runFurnaces(ServerLevel level, List<Vec3> centres, double radius, int extraTicks) {
        Set<Long> done = new HashSet<>();
        List<AbstractFurnaceBlockEntity> furnaces = new ArrayList<>();
        for (Vec3 centre : centres) {
            for (int cx = SectionPos.blockToSectionCoord(centre.x - radius); cx <= SectionPos.blockToSectionCoord(centre.x + radius); cx++) {
                for (int cz = SectionPos.blockToSectionCoord(centre.z - radius); cz <= SectionPos.blockToSectionCoord(centre.z + radius); cz++) {
                    long chunkPos = ChunkPos.asLong(cx, cz);
                    LevelChunk chunk = done.add(chunkPos) && level.shouldTickBlocksAt(chunkPos)
                            ? level.getChunkSource().getChunkNow(cx, cz) : null;
                    if (chunk == null) {
                        continue;
                    }
                    for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                        if (blockEntity instanceof AbstractFurnaceBlockEntity furnace && !furnace.isRemoved()
                                && near(furnace.getBlockPos(), centres, radius)) {
                            furnaces.add(furnace);
                        }
                    }
                }
            }
        }
        for (AbstractFurnaceBlockEntity furnace : furnaces) { // a copy: a tick can change the chunk's block entities
            for (int i = 0; i < extraTicks && !furnace.isRemoved(); i++) {
                BlockPos pos = furnace.getBlockPos();
                AbstractFurnaceBlockEntity.serverTick(level, pos, level.getBlockState(pos), furnace);
            }
        }
    }

    private static boolean near(BlockPos pos, List<Vec3> centres, double radius) {
        Vec3 middle = pos.getCenter();
        for (Vec3 centre : centres) {
            if (centre.distanceToSqr(middle) <= radius * radius) {
                return true;
            }
        }
        return false;
    }

    /** Whom the racing sky is for: the user and the players within the radius of them, in their world. */
    public static Set<ServerPlayer> skyViewers(ServerPlayer user, double radius) {
        Set<ServerPlayer> viewers = new HashSet<>();
        viewers.add(user);
        for (ServerPlayer player : user.serverLevel().players()) {
            if (player.distanceToSqr(user) <= radius * radius) {
                viewers.add(player);
            }
        }
        return viewers;
    }

    /** Tells the players who came near an Accelerated World that their sky races, and those who left it that it stops. */
    private static void updateSky(MinecraftServer server) {
        if (ACTIVE.isEmpty() && SKY_VIEWERS.isEmpty()) {
            return;
        }
        float speed = ModCommonConfig.ACCELERATED_WORLD_SKY_SPEED.get().floatValue();
        Map<UUID, ServerPlayer> wanted = new HashMap<>();
        Map<UUID, AcceleratedSkyPayload> skies = new HashMap<>();
        if (speed > 0) {
            double radius = ModCommonConfig.ACCELERATED_WORLD_RADIUS.get();
            ACTIVE.forEach((id, session) -> {
                ServerPlayer user = server.getPlayerList().getPlayer(id);
                if (user != null) {
                    RacingWeather weather = session.weather;
                    AcceleratedSkyPayload racing = new AcceleratedSkyPayload(speed,
                            weather != null && weather.raining(), weather != null && weather.thundering(), session.endsAt);
                    for (ServerPlayer viewer : skyViewers(user, radius)) {
                        wanted.put(viewer.getUUID(), viewer);
                        skies.put(viewer.getUUID(), racing);
                    }
                }
            });
        }
        wanted.forEach((id, viewer) -> {
            AcceleratedSkyPayload racing = skies.get(id);
            if (!racing.equals(SKY_VIEWERS.put(id, racing))) {
                send(viewer, racing); // new to it, the settings changed, or its weather did
            }
        });
        for (UUID id : List.copyOf(SKY_VIEWERS.keySet())) {
            if (!wanted.containsKey(id)) {
                SKY_VIEWERS.remove(id);
                ServerPlayer viewer = server.getPlayerList().getPlayer(id);
                if (viewer != null) {
                    send(viewer, AcceleratedSkyPayload.OVER);
                }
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
        ACTIVE.remove(event.getEntity().getUUID());
        SKY_VIEWERS.remove(event.getEntity().getUUID());
    }
}
