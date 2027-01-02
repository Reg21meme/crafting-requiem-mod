package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.CraftingRequiem;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

/**
 * During Accelerated World (C) and Universe Reset (V) Made in Heaven's user runs over water (the user's ask): a water
 * block's surface holds them like ground ({@code mixin/LiquidBlockMixin}, on {@code LiquidBlock.getCollisionShape}, the
 * way a strider stands on lava), at the water's own height, so they are never in it and keep their full speed.
 * Crouching lets them sink in (like scaffolding), and only a surface below their feet holds them, so someone swimming
 * stays in the water (client {@code WaterRunningClient} lets them jump back up onto it). Landing on it breaks a fall,
 * as water does.
 *
 * <p>A player's own client moves them, so both sides must agree: the server asks C and V; the client is told through
 * their Stand's speed trail, which the server sets while C or V is on ({@code AcceleratedTime}), and sets
 * {@link #setLocalPlayerRuns} every tick.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class WaterRunning {
    /** A surface's collision shape by its height in ninths of a block (a source is 8/9; 9 with water above). */
    private static final VoxelShape[] SURFACES = new VoxelShape[10];
    /** Whether this client's own player runs over water now (client side; set each tick by WaterRunningClient). */
    private static volatile boolean localPlayerRuns;

    static {
        for (int ninths = 1; ninths <= 9; ninths++) {
            SURFACES[ninths] = Shapes.box(0, 0, 0, 1, ninths / 9.0, 1);
        }
    }

    private WaterRunning() {}

    /** Whether water holds this player up now: their C or V is on. */
    public static boolean runsOnWater(Player player) {
        if (player.level().isClientSide) {
            return player.isLocalPlayer() && localPlayerRuns;
        }
        return player instanceof ServerPlayer user && !user.isSpectator()
                && (AcceleratedWorld.isActive(user) || UniverseReset.isActive(user));
    }

    public static void setLocalPlayerRuns(boolean runs) {
        localPlayerRuns = runs;
    }

    /**
     * The collision shape a water block has for whoever the context is about, or null to leave it to vanilla (none): its
     * surface, for someone who runs on water, isn't crouching and has their feet above it.
     */
    @Nullable
    public static VoxelShape surface(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        FluidState fluid = state.getFluidState();
        if (!fluid.is(FluidTags.WATER) || context.isDescending()
                || !(context instanceof EntityCollisionContext entityContext)
                || !(entityContext.getEntity() instanceof Player player) || !runsOnWater(player)
                || level.getFluidState(pos.above()).is(FluidTags.WATER)) { // only the top block: once in, they swim
            return null;
        }
        VoxelShape shape = SURFACES[Mth.clamp(Math.round(fluid.getHeight(level, pos) * 9), 1, 9)];
        return context.isAbove(shape, pos, true) ? shape : null;
    }

    /** Whether this entity's feet are on a water surface (on it or just over it, not in it). */
    public static boolean onWater(Entity entity) {
        BlockPos pos = BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ());
        FluidState fluid = entity.level().getFluidState(pos);
        if (!fluid.is(FluidTags.WATER)) {
            return false;
        }
        double surface = pos.getY() + fluid.getHeight(entity.level(), pos);
        return entity.getY() >= surface - 0.05 && entity.getY() < surface + 0.3;
    }

    /** Water breaks a fall onto it, as it would anyone falling in. */
    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && runsOnWater(player) && onWater(player)) {
            event.setCanceled(true);
        }
    }
}
