package com.reg21meme.jojo.entity;

import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModEntities;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.StandCombat;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * A knife from Made in Heaven's Knife Throw. It flies like an arrow (it is one, so Epitaph sidesteps it, Time Erase
 * lets it through and removes it, and the rush's user can't be hit), only far faster and nearly straight. A hit deals
 * its damage (no knockback, no hurt cooldown: the knives of one throw land together) and adds a short stack of
 * {@link Bleeding}, and the knife is gone. A knife that hits a block sticks in it for a minute like a thrown trident,
 * then vanishes. It can't be picked up, and it isn't saved: a stuck knife goes with its chunk.
 *
 * <p>The packets that start an entity and update its motion cut each axis to 3.9 blocks a tick, so the knife's real
 * velocity travels in its own synced data ({@link #DATA_VELOCITY}) and the client starts flying it at that; its
 * position is sent every tick ({@code updateInterval(1)}), and no motion updates ({@code setShouldReceiveVelocityUpdates
 * (false)}), so both sides fly it the same way.
 */
public class ThrownKnife extends AbstractArrow {
    private static final EntityDataAccessor<Vector3f> DATA_VELOCITY =
            SynchedEntityData.defineId(ThrownKnife.class, EntityDataSerializers.VECTOR3);
    /** Far lighter than an arrow's 0.05: the knives fly almost straight. */
    public static final double GRAVITY = 0.01;
    /** A knife that hits nothing at all for this long (thrown into the sky) is gone. */
    public static final int MAX_FLIGHT_TICKS = 100;

    private float damage;
    private int bleedTicks;
    private int flightTicks;
    /** Client: the real velocity has been put on it. */
    private boolean velocityApplied;
    /** Client: where it was when this client first heard of it (where it left the hand, for those who saw it thrown). */
    private @Nullable Vec3 origin;

    public ThrownKnife(EntityType<? extends ThrownKnife> type, Level level) {
        super(type, level);
        this.pickup = Pickup.DISALLOWED;
    }

    /** A knife thrown by {@code owner}, starting at their eyes like an arrow. Call {@link #shoot} next. */
    public ThrownKnife(Level level, LivingEntity owner, float damage, int bleedTicks) {
        // the pickup stack is only there because an arrow needs one: a knife is never picked up
        super(ModEntities.MADE_IN_HEAVEN_KNIFE.get(), owner, level, new ItemStack(Items.IRON_NUGGET), null);
        this.pickup = Pickup.DISALLOWED;
        this.damage = damage;
        this.bleedTicks = bleedTicks;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VELOCITY, new Vector3f());
    }

    @Override
    public void shoot(double x, double y, double z, float velocity, float inaccuracy) {
        super.shoot(x, y, z, velocity, inaccuracy);
        this.entityData.set(DATA_VELOCITY, getDeltaMovement().toVector3f());
    }

    @Override
    public void tick() {
        if (level().isClientSide && !velocityApplied) {
            velocityApplied = true;
            Vector3f velocity = this.entityData.get(DATA_VELOCITY);
            if (velocity.lengthSquared() > 0 && !inGround) {
                setDeltaMovement(new Vec3(velocity));
            }
        }
        super.tick();
        if (!level().isClientSide && !isRemoved()) {
            flightTicks = inGround ? 0 : flightTicks + 1;
            if (flightTicks > MAX_FLIGHT_TICKS) {
                discard();
            }
        }
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        // the knife may already be in the wall by the time this client first ticks it: its trail starts here
        this.origin = new Vec3(packet.getX(), packet.getY(), packet.getZ());
    }

    /** Client: where it was first heard of (else where it is now). */
    public Vec3 origin() {
        return origin != null ? origin : position();
    }

    /** Whether it is stuck in a block. */
    public boolean isStuck() {
        return inGround;
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !(target instanceof StandEntity); // Stands aren't there to be hit
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        if (level().isClientSide) {
            // stop where it hit: the server removes it a moment later (or, if the hit was dodged, sends it on)
            setDeltaMovement(Vec3.ZERO);
            setPos(result.getLocation());
            return;
        }
        Entity owner = getOwner();
        // the knife deals it, its thrower caused it (the same order as vanilla's arrows: source(type, arrow, owner))
        DamageSource source = damageSources().source(ModDamageTypes.MADE_IN_HEAVEN_KNIFE, this, owner);
        if (target.hurt(source, damage)) {
            if (StandCombat.livingTarget(target) instanceof LivingEntity living) {
                Bleeding.addStack(living, owner, bleedTicks, ModDamageTypes.KNIFE_BLEEDING);
            }
            // where it went in (the knife itself is gone at once): a stab, a slice or a squelch, for everyone
            level().playSound(null, getX(), getY(), getZ(), ModSounds.MADE_IN_HEAVEN_KNIFE_HIT.next(random),
                    SoundSource.PLAYERS, 1f, 1f);
        }
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        // Sticking in a block sounds like that block (the user's ask): Minecraft's own hit sound for it, as when it's
        // mined (wood like wood, stone like stone), which the arrow code plays as the knife sticks.
        BlockState state = level().getBlockState(result.getBlockPos());
        setSoundEvent(state.getSoundType(level(), result.getBlockPos(), this).getHitSound());
        super.onHitBlock(result);
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.ARROW_HIT; // never heard: onHitBlock puts the block's own sound in first
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Items.IRON_NUGGET);
    }
}
