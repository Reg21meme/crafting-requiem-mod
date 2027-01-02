package com.reg21meme.jojo.stand.wonderofu;

import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandSounds;
import com.reg21meme.jojo.stand.StandType;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Wonder of U's basic attack, Cane Strikes (left click with an empty hand while it is out): a three-blow combo with its
 * cane (its animations, {@code cane1}..{@code cane3}). The first, a cut from its upper left down across to its right,
 * and the second, a fencer's thrust, deal {@code wonderOfUCaneDamage}; the third, the finisher, is a two-handed swing
 * like a batter's: it hits later ({@link #FINISHER_HIT_DELAY_TICKS}) for {@code wonderOfUCaneFinisherDamage} and knocks
 * the target back, and the next combo waits {@code wonderOfUCaneRestTicks} after it lands. Every blow is a Stand attack
 * (Block stops it); none breaks a guard. It reaches like King Crimson's chop, a block past its user's own reach.
 *
 * <p>Everything else is the shared basic attack ({@link StandCombat}): what it hits, holding the button, Block.
 */
public final class CaneStrikes {
    public static final List<String> ANIMATIONS = List.of("cane1", "cane2", "cane3");
    /** Ticks from the finisher's swing to its hit: it winds up by its shoulder first and swings through 0.25 s in. */
    public static final int FINISHER_HIT_DELAY_TICKS = 5;

    private CaneStrikes() {}

    public static StandType.BasicAttack basicAttack() {
        return new StandType.BasicAttack(ANIMATIONS, ModDamageTypes.WONDER_OF_U_CANE,
                ModCommonConfig.WONDER_OF_U_CANE_DAMAGE::get, ModCommonConfig.WONDER_OF_U_CANE_COOLDOWN::get,
                CaneStrikes::reach, ModSounds.WONDER_OF_U_CANE_SWING, null)
                .withFinisher(new StandType.Finisher(ModCommonConfig.WONDER_OF_U_CANE_FINISHER_DAMAGE::get,
                        FINISHER_HIT_DELAY_TICKS, ModCommonConfig.WONDER_OF_U_CANE_REST::get, null))
                .withOnHit(CaneStrikes::onHit);
    }

    /** A block past the user's own melee reach, like every Stand's, plus {@code wonderOfUCaneExtraReach} (0.5: the cane's length). */
    public static double reach(net.minecraft.world.entity.player.Player user) {
        return StandCombat.standReach(user) + ModCommonConfig.WONDER_OF_U_CANE_EXTRA_REACH.get();
    }

    /** A wooden crack where a blow lands; the finisher's is heavier, and knocks its target back and a little up. */
    static void onHit(ServerPlayer user, Entity target, int comboStep) {
        ServerLevel level = user.serverLevel();
        Vec3 at = target.getBoundingBox().getCenter();
        if (comboStep < ANIMATIONS.size() - 1) {
            StandSounds.playForEveryone(target, ModSounds.WONDER_OF_U_CANE_HIT);
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.15, 0.15, 0.15, 0.35);
            return;
        }
        StandSounds.playForEveryone(target, ModSounds.WONDER_OF_U_CANE_FINISHER);
        LivingEntity living = StandCombat.livingTarget(target);
        double strength = ModCommonConfig.WONDER_OF_U_CANE_FINISHER_KNOCKBACK.get();
        if (living != null && strength > 0) {
            // away from the user, like a sword's (the damage type itself pushes nothing)
            living.knockback(strength, user.getX() - living.getX(), user.getZ() - living.getZ());
            living.hurtMarked = true; // a player's own client needs the push sent
        }
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 14, 0.2, 0.2, 0.2, 0.7);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
    }
}
