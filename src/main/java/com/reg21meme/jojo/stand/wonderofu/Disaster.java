package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.entity.CalamityObject;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.stand.Stun;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The big disaster that ends Wonder of U's Flow of Calamity for each of its victims: one that fits where they are,
 * picked at random among those that do, for {@link #damage} (a base plus a share of their max health) with no attacker (like bad luck: the
 * kill goes to the user). Like all of Calamity, nothing in the world changes: what falls is {@link CalamityObject}s that
 * break into particles, the bolts are visual only (and {@code LightningBoltMixin} stops the rest), the ground only looks
 * as if it gives way. Only one of the things that fall deals the damage; the rest are the storm round it.
 */
public enum Disaster {
    /** Dripstone rains down round them, from the ceiling over them (a cave, a roof) or from high in the open sky. */
    DRIPSTONE_STORM(s -> dripstoneFrom(s) != null, Disaster::dripstoneStorm),
    /** Bolts strike them and round them, out of the open sky. */
    LIGHTNING(s -> s.openSky, Disaster::lightning),
    /** Anvils fall on them and round them, with room over their head. */
    ANVILS(s -> BadLuck.dropFrom(s, 4, 12) != null, Disaster::anvils),
    /** The ground under their feet breaks up, and they go down into it. */
    GROUND_GIVES_WAY(s -> s.chaser.onGround() && !s.ground.isAir(), Disaster::groundGivesWay);

    /** How far over their head a ceiling can be for dripstone to fall from it. */
    static final int CEILING_REACH = 12;
    /** Dripstone, anvils or bolts round the one that hits them. */
    static final int AROUND = 6;
    /** Ticks a victim the ground gave way under is stuck in it. */
    static final int STUCK_TICKS = 50;

    private final Predicate<Surroundings> fits;
    private final BiConsumer<ServerPlayer, Surroundings> strike;

    Disaster(Predicate<Surroundings> fits, BiConsumer<ServerPlayer, Surroundings> strike) {
        this.fits = fits;
        this.strike = strike;
    }

    public boolean fits(Surroundings s) {
        return fits.test(s);
    }

    /** {@code user}'s disaster strikes the one {@code s} is round. */
    public void strike(ServerPlayer user, Surroundings s) {
        strike.accept(user, s);
    }

    /** One that fits where they are, at random; the ground giving way if none does. */
    public static Disaster pick(Surroundings s, RandomSource random) {
        List<Disaster> fitting = new ArrayList<>();
        for (Disaster disaster : values()) {
            if (disaster.fits(s)) {
                fitting.add(disaster);
            }
        }
        return fitting.isEmpty() ? GROUND_GIVES_WAY : fitting.get(random.nextInt(fitting.size()));
    }

    /**
     * What a disaster deals {@code victim}: {@code flowOfCalamityDisasterDamage} plus
     * {@code flowOfCalamityDisasterHealthShare} of their own max health, so big foes fall harder (the user's pick: 5
     * hearts + 25%).
     */
    public static double damage(LivingEntity victim) {
        return ModCommonConfig.FLOW_OF_CALAMITY_DISASTER_DAMAGE.get()
                + ModCommonConfig.FLOW_OF_CALAMITY_DISASTER_HEALTH_SHARE.get() * victim.getMaxHealth();
    }

    @Nullable
    private static Vec3 dripstoneFrom(Surroundings s) {
        if (s.ceiling != null && s.ceiling.getY() - s.head.getY() <= CEILING_REACH) {
            return BadLuck.underCeiling(s);
        }
        return s.openSky ? BadLuck.dropFrom(s, 6, 14) : null;
    }

    private static void dripstoneStorm(ServerPlayer user, Surroundings s) {
        Vec3 from = dripstoneFrom(s);
        if (from == null) {
            groundGivesWay(user, s);
            return;
        }
        BlockState tip = Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
                .setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP);
        CalamityObject.spawn(s.level, from, tip, CalamityObject.FALLING, false, s.chaser, target -> {
            Calamity.hurt(user, target, ModDamageTypes.CALAMITY_DRIPSTONE, damage(target));
            sound(s.level, target.position(), SoundEvents.POINTED_DRIPSTONE_LAND, 1.2f, 0.8f);
        });
        around(s, from, tip, s.ceiling != null);
        BlockState dust = s.ceiling != null ? s.ceilingState : Blocks.DRIPSTONE_BLOCK.defaultBlockState();
        particles(s.level, new BlockParticleOption(ParticleTypes.FALLING_DUST, dust), from.add(0, 0.9, 0), 40, 1.5, 0);
        sound(s.level, from, SoundEvents.POINTED_DRIPSTONE_BREAK, 1.5f, 0.7f);
    }

    private static void lightning(ServerPlayer user, Surroundings s) {
        bolt(s.level, s.chaser.position());
        Calamity.hurt(user, s.chaser, ModDamageTypes.CALAMITY_LIGHTNING, damage(s.chaser));
        s.chaser.igniteForSeconds(BadLuck.LIGHTNING_FIRE_SECONDS);
        RandomSource random = s.chaser.getRandom();
        Vec3 middle = s.chaser.position();
        for (int i = 0; i < 3; i++) { // more out of the sky round them, one after another
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = 2.0 + random.nextDouble() * 2.5;
            Vec3 at = middle.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            Calamity.later(s.level, 3 + 4 * i, () -> bolt(s.level, at));
        }
    }

    /** A bolt that only looks like one: no fire, nothing struck, no rod powered (as bad luck's lightning). */
    private static void bolt(ServerLevel level, Vec3 at) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(at.x, at.y, at.z);
            bolt.setVisualOnly(true);
            bolt.addTag(BadLuck.CALAMITY_BOLT);
            level.addFreshEntity(bolt);
        }
    }

    private static void anvils(ServerPlayer user, Surroundings s) {
        Vec3 from = BadLuck.dropFrom(s, 4, 12);
        if (from == null) {
            groundGivesWay(user, s);
            return;
        }
        CalamityObject.spawn(s.level, from, anvil(s.chaser.getRandom()), CalamityObject.FALLING, false, s.chaser, target -> {
            Calamity.hurt(user, target, ModDamageTypes.CALAMITY_ANVIL, damage(target));
            Stun.apply(target, BadLuck.BURIED_TICKS);
            sound(s.level, target.position(), SoundEvents.ANVIL_LAND, 1.2f, 0.8f);
        });
        RandomSource random = s.chaser.getRandom();
        for (int i = 0; i < 2; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            Vec3 at = from.add(Math.cos(angle) * 1.6, random.nextDouble() * 2, Math.sin(angle) * 1.6);
            if (free(s.level, at)) {
                CalamityObject.spawn(s.level, at, anvil(random), CalamityObject.FALLING, false, null, null);
            }
        }
    }

    private static BlockState anvil(RandomSource random) {
        Block[] anvils = {Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL};
        return anvils[random.nextInt(anvils.length)].defaultBlockState()
                .setValue(AnvilBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random));
    }

    private static void groundGivesWay(ServerPlayer user, Surroundings s) {
        LivingEntity chaser = s.chaser;
        BlockPos under = chaser.getOnPos();
        for (BlockPos pos : BlockPos.betweenClosed(under.offset(-1, 0, -1), under.offset(1, 0, 1))) {
            BlockState state = s.level.getBlockState(pos);
            if (!state.isAir()) {
                s.level.levelEvent(2001, pos, Block.getId(state)); // its break sound and particles; it stays
            }
        }
        BlockState ground = s.ground.isAir() ? Blocks.DIRT.defaultBlockState() : s.ground;
        particles(s.level, new BlockParticleOption(ParticleTypes.BLOCK, ground), chaser.position(), 80, 0.8, 0.2);
        s.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, chaser.getX(), chaser.getY(), chaser.getZ(), 6, 0.6, 0.1, 0.6, 0.01);
        sound(s.level, chaser.position(), SoundEvents.GENERIC_EXPLODE.value(), 0.6f, 0.5f);
        sound(s.level, chaser.position(), SoundEvents.GRAVEL_BREAK, 1.5f, 0.5f);
        Calamity.hurt(user, chaser, ModDamageTypes.CALAMITY_GROUND, damage(chaser));
        Stun.apply(chaser, STUCK_TICKS);
        chaser.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, STUCK_TICKS + 40, 2, false, false, true));
        chaser.setDeltaMovement(chaser.getDeltaMovement().multiply(0, 1, 0).add(0, -0.4, 0));
        chaser.hurtMarked = true;
    }

    /** {@link #AROUND} more of {@code state} falling round {@code from} (at the same height under a ceiling). */
    private static void around(Surroundings s, Vec3 from, BlockState state, boolean underCeiling) {
        RandomSource random = s.chaser.getRandom();
        for (int i = 0; i < AROUND; i++) {
            double angle = (i + random.nextDouble() * 0.6) * Math.PI * 2 / AROUND;
            double distance = 1.0 + random.nextDouble() * 1.4;
            Vec3 at = from.add(Math.cos(angle) * distance, underCeiling ? 0 : random.nextDouble() * 3, Math.sin(angle) * distance);
            if (free(s.level, at)) {
                CalamityObject.spawn(s.level, at, state, CalamityObject.FALLING, false, null, null);
            }
        }
    }

    private static boolean free(ServerLevel level, Vec3 at) {
        return level.noCollision(new AABB(at.x - 0.49, at.y, at.z - 0.49, at.x + 0.49, at.y + 0.98, at.z + 0.49));
    }

    private static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }
}
