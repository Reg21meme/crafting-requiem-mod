package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.stand.Stun;
import com.reg21meme.jojo.stand.kingcrimson.TimeErase;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedRush;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedTime;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;

/**
 * Vanilla widens the view with the player's speed (and narrows it when they are slowed), so a Stand's speed boost
 * (Time Erase's 2x, Made in Heaven's 2.5x) would turn it into a fisheye, and being held in place (Accelerated Rush's
 * user, a stun) would zoom it right in: the field of view stays as it would be without those modifiers.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class StandSpeedFov {
    /** The speed modifiers the view ignores (all ADD_MULTIPLIED_TOTAL, see MovementBoosts). */
    private static final Set<ResourceLocation> IGNORED = Set.of(TimeErase.SPEED_ID, AcceleratedTime.SPEED_ID,
            AcceleratedRush.HOLD_SPEED_ID, Stun.SPEED_ID, UniverseReset.SLOW_ID);

    private StandSpeedFov() {}

    @SubscribeEvent
    static void onComputeFov(ComputeFovModifierEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.getPlayer() != player || player == null) {
            return;
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        float walking = player.getAbilities().getWalkingSpeed();
        if (speed == null || walking == 0f || speed.getModifiers().stream().noneMatch(m -> IGNORED.contains(m.id()))) {
            return;
        }
        // vanilla multiplies the view by (speed / walking speed + 1) / 2
        double with = speed.getValue() / walking;
        double without = valueWithout(speed) / walking;
        event.setNewFovModifier(event.getNewFovModifier() * (float) ((without + 1) / (with + 1)));
    }

    /** The attribute's value worked out the way vanilla does, leaving out the ignored modifiers. */
    private static double valueWithout(AttributeInstance attribute) {
        double base = attribute.getBaseValue();
        double added = 0;
        double multipliedBase = 0;
        double multipliedTotal = 1;
        for (AttributeModifier modifier : attribute.getModifiers()) {
            if (IGNORED.contains(modifier.id())) {
                continue;
            }
            switch (modifier.operation()) {
                case ADD_VALUE -> added += modifier.amount();
                case ADD_MULTIPLIED_BASE -> multipliedBase += modifier.amount();
                case ADD_MULTIPLIED_TOTAL -> multipliedTotal *= 1 + modifier.amount();
            }
        }
        double value = base + added;
        return attribute.getAttribute().value().sanitizeValue((value + value * multipliedBase) * multipliedTotal);
    }
}
