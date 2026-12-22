package com.reg21meme.jojo.effect;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.mixin.LivingEntityAccessor;
import com.reg21meme.jojo.registry.ModAttachments;
import com.reg21meme.jojo.registry.ModDamageTypes;
import com.reg21meme.jojo.registry.ModEffects;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Bleeding, from King Crimson's Donut Punch (a stack of {@code bleedDurationTicks}) and Made in Heaven's knives (a
 * shorter one each, {@code knifeBleedDurationTicks}). Every stack lasts its own time; stacks add up, and every second the mob or player takes {@code bleedDamagePerSecond} for each stack
 * running. Nothing cures it (milk, totems, {@code /effect clear}: the stacks are kept here, and the effect,
 * which is only the icon and the drops of blood, comes straight back). It keeps going through Regeneration,
 * and it ends with death.
 *
 * <p>The damage has no source position, so Block doesn't stop it, and no attacker, so Epitaph can't dodge
 * it; whoever caused the latest stack still gets the kill, and the death message names what it was ("X bled out after
 * Y's Donut Punch", "... Y's knives").
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Bleeding {
    /** Ticks between bleeds. */
    public static final int INTERVAL = 20;
    /** How long a bleed keeps the kill credit for whoever caused it: as long as a real hit does. */
    public static final int KILL_CREDIT_TICKS = 100;

    private Bleeding() {}

    /** Adds one Donut Punch stack of Bleeding to {@code target}, caused by {@code attacker} (if anyone). Server only. */
    public static void addStack(LivingEntity target, @Nullable Entity attacker) {
        addStack(target, attacker, ModCommonConfig.BLEED_DURATION.get(), ModDamageTypes.BLEEDING);
    }

    /**
     * Adds one stack of Bleeding lasting {@code ticks} to {@code target}, caused by {@code attacker} (if anyone); the
     * bleeds are dealt as {@code cause} from now on (the latest stack names the death). Server only.
     */
    public static void addStack(LivingEntity target, @Nullable Entity attacker, int ticks, ResourceKey<DamageType> cause) {
        if (target.level().isClientSide || !target.isAlive() || ticks <= 0) {
            return;
        }
        BleedData data = target.getData(ModAttachments.BLEED);
        long now = target.level().getGameTime();
        if (data.stackEnds.isEmpty()) {
            data.nextBleedAt = now + INTERVAL;
        }
        data.stackEnds.add(now + ticks);
        data.cause = cause;
        if (attacker != null) {
            data.attacker = attacker.getUUID();
        }
        showEffect(target, data, now);
    }

    /** How many stacks of Bleeding the mob or player has (server side). */
    public static int stacks(LivingEntity entity) {
        return entity.hasData(ModAttachments.BLEED) ? entity.getData(ModAttachments.BLEED).stackEnds.size() : 0;
    }

    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide) {
            return;
        }
        if (!entity.hasData(ModAttachments.BLEED)) {
            // the icon is saved with the mob or player, but its stacks aren't: after a reload (a relog, a chunk, a
            // portal) the icon would stay with nothing behind it
            if (entity.hasEffect(ModEffects.BLEEDING)) {
                entity.removeEffect(ModEffects.BLEEDING);
            }
            return;
        }
        BleedData data = entity.getData(ModAttachments.BLEED);
        long now = entity.level().getGameTime();
        if (!entity.isAlive()) {
            entity.removeData(ModAttachments.BLEED);
            return;
        }
        // bleed first, so a stack also bleeds on the tick it runs out: 6 bleeds for a 6 s stack
        if (now >= data.nextBleedAt) {
            data.nextBleedAt = now + INTERVAL;
            bleed(entity, data, (int) data.stackEnds.stream().filter(end -> end >= now).count());
            if (!entity.isAlive()) {
                entity.removeData(ModAttachments.BLEED);
                return;
            }
        }
        int before = data.stackEnds.size();
        data.stackEnds.removeIf(end -> end <= now);
        if (data.stackEnds.isEmpty()) {
            entity.removeData(ModAttachments.BLEED);
            entity.removeEffect(ModEffects.BLEEDING);
        } else if (data.stackEnds.size() != before || !entity.hasEffect(ModEffects.BLEEDING)) {
            showEffect(entity, data, now); // a stack ran out, or something took the effect away
        }
    }

    private static void bleed(LivingEntity entity, BleedData data, int stacks) {
        float amount = (float) (stacks * ModCommonConfig.BLEED_DAMAGE.get());
        if (amount <= 0f) {
            return;
        }
        LivingEntityAccessor hurtState = (LivingEntityAccessor) entity;
        // the kill goes to whoever caused it, though the damage itself has no attacker
        Entity attacker = data.attacker == null ? null : ((ServerLevel) entity.level()).getEntity(data.attacker);
        if (attacker instanceof Player player) {
            entity.setLastHurtByPlayer(player);
            // setLastHurtByPlayer alone would credit them for as long as the target has existed, so a drowning
            // an hour later would still be their kill
            hurtState.craftingrequiem$setLastHurtByPlayerTime(KILL_CREDIT_TICKS);
        } else if (attacker instanceof LivingEntity living) {
            entity.setLastHurtByMob(living);
        }
        // A hurt starts the hurt cooldown and notes its damage, which decide how much of the next real hit gets
        // through; bleeding shouldn't change anyone's attacks, so both are put back as they were.
        int cooldown = entity.invulnerableTime;
        float lastHurt = hurtState.craftingrequiem$getLastHurt();
        entity.hurt(new DamageSource(entity.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(data.cause)), amount);
        entity.invulnerableTime = cooldown;
        hurtState.craftingrequiem$setLastHurt(lastHurt);
    }

    /** The effect icon: "Bleeding N" for N stacks, lasting as long as the longest stack. */
    private static void showEffect(LivingEntity entity, BleedData data, long now) {
        int duration = (int) (data.stackEnds.stream().mapToLong(Long::longValue).max().orElse(now) - now);
        int amplifier = data.stackEnds.size() - 1;
        MobEffectInstance current = entity.getEffect(ModEffects.BLEEDING);
        if (current != null && current.getAmplifier() == amplifier && Math.abs(current.getDuration() - duration) <= 1) {
            return;
        }
        entity.removeEffect(ModEffects.BLEEDING); // adding it again would never lower the level
        entity.addEffect(new MobEffectInstance(ModEffects.BLEEDING, Math.max(1, duration), amplifier, false, true, true));
    }
}
