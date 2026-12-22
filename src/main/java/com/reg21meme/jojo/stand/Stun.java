package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.CraftingRequiem;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A short stun (Made in Heaven's Accelerated Rush): the stunned mob or player can't walk, jump or attack, a mob stops
 * where it is, and a player can't chop or use their Stand's abilities. Stunning again starts it over (it never gets
 * shorter). Done with transient attribute modifiers, so nothing is saved and there are no particles. Server only.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class Stun {
    public static final ResourceLocation SPEED_ID = CraftingRequiem.id("stun_speed");
    public static final ResourceLocation JUMP_ID = CraftingRequiem.id("stun_jump");

    /** Game time each stunned entity is free again. Server thread only. */
    private static final Map<LivingEntity, Long> UNTIL = new IdentityHashMap<>();

    private Stun() {}

    /** Stuns {@code entity} for {@code ticks} from now (or longer, if it already was). */
    public static void apply(LivingEntity entity, int ticks) {
        if (ticks <= 0 || entity.level().isClientSide()) {
            return;
        }
        UNTIL.merge(entity, entity.level().getGameTime() + ticks, Math::max);
        MovementBoosts.hold(entity, SPEED_ID, JUMP_ID);
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
        }
    }

    public static boolean isStunned(Entity entity) {
        Long until = UNTIL.isEmpty() ? null : UNTIL.get(entity);
        return until != null && entity.level().getGameTime() < until;
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        for (Iterator<Map.Entry<LivingEntity, Long>> it = UNTIL.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<LivingEntity, Long> entry = it.next();
            LivingEntity entity = entry.getKey();
            if (entity.isRemoved() || !entity.isAlive() || entity.level().getGameTime() >= entry.getValue()) {
                MovementBoosts.remove(entity, SPEED_ID, JUMP_ID);
                it.remove();
            } else if (entity instanceof Mob mob) {
                mob.getNavigation().stop(); // its goals would set off again
            }
        }
    }

    /** A stunned mob or player hurts nothing (its arrows on the way included). */
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && isStunned(attacker)) {
            event.setCanceled(true);
        }
    }

    /** A stunned player can't swing at anything. */
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (!event.getEntity().level().isClientSide() && isStunned(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        UNTIL.clear();
    }
}
