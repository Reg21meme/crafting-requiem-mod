package com.reg21meme.jojo.client.book;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import vazkii.patchouli.api.IComponentRenderContext;

/** Drawing for the Stand Compendium's pages: text in the book's fonts, its separator, flat shapes. */
final class BookDraw {
    /** Patchouli's separator line in its book texture (as its pages draw it under a title). */
    private static final int SEPARATOR_U = 140;
    private static final int SEPARATOR_V = 180;
    private static final int SEPARATOR_WIDTH = 110;
    private static final int SEPARATOR_HEIGHT = 3;

    private BookDraw() {}

    static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Text in the book's body font (Patchouli's small, smooth one). */
    static MutableComponent body(Component text, IComponentRenderContext context) {
        return text.copy().withStyle(context.getFont());
    }

    /**
     * Draws text left-aligned at (x, y), in the given style, shrunk (about its left middle) if it is wider than
     * {@code maxWidth}. Returns the width it took.
     */
    static float text(GuiGraphics graphics, Component text, float x, float y, int colour, float maxWidth) {
        Font font = font();
        int width = font.width(text);
        float scale = width > maxWidth ? maxWidth / width : 1f;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y + font.lineHeight * (1f - scale) / 2f, 0);
        graphics.pose().scale(scale, scale, 1f);
        graphics.drawString(font, text, 0, 0, colour, false);
        graphics.pose().popPose();
        return width * scale;
    }

    /** Draws text centred on {@code centreX}, shrunk if it is wider than {@code maxWidth}. */
    static void centred(GuiGraphics graphics, Component text, float centreX, float y, int colour, float maxWidth) {
        float width = Math.min(font().width(text), maxWidth);
        text(graphics, text, centreX - width / 2f, y, colour, maxWidth);
    }

    /** Draws text right-aligned to {@code rightX}, shrunk if it is wider than {@code maxWidth}. */
    static void right(GuiGraphics graphics, Component text, float rightX, float y, int colour, float maxWidth) {
        float width = Math.min(font().width(text), maxWidth);
        text(graphics, text, rightX - width, y, colour, maxWidth);
    }

    /** A page title: centred at the top in the header font, with Patchouli's separator under it. */
    static void title(GuiGraphics graphics, IComponentRenderContext context, Component title, int colour) {
        centred(graphics, title, StandPageComponent.PAGE_WIDTH / 2f, 0, colour, StandPageComponent.PAGE_WIDTH);
        separator(graphics, context, 12);
    }

    static void separator(GuiGraphics graphics, IComponentRenderContext context, int y) {
        RenderSystem.enableBlend();
        graphics.setColor(1f, 1f, 1f, 0.8f);
        graphics.blit(context.getBookTexture(), (StandPageComponent.PAGE_WIDTH - SEPARATOR_WIDTH) / 2, y, SEPARATOR_U,
                SEPARATOR_V, SEPARATOR_WIDTH, SEPARATOR_HEIGHT, 512, 256);
        graphics.setColor(1f, 1f, 1f, 1f);
    }

    /** A filled triangle (either way round). */
    static void triangle(GuiGraphics graphics, Vector2f a, Vector2f b, Vector2f c, int colour) {
        quad(graphics, a, b, c, c, colour);
    }

    /**
     * A filled four-cornered shape, corners in order round it (either way round: flipped to the way the GUI draws, so
     * it isn't culled).
     */
    static void quad(GuiGraphics graphics, Vector2f a, Vector2f b, Vector2f c, Vector2f d, int colour) {
        float cross = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
        if (cross > 0) { // the way fill() goes round is the other way (y points down)
            Vector2f swap = b;
            b = d;
            d = swap;
        }
        Matrix4f matrix = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        for (Vector2f corner : new Vector2f[] {a, b, c, d}) {
            buffer.addVertex(matrix, corner.x, corner.y, 0).setColor(colour);
        }
    }

    /** A filled convex polygon, corners in order round it. */
    static void polygon(GuiGraphics graphics, List<Vector2f> corners, int colour) {
        gradient(graphics, corners, 0f, 1f, colour, colour);
    }

    /**
     * A filled convex polygon, its colour going from {@code topColour} at height {@code top} to {@code bottomColour} at
     * {@code bottom} (drawn as a fan of triangles, each a quad with its last corner twice).
     */
    static void gradient(GuiGraphics graphics, List<Vector2f> corners, float top, float bottom, int topColour, int bottomColour) {
        Matrix4f matrix = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        for (int i = 1; i + 1 < corners.size(); i++) {
            Vector2f a = corners.get(0);
            Vector2f b = corners.get(i);
            Vector2f c = corners.get(i + 1);
            float cross = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
            Vector2f[] triangle = cross > 0 ? new Vector2f[] {a, c, b, b} : new Vector2f[] {a, b, c, c};
            for (Vector2f corner : triangle) {
                float share = bottom > top ? Mth.clamp((corner.y - top) / (bottom - top), 0f, 1f) : 0f;
                buffer.addVertex(matrix, corner.x, corner.y, 0).setColor(FastColor.ARGB32.lerp(share, topColour, bottomColour));
            }
        }
    }

    /** A straight line {@code width} GUI units thick. */
    static void line(GuiGraphics graphics, Vector2f from, Vector2f to, float width, int colour) {
        Vector2f along = new Vector2f(to).sub(from);
        if (along.lengthSquared() < 1e-6f) {
            return;
        }
        Vector2f side = new Vector2f(-along.y, along.x).normalize(width / 2f);
        quad(graphics, new Vector2f(from).add(side), new Vector2f(to).add(side), new Vector2f(to).sub(side),
                new Vector2f(from).sub(side), colour);
    }

    /** The colour with its alpha replaced. */
    static int withAlpha(int colour, int alpha) {
        return (colour & 0x00FFFFFF) | alpha;
    }

    static Style style(IComponentRenderContext context) {
        return context.getFont();
    }
}
