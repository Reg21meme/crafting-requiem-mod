package com.reg21meme.jojo.client.book;

import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.stand.StandTier;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Vector2f;

/**
 * The Stand Compendium's tier looks (the user's ask: anime style, like a gacha game's unit cards): each tier's colours
 * (F blue, D green, C yellow, B orange, A red, S white; {@code ModColors.BOOK_CARD_*}), and its panels: a gradient
 * from light to main inside a dark border, diagonal stripes, a drop shadow. S is pearl white with a rainbow sheen
 * sweeping across it and sparkles twinkling, its ink on the paper going round the rainbow ("mystical"). "All" (a
 * {@code null} tier) is the book's purple under bands of every tier's colour.
 */
final class TierLook {
    /** The stripes: how wide, and how far apart (GUI units, across the diagonal). */
    private static final float STRIPE_WIDTH = 2.5f;
    private static final float STRIPE_GAP = 7f;
    /** S's sheen: seconds between sweeps, how wide its band is. */
    private static final float SHEEN_PERIOD = 2.8f;
    private static final float SHEEN_WIDTH = 14f;
    /** S's ink: seconds to go once round the rainbow. */
    private static final float PRISM_PERIOD = 4f;
    /** How much of the rainbow's colour S's lettering takes (the rest white). */
    private static final float PRISM_PALE = 0.45f;
    /** S's sparkles on a panel: where (share of its width, height) and when (a phase, 0..1). */
    private static final float[][] SPARKLES = {{0.18f, 0.22f, 0f}, {0.82f, 0.3f, 0.35f}, {0.7f, 0.78f, 0.7f}};

    private TierLook() {}

    static float seconds() {
        return (Util.getMillis() % 1_000_000L) / 1000f;
    }

    /** A tier's {light, main, dark}; "All" for {@code null}. */
    static int[] palette(@Nullable StandTier tier) {
        if (tier == null) {
            return ModColors.BOOK_CARD_ALL;
        }
        return switch (tier) {
            case F -> ModColors.BOOK_CARD_F;
            case D -> ModColors.BOOK_CARD_D;
            case C -> ModColors.BOOK_CARD_C;
            case B -> ModColors.BOOK_CARD_B;
            case A -> ModColors.BOOK_CARD_A;
            case S -> ModColors.BOOK_CARD_S;
        };
    }

    /** A tier's colour for text on the paper: S goes round the rainbow. */
    static int ink(StandTier tier) {
        return switch (tier) {
            case F -> ModColors.BOOK_TIER_F;
            case D -> ModColors.BOOK_TIER_D;
            case C -> ModColors.BOOK_TIER_C;
            case B -> ModColors.BOOK_TIER_B;
            case A -> ModColors.BOOK_TIER_A;
            case S -> darker(prism(seconds() / PRISM_PERIOD), 0.82f);
        };
    }

    /** The rainbow at {@code t} (going round once per 1), blended smoothly between its colours. */
    static int prism(float t) {
        int[] colours = ModColors.BOOK_PRISM;
        float at = (t - Mth.floor(t)) * colours.length;
        int from = (int) at;
        return FastColor.ARGB32.lerp(at - from, colours[from % colours.length], colours[(from + 1) % colours.length]);
    }

    static int darker(int colour, float by) {
        return FastColor.ARGB32.color(FastColor.ARGB32.alpha(colour), (int) (FastColor.ARGB32.red(colour) * by),
                (int) (FastColor.ARGB32.green(colour) * by), (int) (FastColor.ARGB32.blue(colour) * by));
    }

    /**
     * A tier's panel: a card, a tab, a banner. A parallelogram from (x, y), {@code w} x {@code h}, its top edge
     * {@code slant} to the right of its bottom one (0 for a box), with a drop shadow, a dark border ({@code border}
     * over it when given: a card under the mouse), a gradient inside, stripes, and S's sheen and sparkles.
     */
    static void panel(GuiGraphics graphics, @Nullable StandTier tier, float x, float y, float w, float h, float slant,
                      @Nullable Integer border) {
        int[] colours = palette(tier);
        BookDraw.polygon(graphics, shape(x + 1.5f, y + 1.5f, w, h, slant), ModColors.BOOK_CARD_SHADOW);
        BookDraw.polygon(graphics, shape(x, y, w, h, slant), border != null ? border : colours[2]);
        List<Vector2f> inside = shape(x + 1, y + 1, w - 2, h - 2, slant * (h - 2) / h);
        BookDraw.gradient(graphics, inside, y + 1, y + h - 1, colours[0], colours[1]);
        float seconds = seconds();
        if (tier == null) {
            allBands(graphics, inside, x, y, w, h);
        }
        stripes(graphics, inside, x, y, w, h, ModColors.BOOK_CARD_STRIPES);
        if (tier == StandTier.S) {
            sheen(graphics, inside, x, y, w, h, seconds);
            for (float[] sparkle : SPARKLES) {
                sparkle(graphics, x + w * sparkle[0], y + h * sparkle[1], Math.min(w, h) * 0.12f, seconds / 1.6f + sparkle[2]);
            }
        }
    }

    /** The parallelogram's corners, round it. */
    static List<Vector2f> shape(float x, float y, float w, float h, float slant) {
        return List.of(new Vector2f(x + slant, y), new Vector2f(x + w, y), new Vector2f(x + w - slant, y + h),
                new Vector2f(x, y + h));
    }

    /** Diagonal bands ("/"), {@code STRIPE_WIDTH} wide every {@code STRIPE_GAP}, cut to the shape. */
    private static void stripes(GuiGraphics graphics, List<Vector2f> inside, float x, float y, float w, float h, int colour) {
        for (float c = x + y; c < x + w + y + h; c += STRIPE_GAP) {
            band(graphics, inside, c, STRIPE_WIDTH, y - 1, y + h + 1, colour);
        }
    }

    /** "All": bands of every tier's colour (F to S) across the purple. */
    private static void allBands(GuiGraphics graphics, List<Vector2f> inside, float x, float y, float w, float h) {
        StandTier[] tiers = StandTier.values();
        float width = 5f;
        int i = 0;
        for (float c = x + y; c < x + w + y + h; c += width * 1.6f, i++) {
            band(graphics, inside, c, width, y - 1, y + h + 1, BookDraw.withAlpha(palette(tiers[i % tiers.length])[1], 0xB0000000));
        }
    }

    /** S's sheen: a rainbow band sweeping across from the left, then a pause. */
    private static void sheen(GuiGraphics graphics, List<Vector2f> inside, float x, float y, float w, float h, float seconds) {
        float progress = (seconds % SHEEN_PERIOD) / SHEEN_PERIOD * 1.6f; // over 1: the pause before the next sweep
        if (progress > 1f) {
            return;
        }
        float start = x + y - SHEEN_WIDTH + progress * (w + h + SHEEN_WIDTH);
        int[] colours = ModColors.BOOK_PRISM;
        float step = SHEEN_WIDTH / colours.length;
        for (int i = 0; i < colours.length; i++) {
            band(graphics, inside, start + i * step, step + 0.2f, y - 1, y + h + 1,
                    BookDraw.withAlpha(colours[i], ModColors.BOOK_CARD_SHEEN_ALPHA));
        }
    }

    /** One diagonal band: where x + y runs from c to c + width, between two heights, cut to the shape. */
    private static void band(GuiGraphics graphics, List<Vector2f> inside, float c, float width, float top, float bottom, int colour) {
        List<Vector2f> band = List.of(new Vector2f(c - top, top), new Vector2f(c + width - top, top),
                new Vector2f(c + width - bottom, bottom), new Vector2f(c - bottom, bottom));
        List<Vector2f> cut = clip(band, inside);
        if (cut.size() >= 3) {
            BookDraw.polygon(graphics, cut, colour);
        }
    }

    /** A four-pointed sparkle at (x, y), twinkling: it grows and shrinks once per 1 of {@code phase}. */
    static void sparkle(GuiGraphics graphics, float x, float y, float size, float phase) {
        float t = phase - Mth.floor(phase);
        float grow = t < 0.5f ? Mth.sin(t * 2f * Mth.PI) : 0f; // out for half the time
        if (grow <= 0.05f) {
            return;
        }
        float r = size * grow;
        float thin = r * 0.22f;
        int colour = ModColors.BOOK_CARD_SPARKLE;
        BookDraw.polygon(graphics, List.of(new Vector2f(x, y - r), new Vector2f(x + thin, y), new Vector2f(x, y + r),
                new Vector2f(x - thin, y)), colour);
        BookDraw.polygon(graphics, List.of(new Vector2f(x - r, y), new Vector2f(x, y - thin), new Vector2f(x + r, y),
                new Vector2f(x, y + thin)), colour);
    }

    /** The part of a polygon inside a convex one (Sutherland-Hodgman), either going round either way. */
    static List<Vector2f> clip(List<Vector2f> subject, List<Vector2f> convex) {
        float turn = 0;
        for (int i = 0; i < convex.size(); i++) {
            Vector2f a = convex.get(i);
            Vector2f b = convex.get((i + 1) % convex.size());
            turn += a.x * b.y - b.x * a.y;
        }
        List<Vector2f> out = new ArrayList<>(subject);
        for (int i = 0; i < convex.size() && !out.isEmpty(); i++) {
            Vector2f a = convex.get(i);
            Vector2f b = convex.get((i + 1) % convex.size());
            List<Vector2f> in = out;
            out = new ArrayList<>();
            for (int j = 0; j < in.size(); j++) {
                Vector2f p = in.get(j);
                Vector2f q = in.get((j + 1) % in.size());
                float sp = side(a, b, p) * Math.signum(turn);
                float sq = side(a, b, q) * Math.signum(turn);
                if (sp >= 0) {
                    out.add(p);
                }
                if ((sp >= 0) != (sq >= 0)) {
                    float t = sp / (sp - sq);
                    out.add(new Vector2f(p).lerp(q, t));
                }
            }
        }
        return out;
    }

    private static float side(Vector2f a, Vector2f b, Vector2f p) {
        return (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x);
    }

    /**
     * A label's {fill, outline} on a tier's panels: white outlined in black, and S's fill a pale rainbow going slowly
     * round (its white panels, their sheen and sparkles are its "mystical"; white outlined in the rainbow was lost on
     * them, and a rainbow halo round the outline filled the font's one-pixel gaps into a block).
     */
    static int[] letter(@Nullable StandTier tier) {
        int fill = tier == StandTier.S
                ? FastColor.ARGB32.lerp(PRISM_PALE, prism(seconds() / PRISM_PERIOD), ModColors.BOOK_CARD_TEXT)
                : ModColors.BOOK_CARD_TEXT;
        return new int[] {fill, ModColors.BOOK_CARD_TEXT_OUTLINE};
    }

    /**
     * Text in white (or {@code colour}) with a black outline all round, like an anime game's labels, at {@code scale},
     * its left edge at x and its top at y. Returns its width.
     */
    static float outlined(GuiGraphics graphics, Component text, float x, float y, int colour, float scale) {
        return outlined(graphics, text, x, y, new int[] {colour, ModColors.BOOK_CARD_TEXT_OUTLINE}, scale);
    }

    /** {@link #outlined} in a {fill, outline} ({@link #letter}). */
    static float outlined(GuiGraphics graphics, Component text, float x, float y, int[] colours, float scale) {
        Font font = BookDraw.font();
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1f);
        font.drawInBatch8xOutline(text.getVisualOrderText(), 0, 0, colours[0], colours[1], graphics.pose().last().pose(),
                graphics.bufferSource(), LightTexture.FULL_BRIGHT);
        graphics.flush();
        graphics.pose().popPose();
        return font.width(text) * scale;
    }

    /** {@link #outlined} centred on {@code centreX}, shrunk to {@code maxWidth} if it is wider at {@code scale}. */
    static void outlinedCentred(GuiGraphics graphics, Component text, float centreX, float y, int colour, float scale, float maxWidth) {
        outlinedCentred(graphics, text, centreX, y, new int[] {colour, ModColors.BOOK_CARD_TEXT_OUTLINE}, scale, maxWidth);
    }

    /** {@link #outlinedCentred} in a {fill, outline} ({@link #letter}). */
    static void outlinedCentred(GuiGraphics graphics, Component text, float centreX, float y, int[] colours, float scale, float maxWidth) {
        float width = BookDraw.font().width(text) * scale;
        float fitted = width > maxWidth ? scale * maxWidth / width : scale;
        float lineHeight = BookDraw.font().lineHeight;
        outlined(graphics, text, centreX - BookDraw.font().width(text) * fitted / 2f, y + lineHeight * (scale - fitted) / 2f,
                colours, fitted);
    }
}
