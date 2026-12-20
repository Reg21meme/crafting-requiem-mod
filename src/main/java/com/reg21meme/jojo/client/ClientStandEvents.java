package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.network.SummonStandPayload;
import com.reg21meme.jojo.stand.StandManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Turns key presses into requests to the server. */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class ClientStandEvents {
    private ClientStandEvents() {}

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ModKeyMappings.SUMMON_STAND.consumeClick()) {
            if (mc.player == null || mc.screen != null) {
                continue;
            }
            if (StandManager.data(mc.player).hasStand()) {
                PacketDistributor.sendToServer(SummonStandPayload.INSTANCE);
            } else {
                mc.player.displayClientMessage(Component.translatable("message.craftingrequiem.no_stand"), true);
            }
        }
    }
}
