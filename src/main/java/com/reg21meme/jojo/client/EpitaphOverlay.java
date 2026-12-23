package com.reg21meme.jojo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze.Gaze;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze.Look;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * Epitaph on the user's screen while it is open: the screen edges pulse red, and Epitaph's face (pixel art, a
 * bigger copy of the one on King Crimson's forehead) sits at the top of the screen inside a ring of pixels that
 * runs down with the time left. Its pupils are 2x2 blocks that jump whole pixels to where it looks
 * ({@link com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze}). One texel is one GUI unit, drawn without smoothing
 * at whole GUI units, so the pixels stay square and crisp at every GUI scale. When it dodges, the edges flash.
 * Drawn just above the vignette, under the crosshair, hotbar and text. The pictures come from
 * {@code tools/epitaph_hud/make_epitaph_hud.py}.
 */
final class EpitaphOverlay {
    private static final ResourceLocation FACE = texture("face");
    /** The face again, with see-through eye holes, drawn over the pupils so they stay inside the eyes. */
    private static final ResourceLocation FACE_TOP = texture("face_top");
    private static final ResourceLocation PUPIL = texture("pupil");
    private static final ResourceLocation VIGNETTE = texture("vignette");

    // The face picture's layout, in its own texels (= GUI units); make_epitaph_hud.py draws it to these numbers.
    private static final int FACE_TEXELS = 40;
    private static final int PUPIL_TEXELS = 2;
    private static final int VIGNETTE_TEXELS = 256;
    /** The eyes' centres (pixel corners): this far either side of the middle, and this far down. */
    private static final int EYE_X = 8;
    private static final int EYE_Y = 17;

    // On the screen, in GUI units: the ring round the face (the script's RING_* numbers).
    private static final int TOP_GAP = 4;
    private static final int RING_INNER = 21;
    private static final int RING_OUTER = 24;
    private static final int RING_SEGMENTS = 16;
    /** Pixels of gap at the start of each segment. */
    private static final float RING_GAP = 1f;
    /** Edge pulses per second. */
    private static final float PULSE_RATE = 1.1f;

    /** The ring of pixels round the face: lit for the time left, from the top going clockwise. */
    private static final PixelRing RING = new PixelRing(RING_INNER, RING_OUTER, RING_SEGMENTS, RING_GAP);

    private EpitaphOverlay() {}

    private static ResourceLocation texture(String name) {
        return CraftingRequiem.id("textures/gui/epitaph/" + name + ".png");
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(CraftingRequiem.id("time_erase_edge"), CraftingRequiem.id("epitaph"), EpitaphOverlay::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float shown = EpitaphClient.shown(partialTick);
        float flash = EpitaphClient.flash(partialTick);
        if (shown <= 0.001f && flash <= 0.001f) {
            return;
        }
        double ticks = EpitaphClient.ticks(partialTick);
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        float pulse = 0.5f + 0.5f * Mth.sin((float) (ticks / 20.0 * PULSE_RATE * Mth.TWO_PI));
        drawVignette(graphics, ModColors.EPITAPH_PULSE, shown * (0.30f + 0.22f * pulse));
        if (flash > 0f) {
            drawVignette(graphics, ModColors.EPITAPH_FLASH, Math.min(1f, 0.9f * flash));
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(),
                    FastColor.ARGB32.color(Math.round(48 * flash), ModColors.EPITAPH_FLASH));
            graphics.flush();
        }
        if (shown > 0.001f) {
            int left = graphics.guiWidth() / 2 - FACE_TEXELS / 2;
            int top = TOP_GAP + RING_OUTER - FACE_TEXELS / 2;
            RING.draw(graphics, left + FACE_TEXELS / 2, top + FACE_TEXELS / 2, shown, EpitaphClient.timeLeft(partialTick),
                    ModColors.EPITAPH_RING_EDGE, ModColors.EPITAPH_RING_LEFT, ModColors.EPITAPH_RING_GONE);
            drawFace(graphics, left, top, shown, EpitaphClient.gaze(partialTick));
        }

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawVignette(GuiGraphics graphics, int colour, float alpha) {
        if (alpha <= 0.001f) {
            return;
        }
        Minecraft.getInstance().getTextureManager().getTexture(VIGNETTE).setFilter(true, false); // stretched smooth
        RenderSystem.setShaderColor(FastColor.ARGB32.red(colour) / 255f, FastColor.ARGB32.green(colour) / 255f,
                FastColor.ARGB32.blue(colour) / 255f, Mth.clamp(alpha, 0f, 1f));
        graphics.blit(VIGNETTE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0f, 0f,
                VIGNETTE_TEXELS, VIGNETTE_TEXELS, VIGNETTE_TEXELS, VIGNETTE_TEXELS);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /**
     * The face: the picture, the pupils where the eyes look, then the picture's top over them. While the eyes move
     * from one look to the next, each pupil glides along the line between its two spots a whole pixel at a time
     * (the pixel nearest the eased point), so the face stays crisp pixel art.
     */
    private static void drawFace(GuiGraphics graphics, int left, int top, float alpha, Gaze gaze) {
        Minecraft mc = Minecraft.getInstance();
        for (ResourceLocation texture : new ResourceLocation[] {FACE, FACE_TOP, PUPIL}) {
            mc.getTextureManager().getTexture(texture).setFilter(false, false); // pixel art: no smoothing
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        graphics.blit(FACE, left, top, 0f, 0f, FACE_TEXELS, FACE_TEXELS, FACE_TEXELS, FACE_TEXELS);
        for (boolean leftEye : new boolean[] {true, false}) {
            int offsetX = Math.round(gaze.lerp(look -> pupilOffset(look, leftEye)[0]));
            int offsetY = Math.round(gaze.lerp(look -> pupilOffset(look, leftEye)[1]));
            int eyeX = left + FACE_TEXELS / 2 + (leftEye ? -EYE_X : EYE_X);
            int eyeY = top + EYE_Y;
            graphics.blit(PUPIL, eyeX + offsetX - PUPIL_TEXELS / 2, eyeY + offsetY - PUPIL_TEXELS / 2, 0f, 0f,
                    PUPIL_TEXELS, PUPIL_TEXELS, PUPIL_TEXELS, PUPIL_TEXELS);
        }
        graphics.blit(FACE_TOP, left, top, 0f, 0f, FACE_TEXELS, FACE_TEXELS, FACE_TEXELS, FACE_TEXELS);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /**
     * Where a pupil's centre goes for a look, in whole pixels from its eye's centre (x right, y down): the
     * script's PUPIL_OFFSETS, for the eye on the viewer's left; the other eye is its mirror image. Looking up,
     * both pupils go up against the lid shadow; it slopes down toward the middle, so the inner one is lower.
     */
    private static int[] pupilOffset(Look look, boolean leftEye) {
        Look asLeft = leftEye ? look : switch (look) {
            case UP_LEFT -> Look.UP_RIGHT;
            case UP_RIGHT -> Look.UP_LEFT;
            case DOWN_LEFT -> Look.DOWN_RIGHT;
            case DOWN_RIGHT -> Look.DOWN_LEFT;
            case GLARE -> Look.GLARE;
        };
        int[] offset = switch (asLeft) {
            case GLARE -> new int[] {1, 2}; // low and inward
            case UP_LEFT -> new int[] {-2, -2};
            case UP_RIGHT -> new int[] {2, 0};
            case DOWN_RIGHT -> new int[] {2, 3};
            case DOWN_LEFT -> new int[] {-2, 3};
        };
        return leftEye ? offset : new int[] {-offset[0], offset[1]};
    }
}
