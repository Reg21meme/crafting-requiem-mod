package com.reg21meme.jojo.entity;

import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze;
import java.util.List;
import java.util.Objects;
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
 * plays (and holds its last frame) while it goes back in; "block" loops while its owner blocks. The
 * controller picks one of these every tick instead of queueing summon-then-idle, because GeckoLib
 * drops the queued idle for a frame at the hand-over and the model snaps to its rest pose. Each step
 * of the basic attack combo (e.g. "chop1", "chop2", "chop3") is a triggered animation on top.
 *
 * <p>When it attacks it darts forward to its basic attack's {@link StandType.Spot} and stays
 * there for {@link #ATTACK_HOLD_TICKS} after the latest attack; while its owner blocks it stands guard in front,
 * where its {@link StandType.Guard} says, turned as it says (Made in Heaven puts its body across its owner's front).
 * While doing either it faces where its owner looks. While its user does something themselves (Knife Throw) it is held
 * back ({@link #setHeldBack}): it goes back to its resting spot at once, gliding there as after an attack.
 * The server decides both ({@link com.reg21meme.jojo.stand.StandCombat}); clients learn of them
 * through synced data.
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
    /** The longest a basic attack's animation may be (the swipes are 0.4 s = 8 ticks). */
    public static final int ATTACK_TICKS = 9;
    /**
     * How long the Stand stays out in front after a basic attack. Longer than the attack cooldown, so
     * through a combo it stays out instead of darting back and forth past its owner's head.
     */
    public static final int ATTACK_HOLD_TICKS = 24;
    /** The most steps a basic attack combo may have (they are synced in {@link #COMBO_BITS} bits). */
    public static final int MAX_COMBO_STEPS = 8;
    private static final int COMBO_BITS = 3;
    private static final int COMBO_MASK = (1 << COMBO_BITS) - 1;
    /** Client only: how quickly it gets to its spot while attacking or blocking (it darts, not floats). */
    private static final double ACTION_SMOOTHING = 0.85;
    /** How long it stays out in front after its owner stops blocking, before it floats back. */
    public static final int GUARD_LINGER_TICKS = 12;
    /**
     * Client, owner only: how long a press of the block button moves the Stand to its guard spot before the server
     * says it blocks. If it doesn't (the guard is broken, Time Erase, a Donut Punch wind-up), the Stand goes back.
     */
    public static final int PREDICT_BLOCK_TICKS = 10;
    /** Client only: how quickly the guard weight follows blocking (see {@link #getGuard}). */
    private static final float GUARD_SMOOTHING = 0.35f;

    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RETRACTING = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BLOCKING = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
    /** Basic attacks so far * 8 + the combo step of the latest one ({@link #COMBO_BITS}): changes on every attack. */
    private static final EntityDataAccessor<Integer> ATTACK = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
    /**
     * "&lt;count&gt;:&lt;out|stay&gt;:&lt;animation&gt;" of the latest ability move (e.g. "3:out:donut_punch"): changes on
     * every one. "out": the Stand steps out in front for it (see {@link #playAbility}).
     */
    private static final EntityDataAccessor<String> ABILITY_MOVE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.STRING);
    private static final String MOVE_OUT = "out";
    private static final String MOVE_STAY = "stay";
    /** How long King Crimson's latest Epitaph window was opened for, in ticks (see {@link #EPITAPH}). */
    private static final EntityDataAccessor<Integer> EPITAPH_WINDOW = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
    /**
     * King Crimson's Epitaph: 0 = closed; while it is open, the seed of where the face on its forehead looks
     * ({@link EpitaphGaze}), the same seed the user's screen gets.
     */
    private static final EntityDataAccessor<Integer> EPITAPH = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
    /** Held back at its resting spot: no staying out after an attack, no guard spot, no predicted attack (Knife Throw). */
    private static final EntityDataAccessor<Boolean> HELD_BACK = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
    /** Its user leaves a light blue trail as they run (Made in Heaven's Accelerated World and Universe Reset). */
    private static final EntityDataAccessor<Boolean> SPEED_TRAIL = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
    private static final String CONTROLLER = "main";

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable
    private RawAnimation summonAnimation;
    @Nullable
    private RawAnimation idleAnimation;
    @Nullable
    private RawAnimation unsummonAnimation;
    @Nullable
    private RawAnimation blockAnimation;
    @Nullable
    private RawAnimation greetAnimation;
    /**
     * Client: whether the greeting after the summon (StandType.greeting) is over or was cut short by a block, a blow
     * or an ability; from then on it only idles between them.
     */
    private boolean greeted;
    /** Ticks it stays out in front for attacks (both sides), 0 when not attacking. */
    private int attackTicks;
    /** Ticks it stays at its guard spot: full while blocking, then counting down (both sides). */
    private int guardTicks;
    /** Where it stands guard (its Stand type's), looked up once. */
    @Nullable
    private StandType.Guard guardPlacement;
    /** Where it attacks from (its Stand type's), looked up once. */
    @Nullable
    private StandType.Spot attackSpot;
    /** Client, owner only: the block button is held (the server's BLOCKING flag follows a moment later). */
    private boolean predictedBlock;
    /** Client, owner only: ticks the held block button still counts without the server's BLOCKING flag. */
    private int predictedBlockTicks;
    /** 0 = inside the owner's body, 1 = fully out. */
    private float emerge;
    private float emergeO;
    /** Client: drawn on a page of the Stand Compendium ({@link #showInBook}). */
    private boolean inBook;
    // client-side drawing state (see the class comment)
    @Nullable
    private Vec3 renderPos;
    private Vec3 renderPosO = Vec3.ZERO;
    private float renderYaw;
    private float renderYawO;
    private float lean;
    private float leanO;
    private float guard;
    private float guardO;
    /** Client: the game time this client saw its Epitaph open. */
    private long epitaphOpenedAt;
    /** Client: the seed of the latest Epitaph window this client saw open (0 = none yet), and when it closed. */
    private int epitaphSeenSeed;
    private long epitaphClosedAt;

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
        builder.define(BLOCKING, false);
        builder.define(ATTACK, 0);
        builder.define(ABILITY_MOVE, "");
        builder.define(EPITAPH_WINDOW, 0);
        builder.define(EPITAPH, 0);
        builder.define(HELD_BACK, false);
        builder.define(SPEED_TRAIL, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        // tickCount > 0: not the initial data of a Stand that just came into view
        if (HELD_BACK.equals(key) && level().isClientSide && isHeldBack()) {
            letGo(); // at once, not on the next tick
        }
        if (ATTACK.equals(key) && level().isClientSide && tickCount > 0) {
            attackTicks = ATTACK_HOLD_TICKS;
            guardTicks = 0;
            greeted = true;
            triggerAnim(CONTROLLER, comboAnimationKey(entityData.get(ATTACK) & COMBO_MASK));
        }
        if (ABILITY_MOVE.equals(key) && level().isClientSide && tickCount > 0) {
            String[] move = entityData.get(ABILITY_MOVE).split(":", 3); // count, out or stay, animation
            if (move.length == 3) {
                if (MOVE_OUT.equals(move[1])) {
                    attackTicks = ATTACK_HOLD_TICKS;
                    guardTicks = 0;
                }
                greeted = true;
                triggerAnim(CONTROLLER, abilityAnimationKey(move[2]));
            }
        }
        if (EPITAPH.equals(key) && level().isClientSide) {
            if (entityData.get(EPITAPH) != 0) {
                // a Stand that comes into view with its Epitaph already open starts its looks from here
                epitaphOpenedAt = level().getGameTime();
                epitaphSeenSeed = entityData.get(EPITAPH);
            } else if (epitaphSeenSeed != 0) {
                epitaphClosedAt = level().getGameTime(); // its eyes go back to the centre from where they were
            }
        }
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

    /** Server: the Stand performs one basic attack, as the given combo step (0 = first). */
    public void attack(int comboStep) {
        attackTicks = ATTACK_HOLD_TICKS;
        guardTicks = 0;
        entityData.set(ATTACK, (((entityData.get(ATTACK) >> COMBO_BITS) + 1) << COMBO_BITS) + (comboStep & COMBO_MASK));
    }

    /**
     * Server: the Stand plays an ability's animation once (see {@link StandAbility#animation}). With
     * {@code stepOut} it stays out in front while it does, like for a basic attack (Donut Punch); otherwise it
     * plays it where it floats (Time Skip, Epitaph, Time Erase), and not at all while it stands guard, which
     * keeps its pose.
     */
    public void playAbility(String animation, boolean stepOut) {
        if (stepOut) {
            attackTicks = ATTACK_HOLD_TICKS;
            guardTicks = 0;
        } else if (isBlocking()) {
            return;
        }
        String previous = entityData.get(ABILITY_MOVE);
        int count = previous.isEmpty() ? 0 : Integer.parseInt(previous.substring(0, previous.indexOf(':')));
        entityData.set(ABILITY_MOVE, (count + 1) + ":" + (stepOut ? MOVE_OUT : MOVE_STAY) + ":" + animation);
    }

    /**
     * Server: while {@code heldBack}, the Stand stays at its resting spot behind its owner, however recently it attacked:
     * its user is doing something themselves (Knife Throw: the user throws, and a Stand out in front was in the way). It
     * glides back there at once, the way it goes back after an attack, and the owner's client stops predicting attacks
     * (a held button would bring it straight back out). Afterwards it is free again: a new attack sends it out.
     */
    public void setHeldBack(boolean heldBack) {
        entityData.set(HELD_BACK, heldBack);
        if (heldBack) {
            letGo();
        }
    }

    public boolean isHeldBack() {
        return entityData.get(HELD_BACK);
    }

    /**
     * Server: whether its user leaves a light blue trail as they run (Made in Heaven's Accelerated World and Universe
     * Reset). Synced, so everyone near draws it ({@code client/SpeedTrails}), those who come near later too.
     */
    public void setSpeedTrail(boolean trail) {
        if (entityData.get(SPEED_TRAIL) != trail) {
            entityData.set(SPEED_TRAIL, trail);
        }
    }

    public boolean hasSpeedTrail() {
        return entityData.get(SPEED_TRAIL);
    }

    /** No more staying out in front for an attack or lingering at the guard spot (both sides). */
    private void letGo() {
        attackTicks = 0;
        if (!isBlocking()) {
            guardTicks = 0;
        }
    }

    /**
     * Server: King Crimson's Epitaph opened for {@code windowTicks}; its forehead face looks around as
     * {@code seed} says ({@link EpitaphGaze}; not 0).
     */
    public void openEpitaph(int seed, int windowTicks) {
        entityData.set(EPITAPH_WINDOW, windowTicks);
        entityData.set(EPITAPH, seed);
    }

    /** Server: King Crimson's Epitaph closed. */
    public void closeEpitaph() {
        entityData.set(EPITAPH, 0);
    }

    public boolean isEpitaphOpen() {
        return entityData.get(EPITAPH) != 0;
    }

    /** Where its Epitaph looks while open ({@link EpitaphGaze}); 0 while closed. */
    public int getEpitaphSeed() {
        return entityData.get(EPITAPH);
    }

    public int getEpitaphWindow() {
        return entityData.get(EPITAPH_WINDOW);
    }

    /** Client: ticks since this client saw its Epitaph open, with the partial tick. */
    public double getEpitaphTicksOpen(float partialTick) {
        return level().getGameTime() + partialTick - epitaphOpenedAt;
    }

    /**
     * Client: where its forehead Epitaph's eyes are ({@link EpitaphGaze}): looking around while it is open, then for
     * {@link EpitaphGaze#RETURN_TICKS} after it closes going back to the centre from where they were (already there if
     * it ran out); null when they are at rest in the centre.
     */
    @Nullable
    public EpitaphGaze.Gaze getEpitaphGaze(float partialTick) {
        double now = level().getGameTime() + partialTick;
        if (isEpitaphOpen()) {
            return EpitaphGaze.gaze(getEpitaphSeed(), now - epitaphOpenedAt, getEpitaphWindow());
        }
        double sinceClose = now - epitaphClosedAt;
        if (epitaphSeenSeed == 0 || sinceClose >= EpitaphGaze.RETURN_TICKS) {
            return null;
        }
        return EpitaphGaze.gaze(epitaphSeenSeed, epitaphClosedAt - epitaphOpenedAt, getEpitaphWindow())
                .goingBack(sinceClose / EpitaphGaze.RETURN_TICKS);
    }

    /**
     * Client, owner only: what the owner's mouse is doing right now, so the Stand starts moving out at
     * once instead of after the server's answer comes back. Only its position is predicted; the
     * animations still follow the server.
     */
    public void predictInput(boolean attackPressed, boolean blockHeld) {
        if (isHeldBack()) { // the server refuses both meanwhile
            predictedBlock = false;
            return;
        }
        if (blockHeld && !predictedBlock) {
            predictedBlockTicks = PREDICT_BLOCK_TICKS;
        }
        predictedBlock = blockHeld;
        if (attackPressed && !blockHeld) {
            attackTicks = Math.max(attackTicks, ATTACK_HOLD_TICKS);
            guardTicks = 0;
        }
    }

    /** True while the Stand is out in front for a basic attack. */
    public boolean isAttacking() {
        return attackTicks > 0;
    }

    /** The combo step of the latest basic attack (0 = first). */
    public int lastComboStep() {
        return entityData.get(ATTACK) & COMBO_MASK;
    }

    /** Server: whether the Stand stands guard in front of its owner. */
    public void setBlocking(boolean blocking) {
        entityData.set(BLOCKING, blocking);
    }

    public boolean isBlocking() {
        return entityData.get(BLOCKING);
    }

    public float getEmergeProgress(float partialTick) {
        return Mth.lerp(partialTick, emergeO, emerge);
    }

    /**
     * Client: a Stand drawn on a page of the Stand Compendium, never in the world and never ticked: fully out (solid),
     * with no owner, {@code ticks} old (its idle goes by its age). It starts in its idle at once, with no summon and no
     * blend in from the model's rest pose: in the world the Stand fades in over those, but on a page they showed as a
     * flicker as it opened.
     */
    public void showInBook(int ticks) {
        inBook = true;
        emerge = emergeO = 1f;
        tickCount = ticks;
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

        if (attackTicks > 0) {
            attackTicks--;
        }
        if (predictedBlockTicks > 0) {
            predictedBlockTicks--;
        }
        if (isRetracting()) {
            predictedBlock = false; // the owner's client stops predicting once it goes back in
        }
        if (isBlocking() || predictedBlock && predictedBlockTicks > 0) {
            guardTicks = GUARD_LINGER_TICKS;
        } else if (guardTicks > 0) {
            guardTicks--;
        }
        if (isHeldBack()) {
            letGo();
        }

        if (owner != null) {
            float yaw = isActing() ? owner.getYHeadRot() : owner.yBodyRot;
            setPos(followPosition(owner.position(), yaw, emerge, attackWeight(), attackSpot(), guardTicks > 0 ? 1f : 0f,
                    guardPlacement()));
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
        float targetYaw = getYRot();
        if (renderPos == null || renderPos.distanceToSqr(target) > SNAP_DISTANCE * SNAP_DISTANCE) {
            renderPos = renderPosO = target;
            renderYaw = renderYawO = targetYaw;
            lean = leanO = 0f;
            guard = guardO = isBlocking() ? 1f : 0f;
            return;
        }
        guardO = guard;
        guard += ((isBlocking() ? 1f : 0f) - guard) * GUARD_SMOOTHING;
        renderPosO = renderPos;
        Vec3 next = renderPos.add(carried(owner, target, targetYaw))
                .lerp(target, isActing() ? ACTION_SMOOTHING : FOLLOW_SMOOTHING);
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

    /**
     * Client: how much of the owner's movement this tick the Stand makes too, so it only ever trails away from
     * them, never into them. Moving toward the Stand's side (backing up while it rests behind, walking forward
     * while it stands guard or attacks in front) moves it with them; moving away from it (or sideways) is left to
     * the trail. Without this, backing up at Accelerated Time's speed put Made in Heaven's horse into its user.
     */
    private static Vec3 carried(Player owner, Vec3 target, float yaw) {
        double rad = Math.toRadians(yaw);
        double forwardX = -Math.sin(rad);
        double forwardZ = Math.cos(rad);
        double spot = (target.x - owner.getX()) * forwardX + (target.z - owner.getZ()) * forwardZ;
        double moved = (owner.getX() - owner.xo) * forwardX + (owner.getZ() - owner.zo) * forwardZ;
        if (spot * moved <= 0.0) {
            return Vec3.ZERO; // moving away from the Stand's side, sideways or standing still: it trails
        }
        return new Vec3(forwardX * moved, 0.0, forwardZ * moved);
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

    /** Client: 0..1, eases to 1 while the Stand stands guard and back to 0 after. */
    public float getGuard(float partialTick) {
        return Mth.lerp(partialTick, guardO, guard);
    }

    /** Where this Stand stands guard while its owner blocks, and how it turns there. */
    public StandType.Guard guardPlacement() {
        if (guardPlacement == null) {
            guardPlacement = StandType.forEntity(getType()).map(StandType::guard).orElse(StandType.Guard.IN_FRONT);
        }
        return guardPlacement;
    }

    /** Where this Stand darts to for its basic attack (and an ability that steps out): its Stand type's. */
    public StandType.Spot attackSpot() {
        if (attackSpot == null) {
            attackSpot = StandType.forEntity(getType()).flatMap(StandType::basicAttack).map(StandType.BasicAttack::spot)
                    .orElse(StandType.Spot.IN_FRONT);
        }
        return attackSpot;
    }

    /**
     * Client: how many degrees it is turned from where its owner looks (positive = to their right), eased in and out
     * with its guard ({@link StandType.Guard#turn}).
     */
    public float getGuardTurn(float partialTick) {
        return guardPlacement().turn() * getGuard(partialTick);
    }

    /** Client: forward lean in degrees (negative leans back). */
    public float getLean(float partialTick) {
        return Mth.lerp(partialTick, leanO, lean);
    }

    private boolean isActing() {
        return attackTicks > 0 || guardTicks > 0;
    }

    /** 1 while the Stand is out in front for basic attacks (its guard spot takes over from it), else 0. */
    private float attackWeight() {
        return attackTicks > 0 && guardTicks == 0 ? 1f : 0f;
    }

    /** Where the Stand floats for a given owner position, yaw and emerge progress (resting spot). */
    public static Vec3 followPosition(Vec3 ownerPos, float ownerYaw, float progress) {
        return followPosition(ownerPos, ownerYaw, progress, 0f, StandType.Spot.IN_FRONT, 0f, StandType.Guard.IN_FRONT);
    }

    /**
     * Where the Stand floats: its resting spot behind the owner's right shoulder, moved toward its
     * attacking spot ({@code spot}) by {@code attack} and its guarding spot ({@code guard}) by {@code block} (both 0..1).
     */
    public static Vec3 followPosition(Vec3 ownerPos, float ownerYaw, float progress, float attack, StandType.Spot spot,
                                      float block, StandType.Guard guard) {
        double t = easeOutCubic(progress);
        double rest = Math.max(0.0, 1.0 - attack - block);
        double side = SIDE * rest + spot.side() * attack + guard.side() * block;
        double forward = -BACK * rest + spot.forward() * attack + guard.forward() * block;
        double up = UP * rest;
        double rad = Math.toRadians(ownerYaw);
        double forwardX = -Math.sin(rad);
        double forwardZ = Math.cos(rad);
        // the owner's right hand side when facing (forwardX, forwardZ)
        double rightX = -forwardZ;
        double rightZ = forwardX;
        return ownerPos.add(
                (rightX * side + forwardX * forward) * t,
                up * t,
                (rightZ * side + forwardZ * forward) * t);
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
        AnimationController<StandEntity> controller =
                new AnimationController<>(this, CONTROLLER, 2, state -> {
                    if (inBook) {
                        state.getController().transitionLength(0); // straight into the idle (see showInBook)
                    }
                    return state.setAndContinue(currentAnimation());
                });
        StandType.forEntity(getType()).flatMap(StandType::basicAttack).ifPresent(attack -> {
            List<String> combo = attack.comboAnimations();
            for (int step = 0; step < combo.size(); step++) {
                controller.triggerableAnim(comboAnimationKey(step), RawAnimation.begin().thenPlay(animationName(combo.get(step))));
            }
        });
        StandType.forEntity(getType()).ifPresent(type -> type.abilities().values().stream()
                .map(StandAbility::animation)
                .filter(Objects::nonNull)
                .forEach(animation -> controller.triggerableAnim(abilityAnimationKey(animation),
                        RawAnimation.begin().thenPlay(animationName(animation)))));
        controllers.add(controller);
    }

    private static String comboAnimationKey(int step) {
        return "basic_attack_" + step;
    }

    private static String abilityAnimationKey(String animation) {
        return "ability_" + animation;
    }

    private RawAnimation currentAnimation() {
        if (isRetracting()) {
            return unsummonAnimation();
        }
        if (tickCount < SUMMON_TICKS && !inBook) {
            return summonAnimation();
        }
        if (isBlocking()) {
            greeted = true;
            return blockAnimation();
        }
        return greeted || inBook ? idleAnimation() : greetAnimation();
    }

    /**
     * Each Stand's animation file has "animation.&lt;entity id path&gt;.summon" (played while it
     * comes out, ending on the idle's first frame), ".idle" (looped after that), ".unsummon"
     * (played while it goes back in), ".block" (looped while its owner blocks), one animation per
     * step of its basic attack combo (see {@link StandType.BasicAttack}) and one per ability that has one.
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

    /**
     * Right after the summon: the Stand's greeting once, then its idle looping, as one animation, so the idle goes on
     * from the greeting without starting over (a Stand with no greeting just idles).
     */
    private RawAnimation greetAnimation() {
        if (greetAnimation == null) {
            greetAnimation = StandType.forEntity(getType()).flatMap(StandType::greeting)
                    .map(greeting -> RawAnimation.begin().thenPlay(animationName(greeting)).thenLoop(animationName("idle")))
                    .orElseGet(this::idleAnimation);
        }
        return greetAnimation;
    }

    private RawAnimation blockAnimation() {
        if (blockAnimation == null) {
            blockAnimation = RawAnimation.begin().thenLoop(animationName("block"));
        }
        return blockAnimation;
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
