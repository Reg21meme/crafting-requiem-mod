package com.reg21meme.jojo.client.book;

import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.stand.StandTier;
import com.reg21meme.jojo.stand.StandType;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Vector2f;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.IVariable;

/**
 * A Stand's stat card in the Stand Compendium, like the ones in the original story: a hexagon with a spoke for each of
 * its six stats (Power at the top, then clockwise Speed, Range, Durability, Precision and Potential), rings from E at
 * the middle to A at the edge, and the Stand's shape filled in its tier's colour. An unknown stat ("?") keeps shifting
 * between E and A; an unlimited one ("∞") reaches past the edge. Each spoke is labelled with its stat and grade.
 *
 * <p>From the template's JSON: {@code stats}, six grades in that order, e.g. "A,A,E,?,?,?" (King Crimson's), and
 * {@code silhouette}: "true" on a Stand the player never had, whose card is all "?" in the shadow's colour (its tier's
 * colour would give its tier away).
 */
public class StandStatsComponent extends StandPageComponent {
    private static final String[] STATS = {"power", "speed", "range", "durability", "precision", "potential"};
    private static final int CENTRE_Y = 76;
    private static final float RADIUS = 31f;
    /** Grades A..E as rings: E is the first ring out from the middle, A the edge. */
    private static final int RINGS = 5;
    /** How far past the edge an unlimited stat reaches, and how much it breathes in and out (short of the labels). */
    private static final float INFINITE = 1.07f;
    private static final float INFINITE_PULSE = 0.03f;
    /** An unknown stat's slow wander between E and A (radians a second), each spoke out of step with the others. */
    private static final float UNKNOWN_SPEED = 1.3f;
    /** The labels' gap from the hexagon's corners. */
    private static final float LABEL_GAP = 4f;
    private static final float LINE = 0.75f;
    private static final float OUTLINE = 1.25f;
    private static final int FOOTNOTE_Y = 140;

    String stats = "#stats";
    String silhouette = "#silhouette";

    private transient String[] grades = {"?", "?", "?", "?", "?", "?"};
    private transient boolean unknown;

    @Override
    void readVariables(UnaryOperator<IVariable> lookup) {
        unknown = Boolean.parseBoolean(text(lookup, silhouette, "false"));
        String[] read = text(lookup, stats, "").split(",");
        for (int i = 0; i < grades.length && i < read.length; i++) {
            grades[i] = read[i].trim();
        }
    }

    @Override
    void draw(GuiGraphics graphics, IComponentRenderContext context, StandType type, float partialTick, int mouseX, int mouseY) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        BookDraw.title(graphics, context, Component.translatable("book.craftingrequiem.stats"), context.getHeaderColor());
        Vector2f centre = new Vector2f(PAGE_WIDTH / 2f, CENTRE_Y);

        // the rings and spokes
        for (int ring = 1; ring <= RINGS; ring++) {
            float radius = RADIUS * ring / RINGS;
            for (int i = 0; i < 6; i++) {
                BookDraw.line(graphics, corner(centre, i, radius), corner(centre, i + 1, radius), LINE, ModColors.BOOK_STAT_GRID);
            }
        }
        for (int i = 0; i < 6; i++) {
            BookDraw.line(graphics, centre, corner(centre, i, RADIUS), LINE, ModColors.BOOK_STAT_GRID);
        }

        // the Stand's shape: filled see-through, then outlined
        float seconds = (Util.getMillis() % 1_000_000L) / 1000f;
        Vector2f[] points = new Vector2f[6];
        for (int i = 0; i < 6; i++) {
            points[i] = corner(centre, i, RADIUS * reach(grades[i], i, seconds));
        }
        int colour = unknown ? ModColors.BOOK_SILHOUETTE : CompendiumClient.colour(type.tier());
        int fill = BookDraw.withAlpha(colour, ModColors.BOOK_STAT_FILL_ALPHA);
        for (int i = 0; i < 6; i++) {
            BookDraw.triangle(graphics, centre, points[i], points[(i + 1) % 6], fill);
        }
        for (int i = 0; i < 6; i++) {
            BookDraw.line(graphics, points[i], points[(i + 1) % 6], OUTLINE, colour);
        }
        graphics.flush();

        // the labels: the stat, and its grade under it
        for (int i = 0; i < 6; i++) {
            label(graphics, context, centre, i);
        }
        String footnote = unknown ? "book.craftingrequiem.stats.unknown" : "book.craftingrequiem.stats.footnote";
        BookDraw.centred(graphics, BookDraw.body(Component.translatable(footnote), context)
                .withStyle(ChatFormatting.ITALIC), PAGE_WIDTH / 2f, FOOTNOTE_Y, ModColors.BOOK_SOFT_TEXT, PAGE_WIDTH);
        graphics.pose().popPose();
    }

    /** How far out (0..1 of the edge) a grade reaches: A the edge, E the first ring; "?" wanders, "∞" goes past. */
    private static float reach(String grade, int spoke, float seconds) {
        return switch (grade) {
            case "A" -> 1f;
            case "B" -> 0.8f;
            case "C" -> 0.6f;
            case "D" -> 0.4f;
            case "E" -> 0.2f;
            case "∞" -> INFINITE + INFINITE_PULSE * Mth.sin(seconds * 2f);
            default -> 0.6f + 0.4f * Mth.sin(seconds * UNKNOWN_SPEED + spoke * 2.1f);
        };
    }

    /** A grade's colour: A to E like the tiers (E as F), ∞ as S, ? as small print. */
    private static int gradeColour(String grade) {
        return switch (grade) {
            case "A" -> CompendiumClient.colour(StandTier.A);
            case "B" -> CompendiumClient.colour(StandTier.B);
            case "C" -> CompendiumClient.colour(StandTier.C);
            case "D" -> CompendiumClient.colour(StandTier.D);
            case "E" -> CompendiumClient.colour(StandTier.F);
            case "∞" -> CompendiumClient.colour(StandTier.S);
            default -> ModColors.BOOK_SOFT_TEXT;
        };
    }

    /** Spoke {@code i}'s corner at {@code radius}: 0 straight up, going clockwise. */
    private static Vector2f corner(Vector2f centre, int i, float radius) {
        double angle = Math.toRadians(-90 + 60 * (i % 6));
        return new Vector2f(centre.x + (float) (Math.cos(angle) * radius), centre.y + (float) (Math.sin(angle) * radius));
    }

    private void label(GuiGraphics graphics, IComponentRenderContext context, Vector2f centre, int i) {
        Component name = BookDraw.body(Component.translatable("book.craftingrequiem.stat." + STATS[i]), context);
        Component grade = Component.literal(grades[i]).withStyle(ChatFormatting.BOLD);
        int nameColour = ModColors.BOOK_SOFT_TEXT;
        int gradeColour = gradeColour(grades[i]);
        int line = BookDraw.font().lineHeight;
        Vector2f tip = corner(centre, i, RADIUS + LABEL_GAP);
        switch (i) {
            case 0 -> { // top: the name above the grade
                BookDraw.centred(graphics, name, tip.x, tip.y - 2 * line, nameColour, PAGE_WIDTH);
                BookDraw.centred(graphics, grade, tip.x, tip.y - line, gradeColour, PAGE_WIDTH);
            }
            case 3 -> { // bottom: the grade above the name
                BookDraw.centred(graphics, grade, tip.x, tip.y, gradeColour, PAGE_WIDTH);
                BookDraw.centred(graphics, name, tip.x, tip.y + line, nameColour, PAGE_WIDTH);
            }
            case 1, 2 -> { // right: from the corner out to the page's edge
                float room = PAGE_WIDTH - tip.x;
                BookDraw.text(graphics, name, tip.x, tip.y - line, nameColour, room);
                BookDraw.text(graphics, grade, tip.x, tip.y, gradeColour, room);
            }
            default -> { // left: from the page's edge in to the corner
                float room = tip.x;
                BookDraw.right(graphics, name, tip.x, tip.y - line, nameColour, room);
                BookDraw.right(graphics, grade, tip.x, tip.y, gradeColour, room);
            }
        }
    }
}
