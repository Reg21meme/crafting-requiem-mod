package com.reg21meme.jojo.entity;

import com.reg21meme.jojo.stand.StandType;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A summoned Stand. It floats behind its owner's right shoulder, comes out of the owner's body
 * when summoned and goes back in when put away. It is never saved: it only exists while summoned.
 *
 * <p>Both sides compute the position from the owner every tick, and the renderer recomputes it
 * from the owner's interpolated position every frame, so it never lags or jitters.
 */
public class StandEntity extends Entity implements GeoEntity {
    public static final int EMERGE_TICKS = 8;
    public static final int RETRACT_TICKS = 6;
    /** Resting spot relative to the owner, in blocks: to the right, behind, and up. */
    private static final double SIDE = 0.45;
    private static final double BACK = 0.7;
    private static final double UP = 0.1;

    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RETRACTING = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private RawAnimation idleAnimation;
    /** 0 = inside the owner's body, 1 = fully out. */
    private float emerge;
    private float emergeO;

    public StandEntity(EntityType<? extends StandEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
    }

    /** Spawns the Stand of the given type for its owner, starting inside the owner's body. */
    public static StandEntity summon(ServerPlayer owner, StandType type) {
        StandEntity stand = type.entityType().create(owner.serverLevel());
        if (stand == null) {
            throw new IllegalStateException("Could not create Stand entity for " + type.id());
        }
        stand.entityData.set(OWNER_ID, owner.getId());
        stand.moveTo(owner.getX(), owner.getY(), owner.getZ(), owner.yBodyRot, 0);
        owner.serverLevel().addFreshEntity(stand);
        return stand;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_ID, -1);
        builder.define(RETRACTING, false);
    }

    @Nullable
    public Player getOwner() {
        return level().getEntity(entityData.get(OWNER_ID)) instanceof Player player ? player : null;
    }

    public boolean isOwnedBy(Player player) {
        return entityData.get(OWNER_ID) == player.getId();
    }

    /** Starts going back into the owner's body; the Stand removes itself once it is inside. */
    public void retract() {
        entityData.set(RETRACTING, true);
    }

    public boolean isRetracting() {
        return entityData.get(RETRACTING);
    }

    public float getEmergeProgress(float partialTick) {
        return Mth.lerp(partialTick, emergeO, emerge);
    }

    @Override
    public void tick() {
        super.tick();
        Player owner = getOwner();
        if (!level().isClientSide && (owner == null || !owner.isAlive() || owner.isRemoved()
                || owner.level() != level() || owner.isSpectator())) {
            discard();
            return;
        }

        emergeO = emerge;
        emerge = isRetracting()
                ? Math.max(0f, emerge - 1f / RETRACT_TICKS)
                : Math.min(1f, emerge + 1f / EMERGE_TICKS);
        if (!level().isClientSide && isRetracting() && emerge <= 0f) {
            discard();
            return;
        }

        if (owner != null) {
            float yaw = owner.yBodyRot;
            setPos(followPosition(owner.position(), yaw, emerge));
            setYRot(yaw);
            setXRot(0);
        }
    }

    /** Where the Stand floats for a given owner position, body yaw and emerge progress. */
    public static Vec3 followPosition(Vec3 ownerPos, float ownerYaw, float progress) {
        double t = easeOutCubic(progress);
        double rad = Math.toRadians(ownerYaw);
        double forwardX = -Math.sin(rad);
        double forwardZ = Math.cos(rad);
        // the owner's right hand side when facing (forwardX, forwardZ)
        double rightX = -forwardZ;
        double rightZ = forwardX;
        return ownerPos.add(
                (rightX * SIDE - forwardX * BACK) * t,
                UP * t,
                (rightZ * SIDE - forwardZ * BACK) * t);
    }

    private static double easeOutCubic(float x) {
        double inv = 1.0 - x;
        return 1.0 - inv * inv * inv;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        // The client computes the position from the owner itself; ignore server position updates.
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
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    // ------------------------------------------------------------------ GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(idleAnimation())));
    }

    /** Each Stand's animation file has an "animation.&lt;entity id path&gt;.idle" loop. */
    private RawAnimation idleAnimation() {
        if (idleAnimation == null) {
            String name = BuiltInRegistries.ENTITY_TYPE.getKey(getType()).getPath();
            idleAnimation = RawAnimation.begin().thenLoop("animation." + name + ".idle");
        }
        return idleAnimation;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
