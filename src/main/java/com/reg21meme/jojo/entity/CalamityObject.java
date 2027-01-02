package com.reg21meme.jojo.entity;

import com.reg21meme.jojo.registry.ModEntities;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Something Wonder of U's Calamity drops or rolls onto whoever chases its user: an anvil out of the sky, a flowerpot,
 * dripstone, gravel, a branch, a clump of snow, a chunk of the Nether's ceiling, or a runaway minecart. It looks like
 * the block it is (or a minecart), falls (or rolls) onto its target, drifting after them so it finds them, does what its
 * bad luck does on touching them, then breaks into particles: nothing is placed, nothing is left behind (the user's
 * ask). One with no target just falls and breaks where it lands. Never saved; the server moves it, clients draw it.
 */
public class CalamityObject extends Entity {
    /** Falling like a block, or rolling along the ground like a minecart. */
    public static final byte FALLING = 0;
    public static final byte MINECART = 1;

    private static final EntityDataAccessor<BlockState> STATE =
            SynchedEntityData.defineId(CalamityObject.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(CalamityObject.class, EntityDataSerializers.BYTE);
    /** Whether it tumbles end over end as it falls (a branch). */
    private static final EntityDataAccessor<Boolean> TUMBLES =
            SynchedEntityData.defineId(CalamityObject.class, EntityDataSerializers.BOOLEAN);

    /** Blocks per tick squared a fall speeds up by, and its fastest. */
    public static final double GRAVITY = 0.08;
    public static final double MAX_FALL = 1.6;
    /** How far across it drifts after its target each tick (falling), and a minecart's speed. */
    public static final double DRIFT = 0.5;
    public static final double CART_SPEED = 0.75;
    /** Ticks before it breaks on its own, hit or not. */
    public static final int MAX_LIFE = 60;

    @Nullable private LivingEntity target;
    @Nullable private Consumer<LivingEntity> onHit;
    private int life;

    public CalamityObject(EntityType<? extends CalamityObject> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /**
     * Drops (or rolls) {@code state} from {@code at} onto {@code target}; {@code onHit} runs when it touches them (not at
     * all if it breaks first). {@code target} null: it just falls and breaks where it lands.
     */
    public static CalamityObject spawn(ServerLevel level, Vec3 at, BlockState state, byte kind, boolean tumbles,
                                       @Nullable LivingEntity target, @Nullable Consumer<LivingEntity> onHit) {
        CalamityObject object = new CalamityObject(ModEntities.CALAMITY_OBJECT.get(), level);
        object.setPos(at);
        object.entityData.set(STATE, state);
        object.entityData.set(KIND, kind);
        object.entityData.set(TUMBLES, tumbles);
        object.target = target;
        object.onHit = onHit;
        if (target != null) {
            object.setYRot((float) (Mth.atan2(target.getZ() - at.z, target.getX() - at.x) * Mth.RAD_TO_DEG) - 90f);
        } else {
            object.setYRot(level.random.nextFloat() * 360f);
        }
        object.yRotO = object.getYRot();
        level.addFreshEntity(object);
        return object;
    }

    public BlockState getState() {
        return entityData.get(STATE);
    }

    public byte getKind() {
        return entityData.get(KIND);
    }

    public boolean tumbles() {
        return entityData.get(TUMBLES);
    }

    @Nullable
    public LivingEntity getTarget() {
        return target;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, Blocks.ANVIL.defaultBlockState());
        builder.define(KIND, FALLING);
        builder.define(TUMBLES, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (++life > MAX_LIFE) {
            shatter();
            return;
        }
        boolean chasing = target != null && target.isAlive() && !target.isRemoved() && target.level() == level();
        Vec3 move;
        if (getKind() == MINECART) {
            if (!chasing) {
                shatter();
                return;
            }
            Vec3 to = target.position().subtract(position());
            Vec3 flat = new Vec3(to.x, 0, to.z);
            double length = flat.length();
            flat = length < 1.0e-4 ? Vec3.ZERO : flat.scale(Math.min(CART_SPEED, length) / length);
            move = new Vec3(flat.x, Mth.clamp(to.y, -0.5, 0.5), flat.z);
            if (flat.lengthSqr() > 1.0e-6) {
                setYRot((float) (Mth.atan2(flat.z, flat.x) * Mth.RAD_TO_DEG) - 90f);
            }
        } else {
            double fall = Math.max(getDeltaMovement().y - GRAVITY, -MAX_FALL);
            double dx = 0, dz = 0;
            if (chasing) { // drifts after them: bad luck finds its mark
                dx = Mth.clamp(target.getX() - getX(), -DRIFT, DRIFT);
                dz = Mth.clamp(target.getZ() - getZ(), -DRIFT, DRIFT);
            }
            move = new Vec3(dx, fall, dz);
            setDeltaMovement(0, fall, 0);
        }
        AABB box = getBoundingBox();
        if (chasing && box.expandTowards(move).intersects(target.getBoundingBox().inflate(0.15))) {
            setPos(position().add(move));
            Consumer<LivingEntity> hit = onHit;
            onHit = null;
            if (hit != null) {
                hit.accept(target);
            }
            shatter();
            return;
        }
        if (getKind() == FALLING && !level().noCollision(this, box.move(move))) {
            shatter(); // landed (or hit a wall) without touching them
            return;
        }
        setPos(position().add(move));
    }

    /** Breaks into its block's particles, with its break sound, and is gone. */
    public void shatter() {
        if (level() instanceof ServerLevel level) {
            BlockState state = getState();
            Vec3 middle = getBoundingBox().getCenter();
            if (getKind() == MINECART) {
                level.sendParticles(ParticleTypes.POOF, middle.x, middle.y, middle.z, 12, 0.4, 0.3, 0.4, 0.05);
                level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.ITEM_BREAK, SoundSource.NEUTRAL, 1.0f, 0.7f);
            } else {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), middle.x, middle.y, middle.z,
                        40, 0.35, 0.35, 0.35, 0.15);
                SoundEvent sound = state.getSoundType(level, blockPosition(), this).getBreakSound();
                level.playSound(null, middle.x, middle.y, middle.z, sound, SoundSource.BLOCKS, 1.0f, 0.8f);
            }
        }
        discard();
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

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
