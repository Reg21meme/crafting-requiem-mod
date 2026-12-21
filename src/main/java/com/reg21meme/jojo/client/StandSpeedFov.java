package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.stand.kingcrimson.TimeErase;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedTime;
import java.util.List;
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
 * Vanilla widens the view with the player's speed, so a Stand's speed boost (Time Erase's 2x, Made in Heaven's 2.5x)
 * would turn it into a fisheye: the field of view stays as it would be without those boosts.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class StandSpeedFov {
    /** The speed modifiers the view ignores (all ADD_MULTIPLIED_TOTAL, see MovementBoosts). */
    private static final List<ResourceLocation> IGNORED = List.of(TimeErase.SPEED_ID, AcceleratedTime.SPEED_ID);

    private StandSpeedFov() {}

    @SubscribeEvent
    static void onComputeFov(ComputeFovModifierEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.getPlayer() != player || player == null) {
            return;
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        float walking = player.getAbilities().getWalkingSpeed();
        if (speed == null || walking == 0f) {
            return;
        }
        double boost = 1.0;
        for (ResourceLocation id : IGNORED) {
            AttributeModifier bonus = speed.getModifier(id);
            if (bonus != null) {
                boost *= 1.0 + bonus.amount();
            }
        }
        if (boost == 1.0) {
            return;
        }
        // vanilla multiplies the view by (speed / walking speed + 1) / 2
        float with = (float) speed.getValue() / walking;
        float without = with / (float) boost;
        event.setNewFovModifier(event.getNewFovModifier() * (without + 1f) / (with + 1f));
    }
}
