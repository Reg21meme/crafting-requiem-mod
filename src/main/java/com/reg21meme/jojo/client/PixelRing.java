package com.reg21meme.jojo.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FastColor;

/**
 * A ring of whole pixels round a picture on the screen, in segments with a gap at the start of each, lit for the time
 * left from the top going clockwise: Epitaph's and the racing clock's. Its inner and outer pixels are its edge.
 */
final class PixelRing {
    /** x, y (from the centre), angle (0..1, clockwise from the top), edge (0/1). */
    private final float[][] pixels;

    /**
     * @param inner the inner radius (GUI units)
     * @param outer the outer radius
     * @param segments how many segments
     * @param gap pixels of gap at the start of each segment
     */
    PixelRing(int inner, int outer, int segments, float gap) {
        List<float[]> found = new ArrayList<>();
        for (int y = -outer; y < outer; y++) {
            for (int x = -outer; x < outer; x++) {
                double px = x + 0.5;
                double py = y + 0.5;
                double r = Math.hypot(px, py);
                if (r < inner || r >= outer) {
                    continue;
                }
                double angle = Math.atan2(px, -py) / (2 * Math.PI);
                angle -= Math.floor(angle);
                double intoSegment = angle * segments - Math.floor(angle * segments);
                if (intoSegment * (2 * Math.PI * r / segments) < gap) {
                    continue;
                }
                boolean edge = r < inner + 1 || r >= outer - 1;
                found.add(new float[] {x, y, (float) angle, edge ? 1f : 0f});
            }
        }
        pixels = found.toArray(new float[0][]);
    }

    /**
     * Draws it round {@code centreX, centreY} at {@code alpha}: lit ({@code edge} on its edge, {@code lit} inside) for
     * the share {@code left} of the way round, {@code gone} past it.
     */
    void draw(GuiGraphics graphics, int centreX, int centreY, float alpha, float left, int edge, int lit, int gone) {
        for (float[] pixel : pixels) {
            int colour = pixel[2] < left ? (pixel[3] > 0 ? edge : lit) : gone;
            int x = centreX + (int) pixel[0];
            int y = centreY + (int) pixel[1];
            graphics.fill(x, y, x + 1, y + 1,
                    FastColor.ARGB32.color(Math.round(FastColor.ARGB32.alpha(colour) * alpha), colour));
        }
        graphics.flush();
    }
}
