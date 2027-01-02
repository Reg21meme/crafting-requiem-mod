package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.LiftedBlock;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandCombat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Wonder of U's Object Strike (X). The first press tears a block out of the world (the one its user looks at within
 * {@code objectStrikeReach}, or with none there one right beside them, never the one under their feet) and it floats
 * beside them ({@link LiftedBlock}). The second press flings it at the chaser they aim at (as Akefu Step picks one: under
 * the crosshair, else the nearest to it within a few degrees, within {@code objectStrikeRange}), curving a little after
 * them. At anyone who isn't chasing, or nobody, the throw is refused and the block keeps floating. Left unflung for
 * {@code objectStrikeHoldTicks} it drops.
 *
 * <p><b>Its damage comes from the block</b> (the user's equation): {@code base + perDoubling x log2(offset + the block's
 * TNT resistance)} half-hearts, 2 + 0.8 x log2(4 + resistance) hearts by default (a flower 3.6 hearts if it were a
 * whole block, stone 4.7, obsidian 10.2), the part after the base scaled by how much of a block it fills (a slab half,
 * a flower nothing: {@link #share}).
 *
 * <p>The hole stays, and the block drops what mining it would where it smashes. What it can't take: bedrock and other
 * unbreakable blocks, fluids and anything holding one, blocks that hold things (chests, furnaces, signs, ...: anything
 * with a block entity), doors, beds and other two-block things, fire and portals, and anything its user may not break
 * there (spawn protection, adventure mode, a claim that cancels the break). A toggle while it floats: it blocks nothing,
 * X again flings it, G (or the Stand given or cleared), death, a dimension change, a respawn or logout drop it. The
 * cooldown starts when it is flung, or when it drops unflung.
 *
 * <p>No Stand move yet.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class ObjectStrike {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_2;
    /** The whoosh as it is flung: one of the cane's swings, lower and heavier. */
    private static final float THROW_VOLUME = 1.0f;
    private static final float THROW_PITCH = 0.6f;

    /** The block each user has floating, and when it drops unflung (game time). Server thread only. */
    private static final Map<UUID, Held> HELD = new HashMap<>();

    private record Held(LiftedBlock block, long dropsAt) {}

    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return lifted(player) != null;
        }

        @Override
        public void stop(ServerPlayer player) {
            drop(player);
        }

        @Override
        public void stopWithKey(ServerPlayer player) {
            fling(player);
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

    private ObjectStrike() {}

    /** How far off the chaser it is flung at can be; also how far out the client reports what is under its crosshair. */
    public static double reach(Player player) {
        return ModCommonConfig.OBJECT_STRIKE_RANGE.get();
    }

    /**
     * The damage (half-hearts) a block with this TNT resistance does, filling {@code share} of a block: {@code base +
     * share x perDoubling x log2(offset + resistance)}.
     */
    public static float damage(double resistance, double share) {
        double bonus = ModCommonConfig.OBJECT_STRIKE_RESISTANCE_DAMAGE.get()
                * Math.log(ModCommonConfig.OBJECT_STRIKE_RESISTANCE_OFFSET.get() + Math.max(0, resistance)) / Math.log(2);
        return (float) (ModCommonConfig.OBJECT_STRIKE_BASE_DAMAGE.get() + Mth.clamp(share, 0, 1) * Math.max(0, bonus));
    }

    /** How much of a block {@code state} fills, by its collision shape (a full block 1, a slab 0.5, a flower 0). */
    public static double share(BlockState state, BlockGetter level, BlockPos pos) {
        double volume = 0;
        for (AABB box : state.getCollisionShape(level, pos).toAabbs()) {
            volume += box.getXsize() * box.getYsize() * box.getZsize();
        }
        return Mth.clamp(volume, 0, 1);
    }

    /** The damage {@code state} at {@code pos} would do flung. */
    @SuppressWarnings("deprecation") // the block's own TNT resistance, as vanilla's explosions read it
    public static float damage(BlockState state, BlockGetter level, BlockPos pos) {
        return damage(state.getBlock().getExplosionResistance(), share(state, level, pos));
    }

    /** The block the player has floating, if any. */
    @Nullable
    public static LiftedBlock lifted(Player player) {
        Held held = HELD.get(player.getUUID());
        return held != null && !held.block.isRemoved() && held.block.isFloating() ? held.block : null;
    }

    /** The ability's action: the first press, tearing a block out. False (no cooldown) if there is none it can take. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        ServerLevel level = player.serverLevel();
        BlockPos under = player.getOnPos();
        BlockPos pos;
        HitResult hit = player.pick(ModCommonConfig.OBJECT_STRIKE_REACH.get(), 1f, false);
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
                && !blockHit.getBlockPos().equals(under) && !blockHit.getBlockPos().equals(player.blockPosition().below())) {
            pos = blockHit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            if (!liftable(state, level, pos) || !mayLift(player, pos, state)) {
                player.displayClientMessage(Component.translatable("message.craftingrequiem.object_strike.cant_move",
                        state.getBlock().getName()), true);
                return false;
            }
        } else {
            pos = beside(player, under);
            if (pos == null) {
                player.displayClientMessage(Component.translatable("message.craftingrequiem.object_strike.nothing"), true);
                return false;
            }
        }
        BlockState state = level.getBlockState(pos);
        float damage = damage(state, level, pos);
        drop(player); // one at a time (with cooldowns off, a second tear lets the first drop)
        level.destroyBlock(pos, false, player); // its break sound and particles; the hole stays
        LiftedBlock block = LiftedBlock.lift(level, player, state, Vec3.atCenterOf(pos), damage);
        HELD.put(player.getUUID(), new Held(block, level.getGameTime() + ModCommonConfig.OBJECT_STRIKE_HOLD_TICKS.get()));
        return true;
    }

    /**
     * Whether Object Strike can take this block at all: not air, a fluid or anything holding one, unbreakable, holding
     * things (a block entity), half of a two-block thing, fire or a portal.
     */
    public static boolean liftable(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.isAir() && state.getFluidState().isEmpty() && !state.hasBlockEntity()
                && state.getDestroySpeed(level, pos) >= 0
                && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !state.hasProperty(BlockStateProperties.BED_PART)
                && !(state.getBlock() instanceof BaseFireBlock)
                && !state.is(Blocks.NETHER_PORTAL) && !state.is(Blocks.PISTON_HEAD);
    }

    /** Whether the player may break it there: not spawn protection or adventure mode, and no one cancels the break. */
    private static boolean mayLift(ServerPlayer player, BlockPos pos, BlockState state) {
        ServerLevel level = player.serverLevel();
        GameType mode = player.gameMode.getGameModeForPlayer();
        return player.mayInteract(level, pos) && !player.blockActionRestricted(level, pos, mode)
                && !CommonHooks.fireBlockBreak(level, mode, player, pos, state).isCanceled();
    }

    /**
     * A block right beside the player it can take (around their feet: at their feet's level, the ground's or their head's),
     * the one nearest where they face first, then one standing beside them before the ground's; never the one under their
     * feet. Null if none.
     */
    @Nullable
    private static BlockPos beside(ServerPlayer player, BlockPos under) {
        ServerLevel level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        Vec3 look = player.getViewVector(1f);
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1.0e-6) { // looking straight up or down
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            flat = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        }
        Vec3 facing = flat.normalize();
        List<BlockPos> candidates = new ArrayList<>();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos pos = feet.offset(dx, dy, dz);
                    if ((dx == 0 && dz == 0) || pos.equals(under)) {
                        continue; // not under them, not where they stand
                    }
                    if (liftable(level.getBlockState(pos), level, pos)) {
                        candidates.add(pos);
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(pos -> {
            Vec3 to = new Vec3(pos.getX() - feet.getX(), 0, pos.getZ() - feet.getZ()).normalize();
            int dy = pos.getY() - feet.getY();
            return -facing.dot(to) + (dy == 0 ? 0 : dy < 0 ? 0.05 : 0.1); // in front first, then beside them, the ground, overhead
        }));
        for (BlockPos pos : candidates) {
            if (mayLift(player, pos, level.getBlockState(pos))) {
                return pos;
            }
        }
        return null;
    }

    /** X again: flings the floating block at the chaser the player aims at; refused (it keeps floating) if there is none. */
    static void fling(ServerPlayer player) {
        LiftedBlock block = lifted(player);
        if (block == null) {
            return;
        }
        double range = reach(player);
        Entity aimed = StandCombat.strikeTarget(player, range);
        LivingEntity atCrosshair = aimed == null ? null : StandCombat.livingTarget(aimed);
        LivingEntity target = atCrosshair != null && Calamity.isChasing(player, atCrosshair) ? atCrosshair
                : AkefuStep.nearestChaser(player, range);
        if (target == null) {
            player.displayClientMessage(atCrosshair == null
                    ? Component.translatable("message.craftingrequiem.object_strike.no_chaser")
                    : Component.translatable("message.craftingrequiem.object_strike.not_chasing", atCrosshair.getDisplayName()), true);
            return;
        }
        HELD.remove(player.getUUID());
        block.fling(target, ModCommonConfig.OBJECT_STRIKE_SPEED.get());
        player.level().playSound(null, block.getX(), block.getY(), block.getZ(),
                ModSounds.WONDER_OF_U_CANE_SWING.next(player.getRandom()), SoundSource.PLAYERS, THROW_VOLUME, THROW_PITCH);
        StandAbilities.startCooldown(player, SLOT);
    }

    /** Lets the player's floating block drop, if they have one, and starts the cooldown. */
    public static void drop(ServerPlayer player) {
        Held held = HELD.remove(player.getUUID());
        if (held != null && !held.block.isRemoved() && held.block.isFloating()) {
            held.block.drop();
            StandAbilities.startCooldown(player, SLOT);
        }
    }

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (HELD.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (Map.Entry<UUID, Held> entry : List.copyOf(HELD.entrySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Held held = entry.getValue();
            if (player == null) {
                HELD.remove(entry.getKey());
                held.block.drop();
            } else if (held.block.isRemoved() || !held.block.isFloating()) { // it dropped on its own (its user went away)
                HELD.remove(entry.getKey());
                StandAbilities.startCooldown(player, SLOT);
            } else if (held.block.level().getGameTime() >= held.dropsAt) {
                drop(player);
            }
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            drop(player);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            drop(player);
        }
    }

    /** Leaving the End through its exit portal is a respawn, not a dimension change. */
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            drop(player);
        }
    }

    @SubscribeEvent
    static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            drop(player);
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        HELD.clear();
    }
}
