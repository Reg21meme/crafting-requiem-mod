package com.reg21meme.jojo.entity;

import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModEntities;
import com.reg21meme.jojo.stand.StandCombat;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * A block Wonder of U's Object Strike tore out of the world. It floats beside its user (to their left, at their
 * front, bobbing and turning slowly) until they fling it at someone chasing them; then it flies at them, curving a
 * little after them, and hits the first living thing it meets: its damage (set by the block, {@code ObjectStrike}) and a
 * knock along its flight. Whatever it hits or lands on, it smashes there with its block's breaking sound and particles,
 * and drops what mining the block would (the world is changed for real: the hole stays). Left unflung it drops: it falls,
 * and smashes where it lands.
 *
 * <p>It is a projectile, so Block halves it like an arrow and Epitaph sidesteps it. A hit that doesn't land (dodged by
 * Epitaph or Afterimages, a creative player) lets it fly on through. Never saved. While it floats each side moves it
 * itself, from its user's position (smooth, like the Stand); once flung or dropped the server moves it and sends its
 * position every tick.
 */
public class LiftedBlock extends Projectile {
    public static final byte FLOATING = 0;
    public static final byte FLYING = 1;
    public static final byte DROPPING = 2;

    private static final EntityDataAccessor<BlockState> STATE = SynchedEntityData.defineId(LiftedBlock.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(LiftedBlock.class, EntityDataSerializers.BYTE);

    /**
     * Where its middle floats: blocks to its user's left, ahead of them and from their eyes. In first person it shows at
     * the lower left of the screen (about 45 degrees off the crosshair and 18 below), out of the way.
     */
    public static final double SIDE = 1.5;
    public static final double AHEAD = 1.5;
    public static final double FROM_EYES = -0.7;
    /** Its slow bob while it floats: blocks up and down, and radians a tick. */
    public static final double BOB = 0.08;
    public static final double BOB_SPEED = 0.12;
    /** The share of the way to its spot it floats each tick (it trails a little behind a moving user). */
    public static final double FOLLOW = 0.4;
    /** Further than this from its spot (its user teleported far), it is put there at once. */
    public static final double SNAP = 24;
    /** How far it turns toward its target each tick at most, in radians: it curves a little after them. */
    public static final double TURN = Math.toRadians(6);
    /** How wide a path it sweeps for a hit, past its target's own hitbox. */
    public static final float HIT_MARGIN = 0.35f;
    /** Falling unflung: blocks a tick squared it speeds up by, and its fastest. */
    public static final double GRAVITY = 0.08;
    public static final double MAX_FALL = 1.6;
    /** Ticks it flies (or falls) before it smashes on its own. */
    public static final int MAX_FLIGHT_TICKS = 60;
    public static final int MAX_FALL_TICKS = 100;

    private float damage;
    @Nullable private LivingEntity target;
    /** Server: ticks since it was flung or dropped. */
    private int phaseTicks;
    /** What it flew through (a hit that didn't land): it doesn't hit them again. */
    private final Set<Entity> passed = Collections.newSetFromMap(new WeakHashMap<>());

    public LiftedBlock(EntityType<? extends LiftedBlock> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Lifts {@code state} out of the world for {@code owner}: it starts where the block was ({@code middle}) and floats up beside them. */
    public static LiftedBlock lift(ServerLevel level, Entity owner, BlockState state, Vec3 middle, float damage) {
        LiftedBlock block = new LiftedBlock(ModEntities.LIFTED_BLOCK.get(), level);
        block.setOwner(owner); // before it is added: the spawn packet tells clients whose it is
        block.entityData.set(STATE, state);
        block.damage = damage;
        block.setPos(middle.x, middle.y - block.getBbHeight() / 2, middle.z);
        level.addFreshEntity(block);
        return block;
    }

    public BlockState getState() {
        return entityData.get(STATE);
    }

    public byte getPhase() {
        return entityData.get(PHASE);
    }

    public boolean isFloating() {
        return getPhase() == FLOATING;
    }

    public float getDamage() {
        return damage;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, Blocks.STONE.defaultBlockState());
        builder.define(PHASE, FLOATING);
    }

    /** Where it floats beside {@code owner} at {@code age} ticks (its position: the bottom of its middle). */
    public Vec3 spot(Entity owner, float age) {
        float yaw = owner.getYRot() * Mth.DEG_TO_RAD;
        Vec3 ahead = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        double bob = Math.sin(age * BOB_SPEED) * BOB;
        return owner.getEyePosition().add(left.scale(SIDE)).add(ahead.scale(AHEAD))
                .add(0, FROM_EYES + bob - getBbHeight() / 2, 0);
    }

    /** Flings it at {@code target}, starting straight at their middle at {@code speed} blocks a tick. */
    public void fling(LivingEntity target, double speed) {
        this.target = target;
        Vec3 to = target.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
        setDeltaMovement(to.lengthSqr() < 1.0e-6 ? Vec3.ZERO : to.normalize().scale(speed));
        entityData.set(PHASE, FLYING);
        phaseTicks = 0;
    }

    /** Lets it drop where it floats: it falls and smashes where it lands. */
    public void drop() {
        if (getPhase() != FLOATING) {
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        entityData.set(PHASE, DROPPING);
        phaseTicks = 0;
    }

    @Override
    public void tick() {
        super.tick();
        switch (getPhase()) {
            case FLOATING -> floatBeside();
            case FLYING -> {
                if (!level().isClientSide) {
                    fly();
                }
            }
            default -> {
                if (!level().isClientSide) {
                    fall();
                }
            }
        }
    }

    private void floatBeside() {
        Entity owner = getOwner();
        if (owner == null || !owner.isAlive() || owner.isRemoved() || owner.level() != level()) {
            if (!level().isClientSide) {
                drop();
            }
            return;
        }
        Vec3 spot = spot(owner, tickCount);
        Vec3 to = spot.subtract(position());
        setPos(to.lengthSqr() > SNAP * SNAP ? spot : position().add(to.scale(FOLLOW)));
        setDeltaMovement(Vec3.ZERO);
    }

    private void fly() {
        if (++phaseTicks > MAX_FLIGHT_TICKS) {
            smash(blockPosition());
            return;
        }
        Vec3 motion = getDeltaMovement();
        if (target != null && target.isAlive() && !target.isRemoved() && target.level() == level()) {
            motion = steer(motion, target.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()), TURN);
            setDeltaMovement(motion);
        }
        if (move(motion, true)) {
            setPos(position().add(getDeltaMovement()));
        }
    }

    private void fall() {
        if (++phaseTicks > MAX_FALL_TICKS) {
            smash(blockPosition());
            return;
        }
        Vec3 motion = getDeltaMovement();
        motion = new Vec3(motion.x * 0.9, Math.max(motion.y - GRAVITY, -MAX_FALL), motion.z * 0.9);
        setDeltaMovement(motion);
        if (move(motion, false)) {
            setPos(position().add(motion));
        }
    }

    /**
     * Looks for what it hits this tick along {@code motion} from its middle: a block, or (flying) a living thing first.
     * Returns whether it is still going (nothing hit, or a hit it flies on through).
     */
    private boolean move(Vec3 motion, boolean hitsEntities) {
        Vec3 from = getBoundingBox().getCenter();
        Vec3 to = from.add(motion);
        HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() != HitResult.Type.MISS) {
            to = hit.getLocation();
        }
        if (hitsEntities) {
            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level(), this, from, to,
                    getBoundingBox().expandTowards(motion).inflate(1.0), this::canHitEntity, HIT_MARGIN);
            if (entityHit != null) {
                hit = entityHit;
            }
        }
        if (hit.getType() == HitResult.Type.MISS || EventHooks.onProjectileImpact(this, hit)) {
            return true; // nothing there, or something let it pass (an erased player, ...)
        }
        hitTargetOrDeflectSelf(hit);
        return !isRemoved() && getPhase() != FLOATING;
    }

    /** {@code motion} turned toward {@code toward} by at most {@code maxTurn} radians, at the same speed. */
    static Vec3 steer(Vec3 motion, Vec3 toward, double maxTurn) {
        double speed = motion.length();
        if (speed < 1.0e-6 || toward.lengthSqr() < 1.0e-6) {
            return motion;
        }
        Vec3 now = motion.scale(1 / speed);
        Vec3 want = toward.normalize();
        double angle = Math.acos(Mth.clamp(now.dot(want), -1, 1));
        if (angle <= maxTurn) {
            return want.scale(speed);
        }
        // slerp from now toward want by maxTurn
        double t = maxTurn / angle;
        double sin = Math.sin(angle);
        Vec3 turned = now.scale(Math.sin((1 - t) * angle) / sin).add(want.scale(Math.sin(t * angle) / sin));
        return turned.normalize().scale(speed);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        Entity owner = getOwner();
        return target != owner && target.canBeHitByProjectile() && !(target instanceof StandEntity)
                && !(target instanceof LiftedBlock) && !passed.contains(target)
                && !(owner != null && (owner.isAlliedTo(target) || target instanceof OwnableEntity pet && pet.getOwner() == owner));
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (level().isClientSide) {
            return;
        }
        Entity target = result.getEntity();
        DamageSource source = damageSources().source(ModDamageTypes.WONDER_OF_U_OBJECT_STRIKE, this, getOwner());
        if (!target.hurt(source, damage)) {
            passed.add(target); // dodged, or it can't be hurt: it flies on through
            return;
        }
        if (StandCombat.livingTarget(target) instanceof LivingEntity living) {
            Vec3 flat = new Vec3(getDeltaMovement().x, 0, getDeltaMovement().z);
            double strength = ModCommonConfig.OBJECT_STRIKE_KNOCKBACK.get();
            if (strength > 0 && flat.lengthSqr() > 1.0e-6) {
                living.knockback(strength, -flat.x, -flat.z); // pushed the way it was flying
            }
        }
        setPos(result.getLocation().subtract(0, getBbHeight() / 2, 0));
        smash(BlockPos.containing(result.getLocation()));
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (level().isClientSide) {
            return;
        }
        setPos(result.getLocation().subtract(0, getBbHeight() / 2, 0));
        smash(result.getBlockPos().relative(result.getDirection())); // in the space in front of the face it hit
    }

    /**
     * Breaks apart at {@code at} with its block's breaking sound and particles, drops what mining the block would (as
     * with any tool: stone gives cobblestone, glass nothing), and is gone.
     */
    public void smash(BlockPos at) {
        if (level() instanceof ServerLevel level && !isRemoved()) {
            BlockState state = getState();
            level.levelEvent(2001, at, Block.getId(state)); // the block's break sound and particles
            Block.dropResources(state, level, at, null, getOwner(), ItemStack.EMPTY);
        }
        discard();
    }

    /** Client: while it floats it moves itself beside its user, so the server's positions would only make it shake. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (level().isClientSide && isFloating() && getOwner() != null) {
            return;
        }
        super.lerpTo(x, y, z, yRot, xRot, steps);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
