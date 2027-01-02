package com.reg21meme.jojo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.network.FlowOfCalamityPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * Wonder of U's Flow of Calamity on its user's screen ({@link FlowOfCalamityPayload}): the edges pulse a dark red
 * (Epitaph's soft vignette, tinted), slowly at first and faster as the end nears, and flare up as the disasters strike.
 * Only its user sees it. Drawn above Epitaph's layer.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class FlowOfCalamityClient {
    private static final ResourceLocation VIGNETTE = CraftingRequiem.id("textures/gui/epitaph/vignette.png");
    private static final int VIGNETTE_TEXELS = 256;
    /** Ticks it takes to come and to go. */
    static final int FADE_TICKS = 10;
    static final int GO_TICKS = 20;
    /** Ticks the disasters' flare takes to fade. */
    static final int FLARE_TICKS = 24;
    /** The pulse's length at the start and by the end (ticks). */
    static final float PULSE_START = 30f;
    static final float PULSE_END = 8f;

    /** Ticks since it started, and how long it runs; -1 while it isn't on. */
    private static int age = -1;
    private static int length;
    /** Ticks since it ended (fading out); -1 while it runs or is gone. */
    private static int going = -1;
    /** Ticks since the disasters struck; -1 for none. */
    private static int flare = -1;
    /** Where the pulse is, in turns (carried on tick by tick, so a faster pulse doesn't jump). */
    private static float phase;
    private static float phaseO;

    private FlowOfCalamityClient() {}

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(CraftingRequiem.id("epitaph"), CraftingRequiem.id("flow_of_calamity"), FlowOfCalamityClient::render);
    }

    public static void onPayload(FlowOfCalamityPayload payload) {
        if (payload.ticks() > 0) {
            age = going >= 0 ? Math.round(FADE_TICKS * shown(0f)) : 0; // back before it had faded out: from where it was
            length = payload.ticks();
            going = -1;
        } else if (age >= 0) {
            going = 0;
            if (payload.disasters()) {
                flare = 0;
            }
        }
    }

    /** How much of the pulse shows (0..1). */
    private static float shown(float partialTick) {
        if (age < 0) {
            return 0f;
        }
        float in = Math.min(1f, (age + partialTick) / FADE_TICKS);
        float out = going < 0 ? 1f : Math.max(0f, 1f - (going + partialTick) / GO_TICKS);
        return in * out;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (age < 0 && flare < 0 || Minecraft.getInstance().isPaused()) {
            return;
        }
        if (age >= 0) {
            float progress = length <= 0 ? 1f : Mth.clamp((float) age / length, 0f, 1f);
            phaseO = phase;
            phase += 1f / Mth.lerp(progress, PULSE_START, PULSE_END);
            age++;
            if (going >= 0 && ++going > GO_TICKS) {
                age = -1;
                going = -1;
            } else if (going < 0 && age > length + 40) { // the end never came
                going = 0;
            }
        }
        if (flare >= 0 && ++flare > FLARE_TICKS) {
            flare = -1;
        }
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float shown = shown(partialTick);
        float flared = flare < 0 ? 0f : Math.max(0f, 1f - (flare + partialTick) / FLARE_TICKS);
        if (shown <= 0.001f && flared <= 0.001f) {
            return;
        }
        float pulse = 0.5f + 0.5f * Mth.sin(Mth.lerp(partialTick, phaseO, phase) * Mth.TWO_PI);
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        if (shown > 0.001f) {
            vignette(graphics, ModColors.FLOW_OF_CALAMITY_EDGE, shown * (0.6f + 0.35f * pulse)); // plain even at its faintest
        }
        if (flared > 0.001f) {
            vignette(graphics, ModColors.FLOW_OF_CALAMITY_FLASH, flared);
            vignette(graphics, ModColors.FLOW_OF_CALAMITY_FLASH, flared * 0.6f);
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void vignette(GuiGraphics graphics, int colour, float alpha) {
        Minecraft.getInstance().getTextureManager().getTexture(VIGNETTE).setFilter(true, false); // stretched smooth
        RenderSystem.setShaderColor(FastColor.ARGB32.red(colour) / 255f, FastColor.ARGB32.green(colour) / 255f,
                FastColor.ARGB32.blue(colour) / 255f, Mth.clamp(alpha, 0f, 1f));
        graphics.blit(VIGNETTE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0f, 0f,
                VIGNETTE_TEXELS, VIGNETTE_TEXELS, VIGNETTE_TEXELS, VIGNETTE_TEXELS);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        age = -1;
        going = -1;
        flare = -1;
    }
}
