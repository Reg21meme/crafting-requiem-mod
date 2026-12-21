package com.reg21meme.jojo.stand.kingcrimson;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.ToDoubleFunction;

/**
 * Where Epitaph's eyes look while it is open. It glares straight ahead for {@link #GLARE_TICKS}, then looks
 * up-left, up-right, down-right and down-left ({@link Look}), each exactly twice, in a random order that never
 * looks the same way twice in a row, then glares straight ahead again for the last {@link #GLARE_TICKS}: it starts
 * and ends looking at the centre. The eyes glide from one look to the next ({@link #MOVE_TICKS}, slow at both
 * ends), then hold still until the next. If the window closes early (C, a dodge), they glide back to the centre
 * ({@link #RETURN_TICKS}, {@link Gaze#goingBack}) while the face fades out.
 *
 * <p>The server picks a seed when Epitaph opens and sends it to the user's screen ({@code EpitaphPayload}) and
 * to everyone who sees the Stand (its synced data), so the face at the top of the screen and the one on
 * King Crimson's forehead look the same way at the same time.
 */
public final class EpitaphGaze {
    /** Ticks it glares straight ahead before it starts looking around, and again at the end of the window. */
    public static final int GLARE_TICKS = 10;
    /** Times it looks each way per window. */
    public static final int LOOKS_EACH_WAY = 2;
    /** Ticks the eyes take to move from one look to the next (they glide over, then hold still). */
    public static final int MOVE_TICKS = 6;
    /** Ticks the eyes take to go back to the centre after the window closes early (the face fades out meanwhile). */
    public static final int RETURN_TICKS = 4;

    /**
     * A way the eyes look, as the viewer sees the face: x to the viewer's left (-1) or right (+1), y down (-1)
     * or up (+1).
     */
    public enum Look {
        GLARE(0, 0),
        UP_LEFT(-1, 1),
        UP_RIGHT(1, 1),
        DOWN_RIGHT(1, -1),
        DOWN_LEFT(-1, -1);

        public final int x;
        public final int y;

        Look(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }

    private static final Look[] WAYS = {Look.UP_LEFT, Look.UP_RIGHT, Look.DOWN_RIGHT, Look.DOWN_LEFT};

    private EpitaphGaze() {}

    /**
     * The looks after the glare, in order: each way {@link #LOOKS_EACH_WAY} times, never the same twice in a
     * row. The same seed always gives the same order.
     */
    public static List<Look> order(int seed) {
        List<Look> looks = new ArrayList<>(WAYS.length * LOOKS_EACH_WAY);
        for (int i = 0; i < LOOKS_EACH_WAY; i++) {
            Collections.addAll(looks, WAYS);
        }
        Random random = new Random(seed);
        // about a third of shuffles have no repeat side by side; shuffle until one has none
        do {
            Collections.shuffle(looks, random);
        } while (!noRepeats(looks));
        return looks;
    }

    private static boolean noRepeats(List<Look> looks) {
        for (int i = 1; i < looks.size(); i++) {
            if (looks.get(i) == looks.get(i - 1)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Where the eyes look {@code ticksOpen} ticks after a window of {@code windowTicks} opened: the glare, then the
     * looks of {@link #order} sharing the window between the two glares equally, then the glare again (which stays
     * after the window). This is where they are headed: {@link #gaze} says how far along the way they are.
     */
    public static Look at(int seed, double ticksOpen, int windowTicks) {
        return gaze(seed, ticksOpen, windowTicks).to();
    }

    /**
     * The eyes on their way from one look to the next: each look starts with the eyes moving over from the
     * previous one (the glare, for the first), easing out and in over {@link #MOVE_TICKS}, then holding still.
     */
    public static Gaze gaze(int seed, double ticksOpen, int windowTicks) {
        if (ticksOpen < GLARE_TICKS) {
            return new Gaze(Look.GLARE, Look.GLARE, 1f);
        }
        List<Look> looks = order(seed);
        double each = lookTicks(windowTicks);
        double sinceGlare = ticksOpen - GLARE_TICKS;
        int slot = (int) Math.floor(sinceGlare / each);
        if (slot >= looks.size()) { // all looked: back to the centre for the end
            return new Gaze(looks.get(looks.size() - 1), Look.GLARE, ease((sinceGlare - looks.size() * each) / MOVE_TICKS));
        }
        double into = sinceGlare - slot * each;
        return new Gaze(slot == 0 ? Look.GLARE : looks.get(slot - 1), looks.get(slot), ease(into / MOVE_TICKS));
    }

    /** How long each look lasts (moving there included) in a window of {@code windowTicks}: between the two glares. */
    public static double lookTicks(int windowTicks) {
        return Math.max(1, windowTicks - 2 * GLARE_TICKS) / (double) (WAYS.length * LOOKS_EACH_WAY);
    }

    /** 0..1 eased: slow at both ends. */
    private static float ease(double t) {
        float f = (float) Math.min(1.0, Math.max(0.0, t));
        return f * f * (3f - 2f * f);
    }

    /**
     * The eyes moving from {@code from} to {@code to}: {@code progress} 0 = still at {@code from}, 1 = arrived
     * (already eased: slow at both ends). After an early close they also head back to the centre from wherever that
     * puts them: {@code back} 0 = not at all, 1 = back at the glare (eased too).
     */
    public record Gaze(Look from, Look to, float progress, float back) {
        public Gaze(Look from, Look to, float progress) {
            this(from, to, progress, 0f);
        }

        /** This gaze, {@code t} (0..1) of the way back to the centre: the window closed early {@code t} ago. */
        public Gaze goingBack(double t) {
            return new Gaze(from, to, progress, ease(t));
        }

        /**
         * Where the eyes are, given each look's value (e.g. its x, or a pupil's offset for it): between the two
         * looks', then that far back toward the glare's.
         */
        public float lerp(ToDoubleFunction<Look> value) {
            float atFrom = (float) value.applyAsDouble(from);
            float on = atFrom + ((float) value.applyAsDouble(to) - atFrom) * progress;
            return on + ((float) value.applyAsDouble(Look.GLARE) - on) * back;
        }
    }
}
