package com.reg21meme.jojo.stand.madeinheaven;

import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandSounds;
import com.reg21meme.jojo.stand.StandType;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Made in Heaven's basic attack, Rapid Strikes (left click with an empty hand while it is out). It dashes out in front of
 * its user (its front reaching into the second block ahead, {@link #SPOT}) and strikes, one strike every
 * {@code madeInHeavenStrikeCooldownTicks} (0.2 s): a five-hit combo, each strike a different move, tilting a different way
 * (its animations, {@code strike1}..{@code strike5}). The first four deal {@code madeInHeavenStrikeDamage} and push nothing,
 * so the target stays in reach; the fifth rears up and slams down for {@code madeInHeavenFinisherDamage}, knocking the
 * target back, and breaks a guard like the Donut Punch (its own damage type, {@code made_in_heaven_finisher}, is a
 * block breaker; the first four are Stand attacks, which Block stops). Then it rests {@code madeInHeavenStrikeRestTicks} (1 s) before the next combo. It reaches as far as its
 * user's own melee attacks (3 blocks in survival): unlike other Stands, no block further.
 *
 * <p>Everything else is the shared basic attack ({@link StandCombat}): what it hits, holding the button, Block.
 */
public final class RapidStrikes {
    public static final List<String> ANIMATIONS = List.of("strike1", "strike2", "strike3", "strike4", "strike5");
    /** Ticks from a strike's swing to its hit: its animation lands it 0.1 s in. */
    public static final int HIT_DELAY_TICKS = 2;
    /** Ticks from the fifth strike's swing to its hit: it rears up first and slams down 0.25 s in. */
    public static final int FINISHER_HIT_DELAY_TICKS = 5;
    /**
     * Where it dashes to: its origin 1.5 blocks ahead of its user, a little to the right (its model sits behind its
     * origin: the rider about a block ahead of the user, the horse's head about two).
     */
    public static final StandType.Spot SPOT = new StandType.Spot(0.2, 1.5);

    private static final DustParticleOptions SPARK = new DustParticleOptions(rgb(ModColors.RAPID_STRIKES_SPARK), 0.6f);
    private static final DustParticleOptions BURST = new DustParticleOptions(rgb(ModColors.RAPID_STRIKES_SPARK), 1.2f);

    private RapidStrikes() {}

    public static StandType.BasicAttack basicAttack() {
        return new StandType.BasicAttack(ANIMATIONS, ModDamageTypes.MADE_IN_HEAVEN_STRIKE,
                ModCommonConfig.MADE_IN_HEAVEN_STRIKE_DAMAGE::get, ModCommonConfig.MADE_IN_HEAVEN_STRIKE_COOLDOWN::get,
                RapidStrikes::reach, null, null)
                .withHitDelay(HIT_DELAY_TICKS)
                .withSpot(SPOT)
                .withFinisher(new StandType.Finisher(ModCommonConfig.MADE_IN_HEAVEN_FINISHER_DAMAGE::get,
                        FINISHER_HIT_DELAY_TICKS, ModCommonConfig.MADE_IN_HEAVEN_STRIKE_REST::get,
                        ModDamageTypes.MADE_IN_HEAVEN_FINISHER))
                .withOnHit(RapidStrikes::onHit)
                .withMiss(ModSounds.MADE_IN_HEAVEN_STRIKE_MISS);
    }

    /**
     * The sound of strike {@code comboStep}'s hit (the user picked one for each strike, not takes to alternate): strike
     * N plays take N of {@link ModSounds#MADE_IN_HEAVEN_STRIKE_HIT} (round again if there were fewer takes than
     * strikes), the fifth the slam. A strike that hits nothing plays a quiet whoosh instead.
     */
    public static SoundEvent hitSound(int comboStep) {
        if (comboStep == ANIMATIONS.size() - 1) {
            return ModSounds.MADE_IN_HEAVEN_STRIKE_FINISHER.take(0);
        }
        return ModSounds.MADE_IN_HEAVEN_STRIKE_HIT.take(comboStep % ModSounds.MADE_IN_HEAVEN_STRIKE_HIT.size());
    }

    /** As far as the user's own melee attacks (3 blocks in survival), plus {@code madeInHeavenStrikeExtraReach} (0). */
    public static double reach(net.minecraft.world.entity.player.Player user) {
        return user.entityInteractionRange() + ModCommonConfig.MADE_IN_HEAVEN_STRIKE_EXTRA_REACH.get();
    }

    /** Sparks where a strike lands; the fifth also knocks its target back and a little up. */
    static void onHit(ServerPlayer user, Entity target, int comboStep) {
        ServerLevel level = user.serverLevel();
        Vec3 at = target.getBoundingBox().getCenter();
        StandSounds.playForEveryone(target, hitSound(comboStep));
        if (comboStep < ANIMATIONS.size() - 1) {
            level.sendParticles(SPARK, at.x, at.y, at.z, 4, 0.2, 0.2, 0.2, 0.0);
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.1, 0.1, 0.1, 0.4);
            return;
        }
        LivingEntity living = StandCombat.livingTarget(target);
        double strength = ModCommonConfig.MADE_IN_HEAVEN_FINISHER_KNOCKBACK.get();
        if (living != null && strength > 0) {
            // away from the user, like a sword's (the damage type itself pushes nothing)
            living.knockback(strength, user.getX() - living.getX(), user.getZ() - living.getZ());
            living.hurtMarked = true; // a player's own client needs the push sent
        }
        level.sendParticles(BURST, at.x, at.y, at.z, 18, 0.35, 0.35, 0.35, 0.0);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 16, 0.2, 0.2, 0.2, 0.8);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
    }

    private static Vector3f rgb(int colour) {
        return new Vector3f((colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f);
    }
}
