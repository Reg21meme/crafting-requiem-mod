package com.reg21meme.jojo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;

/**
 * King Crimson's pink aura on the screen, for Time Erase: a jagged band that sweeps across the whole screen
 * from left to right ({@link TimeEraseClient#sweep}), and the thin flickering border left on the edges while
 * it lasts ({@link TimeEraseClient#borderCoverage}). Like King Crimson's own aura: hot pink with dark
 * speckles and sharp tongues that flicker. It's drawn just above the vignette, under the crosshair, hotbar
 * and text, so it never covers any of them.
 */
final class TimeEraseOverlay {
    private TimeEraseOverlay() {}

    static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, CraftingRequiem.id("time_erase_edge"), TimeEraseOverlay::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float coverage = TimeEraseClient.borderCoverage(partialTick);
        float sweep = TimeEraseClient.sweep(partialTick);
        ShaderInstance shader = TimeEraseShaders.edgeShader();
        if ((coverage <= 0.001f && sweep < 0f) || shader == null) {
            return;
        }
        float time = TimeEraseClient.seconds(partialTick);
        coverage *= 1f + 0.12f * Mth.sin(time * 23f) * Mth.sin(time * 7f); // a nervous flicker
        // the band's leading and trailing edges, in screen widths from the left (off screen when there's none)
        float lead = -10f;
        float trail = -10f;
        if (sweep >= 0f) {
            float eased = Mth.lerp(0.5f, sweep, TimeEraseClient.ease(sweep));
            lead = eased * (1f + TimeEraseClient.SWEEP_WIDTH);
            trail = lead - TimeEraseClient.SWEEP_WIDTH;
        }
        Minecraft mc = Minecraft.getInstance();
        graphics.flush();
        shader.safeGetUniform("Time").set(time);
        shader.safeGetUniform("Coverage").set(coverage);
        shader.safeGetUniform("Sweep").set(lead, trail);
        shader.safeGetUniform("ScreenSize").set((float) mc.getWindow().getWidth(), (float) mc.getWindow().getHeight());
        TimeEraseWorldRenderer.setColour(shader, "RootColor", ModColors.TIME_ERASE_AURA_ROOT);
        TimeEraseWorldRenderer.setColour(shader, "HotColor", ModColors.TIME_ERASE_AURA_HOT);
        TimeEraseWorldRenderer.setColour(shader, "TipColor", ModColors.TIME_ERASE_AURA_TIP);
        TimeEraseWorldRenderer.setColour(shader, "SpeckleColor", ModColors.TIME_ERASE_AURA_SPECKLE);
        RenderSystem.setShader(() -> shader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        Matrix4f pose = graphics.pose().last().pose();
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(pose, 0, 0, 0).setUv(0f, 1f);
        quad.addVertex(pose, 0, h, 0).setUv(0f, 0f);
        quad.addVertex(pose, w, h, 0).setUv(1f, 0f);
        quad.addVertex(pose, w, 0, 0).setUv(1f, 1f);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }
}
