package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.CraftingRequiem;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/**
 * What is around a chaser when its bad luck comes (Wonder of U's {@link Calamity}): what is over their head, what they
 * stand on, the weather where they are, and the nearest of everything bad luck can use (water, lava, a fire, rails, a
 * door, glass, a cactus, an animal, a ledge, a slope). Looked at once per bad luck, so it can afford a few hundred
 * blocks. Server only.
 */
public final class Surroundings {
    /** Blocks that make a house: a flowerpot can fall off one. */
    public static final TagKey<net.minecraft.world.level.block.Block> BUILDING = blockTag("calamity_building");
    /** A cave's ceiling: dripstone and gravel come down from it. */
    public static final TagKey<net.minecraft.world.level.block.Block> CAVE_CEILING = blockTag("calamity_cave_ceiling");
    /** The Nether's ceiling: rock and glowstone come down from it. */
    public static final TagKey<net.minecraft.world.level.block.Block> NETHER_CEILING = blockTag("calamity_nether_ceiling");

    /** How far up a ceiling counts, in blocks over the head. */
    static final int CEILING_SCAN = 16;
    /** How far up (and to each side) a tree's leaves count for a branch. */
    static final int TREE_SCAN_UP = 12;
    static final int TREE_SCAN_SIDE = 2;
    /** How far away the blocks bad luck can use count (water, rails, ...), in blocks across. */
    static final int NEAR = 6;
    /** How far a ledge can be, how deep it must drop. */
    static final double LEDGE_REACH = 3.0;
    static final int LEDGE_DROP = 4;
    /** Bees within this many blocks turn on the chaser. */
    static final double BEE_RANGE = 16;
    /** Horses, llamas and goats within this many blocks kick. */
    static final double ANIMAL_RANGE = 5;
    /** Building blocks around and over the head that make a house. */
    static final int BUILDING_BLOCKS = 4;

    public final ServerLevel level;
    public final LivingEntity chaser;
    public final BlockPos feet;
    public final BlockPos head;
    /** The block they stand on (or would, in the air). */
    public final BlockState ground;
    /** The first block over their head that stops things (within {@link #CEILING_SCAN}), or null. */
    @Nullable public final BlockPos ceiling;
    public final BlockState ceilingState;
    /** Nothing at all over them (the sky). */
    public final boolean openSky;
    public final boolean raining;
    public final boolean thundering;
    /** In a biome cold enough to snow, where they are. */
    public final boolean snowy;
    /** The lowest leaves or log over or beside them with air under it, for a branch; or null. */
    @Nullable public final BlockPos treeAbove;
    /** Bees near enough to turn on them. */
    public final List<Bee> bees;
    /** A village, or a house over and around them. */
    public final boolean building;
    /** A spot just off a ledge next to them (a drop of {@link #LEDGE_DROP} or more), or null. */
    @Nullable public final Vec3 ledge;
    /** That ledge drops into the void (nothing at all below it). */
    public final boolean ledgeIsVoid;
    /** Which way is downhill, along stairs or a slope of 1-block steps, or null. */
    @Nullable public final Vec3 downhill;
    /** The nearest cactus or sweet berry bush they can stumble into, water they can trip into, lava, ... */
    @Nullable public final BlockPos prickly;
    @Nullable public final BlockPos water;
    @Nullable public final BlockPos lava;
    @Nullable public final BlockPos fire;
    @Nullable public final BlockPos rail;
    /** The lower half of the nearest door. */
    @Nullable public final BlockPos door;
    @Nullable public final BlockPos glass;
    /** The nearest horse, llama or goat that can kick them. */
    @Nullable public final LivingEntity animal;

    private Surroundings(LivingEntity chaser) {
        this.level = (ServerLevel) chaser.level();
        this.chaser = chaser;
        this.feet = chaser.blockPosition();
        this.head = BlockPos.containing(chaser.getEyePosition());
        this.ground = level.getBlockState(chaser.getBlockPosBelowThatAffectsMyMovement());

        BlockPos found = null;
        for (int up = 1; up <= CEILING_SCAN && found == null; up++) {
            BlockPos pos = head.above(up);
            if (blocks(pos)) {
                found = pos;
            }
        }
        this.ceiling = found;
        this.ceilingState = found == null ? Blocks.AIR.defaultBlockState() : level.getBlockState(found);
        this.openSky = level.getHeight(Heightmap.Types.MOTION_BLOCKING, feet.getX(), feet.getZ()) <= head.getY();
        this.raining = level.isRainingAt(head.above());
        this.thundering = raining && level.isThundering();
        this.snowy = level.getBiome(feet).value().coldEnoughToSnow(feet);
        this.treeAbove = findTree();
        this.bees = level.getEntitiesOfClass(Bee.class, chaser.getBoundingBox().inflate(BEE_RANGE),
                bee -> bee.isAlive() && !bee.hasStung() && bee != chaser);
        this.building = level.isVillage(feet) || countBuilding() >= BUILDING_BLOCKS;

        Vec3 edge = null;
        boolean intoVoid = false;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8;
            Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            for (double d = 0.75; d <= LEDGE_REACH; d += 0.5) {
                Vec3 at = chaser.position().add(dir.scale(d));
                BlockPos column = BlockPos.containing(at.x, feet.getY(), at.z);
                if (blocks(column) || blocks(column.above())) {
                    break; // a wall that way
                }
                int drop = dropBelow(column);
                if (drop >= LEDGE_DROP) {
                    if (d < best) {
                        best = d;
                        edge = Vec3.atBottomCenterOf(column).add(dir.scale(0.6));
                        intoVoid = drop == Integer.MAX_VALUE;
                    }
                    break;
                }
                if (drop > 1) {
                    break; // a step down, not a ledge: the way on isn't level
                }
            }
        }
        this.ledge = edge;
        this.ledgeIsVoid = intoVoid;
        this.downhill = findDownhill();

        BlockPos prickly = null, water = null, lava = null, fire = null, rail = null, door = null, glass = null;
        double dPrickly = Double.MAX_VALUE, dWater = Double.MAX_VALUE, dLava = Double.MAX_VALUE, dFire = Double.MAX_VALUE,
                dRail = Double.MAX_VALUE, dDoor = Double.MAX_VALUE, dGlass = Double.MAX_VALUE;
        Vec3 from = chaser.position();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-NEAR, -2, -NEAR), feet.offset(NEAR, 2, NEAR))) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            double d = Vec3.atCenterOf(pos).distanceToSqr(from);
            int dy = pos.getY() - feet.getY();
            double across = Math.max(Math.abs(pos.getX() - feet.getX()), Math.abs(pos.getZ() - feet.getZ()));
            if (d < dPrickly && across <= 3 && dy >= -1 && dy <= 1 && isPrickly(state) && clearPath(from, pos)) {
                dPrickly = d;
                prickly = pos.immutable();
            }
            if (d < dWater && across <= 3 && (dy == 0 || dy == -1) && state.getFluidState().is(FluidTags.WATER)
                    && !blocks(pos.above()) && !chaser.isInWater() && clearPath(from, pos)) {
                dWater = d;
                water = pos.immutable();
            }
            if (d < dLava && across <= 4 && (dy == 0 || dy == -1) && state.getFluidState().is(FluidTags.LAVA)
                    && !blocks(pos.above()) && clearPath(from, pos)) {
                dLava = d;
                lava = pos.immutable();
            }
            if (d < dFire && across <= 4 && dy >= -1 && isFire(state)) {
                dFire = d;
                fire = pos.immutable();
            }
            if (d < dRail && state.is(BlockTags.RAILS)) {
                dRail = d;
                rail = pos.immutable();
            }
            if (d < dDoor && across <= 3 && dy >= -1 && dy <= 1 && state.is(BlockTags.DOORS)
                    && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                dDoor = d;
                door = pos.immutable();
            }
            if (d < dGlass && across <= 4 && (state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES))) {
                dGlass = d;
                glass = pos.immutable();
            }
        }
        this.prickly = prickly;
        this.water = water;
        this.lava = lava;
        this.fire = fire;
        this.rail = rail;
        this.door = door;
        this.glass = glass;
        this.animal = level.getEntitiesOfClass(LivingEntity.class, chaser.getBoundingBox().inflate(ANIMAL_RANGE),
                        animal -> (animal instanceof AbstractHorse || animal instanceof Goat) && animal.isAlive()
                                && animal != chaser && animal.getVehicle() != chaser && chaser.getVehicle() != animal)
                .stream().min((a, b) -> Double.compare(a.distanceToSqr(chaser), b.distanceToSqr(chaser))).orElse(null);
    }

    /** Looks around {@code chaser} now. Server only. */
    public static Surroundings of(LivingEntity chaser) {
        return new Surroundings(chaser);
    }

    /** Whether the block stops things falling or walking through it (or is a liquid a falling thing lands in). */
    boolean blocks(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty();
    }

    /** How far a thing would fall from {@code column} (its floor counted from the block under it); MAX_VALUE = the void. */
    int dropBelow(BlockPos column) {
        int drop = 0;
        for (BlockPos pos = column.below(); ; pos = pos.below()) {
            if (pos.getY() < level.getMinBuildHeight()) {
                return Integer.MAX_VALUE;
            }
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
                return state.getFluidState().is(FluidTags.LAVA) ? drop + 1 + LEDGE_DROP : 0; // water breaks a fall
            }
            if (!state.getCollisionShape(level, pos).isEmpty()) {
                return drop;
            }
            drop++;
            if (drop > 64) { // a long way down: the void if nothing at all is under it (off the End's islands)
                return level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) <= level.getMinBuildHeight()
                        ? Integer.MAX_VALUE : drop;
            }
        }
    }

    /** Whether nothing stands between them and {@code target} at their feet's height (the target itself excepted). */
    boolean clearPath(Vec3 from, BlockPos target) {
        Vec3 to = Vec3.atBottomCenterOf(target);
        double length = Math.sqrt(Mth.square(to.x - from.x) + Mth.square(to.z - from.z));
        for (double d = 0.5; d < length - 0.5; d += 0.5) {
            double t = d / length;
            BlockPos pos = BlockPos.containing(Mth.lerp(t, from.x, to.x), feet.getY(), Mth.lerp(t, from.z, to.z));
            if (!pos.equals(target) && (blocks(pos) && !level.getFluidState(pos).is(FluidTags.WATER)
                    && !level.getFluidState(pos).is(FluidTags.LAVA) || blocks(pos.above()) && !pos.above().equals(target))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isPrickly(BlockState state) {
        return state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH) && state.getValue(SweetBerryBushBlock.AGE) >= 1;
    }

    private static boolean isFire(BlockState state) {
        return state.is(BlockTags.FIRE) || CampfireBlock.isLitCampfire(state)
                || state.getBlock() instanceof AbstractFurnaceBlock && state.getValue(AbstractFurnaceBlock.LIT)
                || state.getBlock() instanceof AbstractCandleBlock && AbstractCandleBlock.isLit(state);
    }

    /** The lowest leaves or log over their head or a column or two beside it, with air under it (to fall from). */
    @Nullable
    private BlockPos findTree() {
        BlockPos best = null;
        for (int dx = -TREE_SCAN_SIDE; dx <= TREE_SCAN_SIDE; dx++) {
            for (int dz = -TREE_SCAN_SIDE; dz <= TREE_SCAN_SIDE; dz++) {
                for (int up = 2; up <= TREE_SCAN_UP; up++) {
                    BlockPos pos = head.offset(dx, up, dz);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
                        if (!blocks(pos.below()) && (best == null || pos.getY() < best.getY())) {
                            best = pos.immutable();
                        }
                        break;
                    }
                    if (blocks(pos)) {
                        break; // a roof: no tree over it counts
                    }
                }
            }
        }
        return best;
    }

    /** Building blocks around and over their head (a house, a wall with a windowsill). */
    private int countBuilding() {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(head.offset(-4, 0, -4), head.offset(4, 6, 4))) {
            if (level.getBlockState(pos).is(BUILDING) && ++count >= BUILDING_BLOCKS) {
                break;
            }
        }
        return count;
    }

    /** Downhill: along the stairs they stand on, or the way the ground goes down two 1-block steps. */
    @Nullable
    private Vec3 findDownhill() {
        for (BlockState state : new BlockState[] {level.getBlockState(feet), ground}) {
            if (state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM) {
                Direction down = state.getValue(StairBlock.FACING).getOpposite();
                return new Vec3(down.getStepX(), 0, down.getStepZ());
            }
        }
        if (!chaser.onGround()) {
            return null;
        }
        int floor = feet.getY() - 1;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            int last = floor;
            boolean slope = true;
            for (int step = 1; step <= 2 && slope; step++) {
                BlockPos column = feet.relative(dir, step);
                int top = surface(column, last + 1);
                slope = top == last - 1;
                last = top;
            }
            if (slope) {
                return new Vec3(dir.getStepX(), 0, dir.getStepZ());
            }
        }
        return null;
    }

    /** The top solid block of {@code column} at or below {@code from}, within 3 below it (MIN_VALUE if none). */
    private int surface(BlockPos column, int from) {
        for (int y = from; y >= from - 3; y--) {
            BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
            if (blocks(pos)) {
                return blocks(pos.above()) ? Integer.MIN_VALUE : y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Whether the chaser is in the End. */
    public boolean inTheEnd() {
        return level.dimension() == Level.END;
    }

    /** A box round the chaser, {@code r} blocks out. */
    public AABB around(double r) {
        return chaser.getBoundingBox().inflate(r);
    }

    private static TagKey<net.minecraft.world.level.block.Block> blockTag(String name) {
        return TagKey.create(Registries.BLOCK, CraftingRequiem.id(name));
    }
}
