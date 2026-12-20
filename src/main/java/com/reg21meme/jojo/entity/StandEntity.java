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
 * <p>The server keeps it exactly at its spot behind the owner every tick. The client draws it a
 * little behind that spot: it trails the owner when they move or turn and catches up smoothly, and
 * it leans into the owner's movement ({@link #getRenderPosition}, {@link #getRenderYaw},
 * {@link #getLean}).
 *
 * <p>Animations: "summon" plays while it comes out, then the "idle" loop takes over; "unsummon"
 * plays (and holds its last frame) while it goes back in. The controller picks one of the three
 * every tick instead of queueing summon-then-idle, because GeckoLib drops the queued idle for a
 * frame at the hand-over and the model snaps to its rest pose.
 */
public class StandEntity extends Entity implements GeoEntity {
    public static final int EMERGE_TICKS = 8;
    public static final int RETRACT_TICKS = 6;
    /** Length of the "summon" animation (0.4 s); after it the idle loop starts. */
    public static final int SUMMON_TICKS = 8;
    /** Resting spot relative to the owner, in blocks: to the right, behind, and up. */
    private static final double SIDE = 0.45;
    private static final double BACK = 0.7;
    private static final double UP = 0.1;
    /** Client only: how much of the way to its spot the Stand closes each tick (lower = floatier). */
    private static final double FOLLOW_SMOOTHING = 0.35;
    /** Client only: the most the Stand may trail behind its spot, in blocks. */
    private static final double MAX_TRAIL = 1.5;
    /** Client only: past this distance (in blocks) it snaps to its spot, e.g. after a teleport. */
    private static final double SNAP_DISTANCE = 8.0;
    private static final float TURN_SMOOTHING = 0.3f;
    /** Client only: forward lean at sprinting speed, and the most it leans back, in degrees. */
    private static final float SPRINT_LEAN = 14f;
    private static final float MAX_LEAN = 18f;
    private static final float MAX_BACK_LEAN = 6f;
    private static final float LEAN_SMOOTHING = 0.2f;
    /** Horizontal blocks per tick of a sprinting player. */
    private static final double SPRINT_SPEED = 0.28;

    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RETRACTING = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private RawAnimation summonAnimation;
    @Nullable
    private RawAnimation idleAnimation;
    @Nullable
    private RawAnimation unsummonAnimation;
    /** 0 = inside the owner's body, 1 = fully out. */
    private float emerge;
    private float emergeO;
    // client-side drawing state (see the class comment)
    @Nullable
    private Vec3 renderPos;
    private Vec3 renderPosO = Vec3.ZERO;
    private float renderYaw;
    private float renderYawO;
    private float lean;
    private float leanO;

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
            if (level().isClientSide) {
                updateRenderState(owner);
            }
        }
    }

    /** Client: trail toward the spot behind the owner, turn after them, and lean into their movement. */
    private void updateRenderState(Player owner) {
        Vec3 target = position();
        float targetYaw = owner.yBodyRot;
        if (renderPos == null || renderPos.distanceToSqr(target) > SNAP_DISTANCE * SNAP_DISTANCE) {
            renderPos = renderPosO = target;
            renderYaw = renderYawO = targetYaw;
            lean = leanO = 0f;
            return;
        }
        renderPosO = renderPos;
        Vec3 next = renderPos.lerp(target, FOLLOW_SMOOTHING);
        Vec3 trail = next.subtract(target);
        if (trail.lengthSqr() > MAX_TRAIL * MAX_TRAIL) {
            next = target.add(trail.normalize().scale(MAX_TRAIL));
        }
        renderPos = next;

        renderYawO = renderYaw;
        renderYaw += Mth.wrapDegrees(targetYaw - renderYaw) * TURN_SMOOTHING;

        // lean forward when the owner moves the way they face, a little back when they back up
        double rad = Math.toRadians(targetYaw);
        double forward = (owner.getX() - owner.xo) * -Math.sin(rad) + (owner.getZ() - owner.zo) * Math.cos(rad);
        float targetLean = Mth.clamp((float) (forward / SPRINT_SPEED) * SPRINT_LEAN, -MAX_BACK_LEAN, MAX_LEAN);
        leanO = lean;
        lean += (targetLean - lean) * LEAN_SMOOTHING;
    }

    /** Client: where to draw the Stand (it trails its spot slightly); null before its first tick. */
    @Nullable
    public Vec3 getRenderPosition(float partialTick) {
        return renderPos == null ? null : renderPosO.lerp(renderPos, partialTick);
    }

    /** Client: which way to draw the Stand facing (it turns after its owner). */
    public float getRenderYaw(float partialTick) {
        return Mth.rotLerp(partialTick, renderYawO, renderYaw);
    }

    /** Client: forward lean in degrees (negative leans back). */
    public float getLean(float partialTick) {
        return Mth.lerp(partialTick, leanO, lean);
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
        controllers.add(new AnimationController<>(this, "main", 2, state -> state.setAndContinue(currentAnimation())));
    }

    private RawAnimation currentAnimation() {
        if (isRetracting()) {
            return unsummonAnimation();
        }
        return tickCount < SUMMON_TICKS ? summonAnimation() : idleAnimation();
    }

    /**
     * Each Stand's animation file has "animation.&lt;entity id path&gt;.summon" (played while it
     * comes out, ending on the idle's first frame), ".idle" (looped after that) and ".unsummon"
     * (played while it goes back in).
     */
    private String animationName(String animation) {
        return "animation." + BuiltInRegistries.ENTITY_TYPE.getKey(getType()).getPath() + "." + animation;
    }

    private RawAnimation summonAnimation() {
        if (summonAnimation == null) {
            summonAnimation = RawAnimation.begin().thenPlayAndHold(animationName("summon"));
        }
        return summonAnimation;
    }

    private RawAnimation idleAnimation() {
        if (idleAnimation == null) {
            idleAnimation = RawAnimation.begin().thenLoop(animationName("idle"));
        }
        return idleAnimation;
    }

    private RawAnimation unsummonAnimation() {
        if (unsummonAnimation == null) {
            unsummonAnimation = RawAnimation.begin().thenPlayAndHold(animationName("unsummon"));
        }
        return unsummonAnimation;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
