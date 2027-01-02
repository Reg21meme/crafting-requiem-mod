package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.network.AkefuStepPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Wonder of U's Akefu Step, on the clients of the players its user is hidden from ({@link AkefuStepPayload}): the user and
 * their Stand aren't drawn at all (model, armor, held items, name tag, shadow, glow), through
 * {@code mixin.EntityRenderDispatcherMixin}. The user's own client is never told, so they always see themselves.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class AkefuStepClient {
    /** Ticks past the end the server gave before a user is drawn again anyway (in case the end never comes). */
    private static final int SLACK_TICKS = 20;

    /** The users hidden from this client, and the game time to draw them again by at the latest. */
    private static final Map<UUID, Long> HIDDEN = new HashMap<>();

    private AkefuStepClient() {}

    public static void onPayload(AkefuStepPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (payload.ticks() <= 0 || mc.level == null) {
            HIDDEN.remove(payload.user());
        } else {
            HIDDEN.put(payload.user(), mc.level.getGameTime() + payload.ticks() + SLACK_TICKS);
        }
    }

    /** Whether this client must not draw {@code entity}: a user hidden from it, or their Stand. */
    public static boolean hides(Entity entity) {
        if (HIDDEN.isEmpty()) {
            return false;
        }
        Entity person = entity instanceof StandEntity stand ? stand.getOwner() : entity;
        return person instanceof Player player && player != Minecraft.getInstance().player
                && HIDDEN.containsKey(player.getUUID());
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!HIDDEN.isEmpty() && mc.level != null) {
            long now = mc.level.getGameTime();
            HIDDEN.values().removeIf(until -> now > until);
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HIDDEN.clear();
    }
}
