package com.reg21meme.jojo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.stand.madeinheaven.UniverseReset;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * Universe Reset on this client: the white flash every player sees at the reset (over everything, the hotbar too: the
 * universe has just ended and begun again), and forgetting where projectiles crawl when leaving a world. The racing
 * day itself is the real time (NeoForge's day speed); {@link AcceleratedSkyClient} only smooths it between ticks.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class UniverseResetClient {
    /** Ticks the screen stays all white... */
    private static final int HOLD_TICKS = 6;
    /** ...then fades back over these. */
    private static final int FADE_TICKS = 34;

    /** Ticks since the last flash began; -1 for none showing. */
    private static int flashTicks = -1;

    private UniverseResetClient() {}

    public static void onFlash() {
        flashTicks = 0;
    }

    /** How white the screen is right now (0..1). */
    static float flash(float partialTick) {
        if (flashTicks < 0) {
            return 0f;
        }
        float t = flashTicks + partialTick;
        if (t <= HOLD_TICKS) {
            return 1f;
        }
        float fade = 1f - (t - HOLD_TICKS) / FADE_TICKS;
        return fade <= 0f ? 0f : fade * fade; // eases out
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(CraftingRequiem.id("universe_reset"), UniverseResetClient::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float white = flash(delta.getGameTimeDeltaPartialTick(false));
        if (white <= 0.001f) {
            return;
        }
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(),
                FastColor.ARGB32.color(Mth.clamp(Math.round(255 * white), 0, 255), ModColors.UNIVERSE_RESET_FLASH));
        graphics.flush();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (flashTicks >= 0 && !Minecraft.getInstance().isPaused() && ++flashTicks > HOLD_TICKS + FADE_TICKS) {
            flashTicks = -1;
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        flashTicks = -1;
        UniverseReset.clearClientFields();
    }
}
