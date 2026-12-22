package com.reg21meme.jojo.stand.kingcrimson;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.effect.Bleeding;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModParticles;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.stand.AbilityInput;
import com.reg21meme.jojo.stand.AbilitySlot;
import com.reg21meme.jojo.stand.StandAbilities;
import com.reg21meme.jojo.stand.StandAbility;
import com.reg21meme.jojo.stand.StandCombat;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

/**
 * King Crimson's Donut Punch (Z): it draws its fist back for {@code donutPunchWindupTicks}, then punches
 * straight through what the user is aiming at (like the chop, the mob under their crosshair), reaching
 * {@code donutPunchExtraReach} further than the chop because King Crimson lunges.
 *
 * <ul>
 *   <li>{@code donutPunchDamage} of true damage: armor, Protection, Resistance and shields don't lower it.</li>
 *   <li>A block breaker: it goes through Block and breaks the guard ({@link StandCombat}).</li>
 *   <li>One stack of {@link Bleeding}.</li>
 *   <li>The user's shout as Z is pressed, and the punch's sound only when it hits; everyone nearby hears both.</li>
 * </ul>
 * During the wind-up the user can move, but can't chop, block or use another ability, and pressing Z again
 * does nothing; putting the Stand away cancels it. The cooldown starts at the press; a punch that hits
 * nothing (or is cancelled) gets the shorter {@code donutPunchMissCooldownTicks} instead.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class DonutPunch {
    public static final AbilitySlot SLOT = AbilitySlot.ABILITY_1;
    public static final String ANIMATION = "donut_punch";

    /** Game time each winding-up user's punch lands, by user. Server thread only. */
    private static final Map<UUID, Long> WINDING_UP = new HashMap<>();

    /** The wind-up: on while King Crimson draws its fist back. */
    public static final StandAbility.Toggle TOGGLE = new StandAbility.Toggle() {
        @Override
        public boolean isActive(ServerPlayer player) {
            return WINDING_UP.containsKey(player.getUUID());
        }

        @Override
        public void stop(ServerPlayer player) {
            if (WINDING_UP.remove(player.getUUID()) != null) {
                StandAbilities.setCooldown(player, SLOT, ModCommonConfig.DONUT_PUNCH_MISS_COOLDOWN.get());
            }
        }

        @Override
        public boolean keyStopsIt() {
            return false;
        }

        @Override
        public boolean attackStopsIt() {
            return false;
        }
    };

    private DonutPunch() {}

    /** The ability's action: King Crimson starts drawing its fist back. */
    public static boolean use(ServerPlayer player, StandEntity stand, AbilityInput input) {
        WINDING_UP.put(player.getUUID(), player.level().getGameTime() + ModCommonConfig.DONUT_PUNCH_WINDUP.get());
        stand.playAbility(ANIMATION, true);
        StandSounds.playVoice(player, ModSounds.KING_CRIMSON_DONUT_PUNCH_VOICE); // every press, hit or miss
        StandAbilities.startCooldown(player, SLOT); // a toggle starts its own cooldown
        return true;
    }

    /** How far the Donut Punch reaches for this user: the chop's reach plus the lunge. */
    public static double reach(Player player) {
        double chop = StandManager.getStand(player).flatMap(type -> type.basicAttack())
                .map(attack -> attack.reach().applyAsDouble(player)).orElse(player.entityInteractionRange());
        return chop + ModCommonConfig.DONUT_PUNCH_EXTRA_REACH.get();
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (WINDING_UP.isEmpty()) {
            return;
        }
        for (UUID id : List.copyOf(WINDING_UP.keySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
            if (player == null) {
                WINDING_UP.remove(id); // left mid wind-up
            } else if (player.level().getGameTime() >= WINDING_UP.get(id)) {
                WINDING_UP.remove(id);
                land(player);
            }
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WINDING_UP.remove(event.getEntity().getUUID());
    }

    private static void land(ServerPlayer player) {
        StandEntity stand = StandManager.getSummoned(player);
        if (stand == null || stand.isRetracting() || !player.isAlive()) {
            StandAbilities.setCooldown(player, SLOT, ModCommonConfig.DONUT_PUNCH_MISS_COOLDOWN.get());
            return;
        }
        Entity target = StandCombat.strikeTarget(player, reach(player));
        if (target == null) {
            StandAbilities.setCooldown(player, SLOT, ModCommonConfig.DONUT_PUNCH_MISS_COOLDOWN.get());
            return;
        }
        DamageSource source = StandCombat.standDamage(player, stand, ModDamageTypes.KING_CRIMSON_DONUT_PUNCH);
        // a piece of a big mob (the Ender Dragon's) passes the hit on to the mob, which bleeds
        if (target.hurt(source, ModCommonConfig.DONUT_PUNCH_DAMAGE.get().floatValue())
                && StandCombat.livingTarget(target) instanceof LivingEntity living) {
            Bleeding.addStack(living, player);
            sprayThrough(player, target);
            // follows the user, not the target: a target the punch kills would cut it off as it vanishes
            StandSounds.playForEveryone(player, ModSounds.KING_CRIMSON_DONUT_PUNCH_EFFECT);
        }
    }

    /** Blood bursting out of the target's back, along the punch (an underhand blow: forward and up). Everyone sees it. */
    private static void sprayThrough(ServerPlayer player, Entity target) {
        ServerLevel level = player.serverLevel();
        Vec3 along = target.position().subtract(player.position()).multiply(1, 0, 1);
        along = along.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, player.getYRot()) : along.normalize();
        Vec3 back = target.position().add(along.scale(target.getBbWidth() * 0.5)).add(0, target.getBbHeight() * 0.6, 0);
        int colour = ModColors.DONUT_PUNCH_SPRAY;
        DustParticleOptions spray = new DustParticleOptions(
                new Vector3f((colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f), 1.4f);
        var random = player.getRandom();
        for (int i = 0; i < 24; i++) {
            Vec3 v = along.scale(0.6 + random.nextDouble() * 0.9)
                    .add(random.nextGaussian() * 0.18, random.nextGaussian() * 0.18 + 0.3, random.nextGaussian() * 0.18);
            // count 0: the three spreads are the particle's velocity
            level.sendParticles(spray, back.x, back.y, back.z, 0, v.x, v.y, v.z, 1.0);
        }
        level.sendParticles(ModParticles.BLEED_DRIP.get(), back.x, back.y, back.z, 10, 0.15, 0.2, 0.15, 0.0);
    }
}
