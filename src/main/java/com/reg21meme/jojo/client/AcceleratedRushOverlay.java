package com.reg21meme.jojo.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.joml.Matrix4f;

/**
 * The Accelerated Rush user's screen while they dash about: white speed lines shoot in from every edge (new ones every
 * tick, so they flicker past), the edges glow white, and a white flash goes over everything as they set off and as they
 * come back. Drawn above Epitaph's layer, under the crosshair, hotbar and text.
 */
final class AcceleratedRushOverlay {
    /** Epitaph's soft vignette, tinted white here. */
    private static final ResourceLocation VIGNETTE = CraftingRequiem.id("textures/gui/epitaph/vignette.png");
    private static final int VIGNETTE_TEXELS = 256;
    private static final int LINES = 64;

    private AcceleratedRushOverlay() {}

    static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(CraftingRequiem.id("epitaph"), CraftingRequiem.id("accelerated_rush"), AcceleratedRushOverlay::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float shown = AcceleratedRushClient.ownShown(partialTick);
        float flash = AcceleratedRushClient.ownFlash(partialTick);
        if (shown <= 0.001f && flash <= 0.001f) {
            return;
        }
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        if (shown > 0.001f) {
            drawVignette(graphics, ModColors.ACCELERATED_RUSH_EDGE, 0.65f * shown);
            drawSpeedLines(graphics, shown, AcceleratedRushClient.ownTicks());
        }
        if (flash > 0.001f) {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(),
                    FastColor.ARGB32.color(Math.round(150 * flash), ModColors.ACCELERATED_RUSH_FLASH));
            graphics.flush();
        }

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawVignette(GuiGraphics graphics, int colour, float alpha) {
        Minecraft.getInstance().getTextureManager().getTexture(VIGNETTE).setFilter(true, false); // stretched smooth
        RenderSystem.setShaderColor(FastColor.ARGB32.red(colour) / 255f, FastColor.ARGB32.green(colour) / 255f,
                FastColor.ARGB32.blue(colour) / 255f, Mth.clamp(alpha, 0f, 1f));
        graphics.blit(VIGNETTE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0f, 0f,
                VIGNETTE_TEXELS, VIGNETTE_TEXELS, VIGNETTE_TEXELS, VIGNETTE_TEXELS);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /**
     * Thin white wedges from just past each screen edge toward the middle, which they never reach: wide and bright at
     * the edge, fading to a point. Placed at random again every tick.
     */
    private static void drawSpeedLines(GuiGraphics graphics, float alpha, long tick) {
        float centreX = graphics.guiWidth() / 2f;
        float centreY = graphics.guiHeight() / 2f;
        RandomSource random = RandomSource.create(tick * 0x9E3779B97F4A7C15L + 0x2545F491L);
        Matrix4f pose = graphics.pose().last().pose();
        int colour = ModColors.ACCELERATED_RUSH_LINES;
        int red = FastColor.ARGB32.red(colour);
        int green = FastColor.ARGB32.green(colour);
        int blue = FastColor.ARGB32.blue(colour);

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE); // they glow
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < LINES; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            float dx = Mth.cos(angle);
            float dy = Mth.sin(angle);
            // how far the screen's edge is this way
            float edge = Math.min(Math.abs(dx) < 1.0e-4f ? Float.MAX_VALUE : centreX / Math.abs(dx),
                    Math.abs(dy) < 1.0e-4f ? Float.MAX_VALUE : centreY / Math.abs(dy));
            float outer = edge + 8f;
            float inner = edge * (0.42f + random.nextFloat() * 0.38f);
            float half = 0.6f + random.nextFloat() * 1.9f; // half its width at the edge, in GUI units
            int a = Math.round(255 * alpha * (0.3f + random.nextFloat() * 0.55f));
            float sideX = -dy * half;
            float sideY = dx * half;
            float outX = centreX + dx * outer;
            float outY = centreY + dy * outer;
            buffer.addVertex(pose, outX + sideX, outY + sideY, 0f).setColor(red, green, blue, a);
            buffer.addVertex(pose, outX - sideX, outY - sideY, 0f).setColor(red, green, blue, a);
            buffer.addVertex(pose, centreX + dx * inner, centreY + dy * inner, 0f).setColor(red, green, blue, 0);
        }
        MeshData mesh = buffer.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.defaultBlendFunc();
    }
}
