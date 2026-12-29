package com.reg21meme.jojo.entity;

import com.reg21meme.jojo.CraftingRequiem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Records every hit a {@link TrainingDummy} takes, then takes the damage away, so it never loses health. */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class TrainingDummyEvents {
    private TrainingDummyEvents() {}

    /**
     * Last of all (after armor, Protection, Resistance, and anything else that changes the damage, like Universe
     * Reset's cap): what would come off its health is the hit's damage. Before armor is that plus what armor,
     * Protection and Resistance took off.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void recordHit(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof TrainingDummy dummy) || dummy.level().isClientSide) {
            return;
        }
        DamageContainer container = event.getContainer();
        float damage = event.getNewDamage();
        float beforeArmor = damage + container.getReduction(DamageContainer.Reduction.ARMOR)
                + container.getReduction(DamageContainer.Reduction.ENCHANTMENTS)
                + container.getReduction(DamageContainer.Reduction.MOB_EFFECTS);
        dummy.recordHit(event.getSource(), damage, beforeArmor);
        event.setNewDamage(0);
    }
}
