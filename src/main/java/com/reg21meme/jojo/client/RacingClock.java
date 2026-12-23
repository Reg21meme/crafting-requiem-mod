package com.reg21meme.jojo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.network.RacingClockPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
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
 * The racing clock on the screen of whoever uses Made in Heaven's Accelerated World (C) or Universe Reset (V) (the
 * user's ask: "a faster clock ... kinda like Epitaph, like an old school hand clock"): an old-school analog clock at
 * the top centre of the screen, pixel art like Epitaph's face (one texel per GUI unit, at whole GUI units, no
 * smoothing), inside a ring of pixels that runs down with the time left (the server says when it starts and ends,
 * {@link RacingClockPayload}).
 *
 * <p>Its hour, minute and red second hands show the time of day this client's sky shows
 * ({@link AcceleratedSkyClient#clockTime}): with Accelerated World they race round with its sky, with Universe Reset they
 * speed up with the real day. A hand turning too fast to see leaves a fan behind it, over the turn it made in the last
 * {@link #BLUR_TICKS}; past a whole turn it evens out into a faint disc and the hand itself is gone. When Accelerated
 * World ends the clock stays while its sky glides back (the hands slowing down onto the real time), then fades; at a
 * Universe Reset it shows the new day's 6:00 as it fades under the white flash.
 *
 * <p>The dial is {@code tools/racing_clock/make_racing_clock.py}'s picture; the script draws the hands the same way for
 * its preview, so the numbers here must match its.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class RacingClock {
    private static final ResourceLocation DIAL = CraftingRequiem.id("textures/gui/racing_clock/dial.png");
    private static final int DIAL_TEXELS = 40;
    /** The face inside the bezel (texels from the centre): the hands and their blur stay in it. */
    private static final float FACE_R = 16.0f;

    // On the screen, in GUI units: Epitaph's numbers (the script's RING_*).
    private static final int TOP_GAP = 4;
    private static final int RING_INNER = 21;
    private static final int RING_OUTER = 24;
    private static final PixelRing RING = new PixelRing(RING_INNER, RING_OUTER, 16, 1f);

    /** A hand blurs over the turn it made in this many ticks. */
    private static final double BLUR_TICKS = 0.5;
    /** Turns per blur where a hand's fan starts evening out into a disc (a whole turn: all disc). */
    private static final double DISC_FROM = 0.6;
    private static final float CAP_RADIUS = 1.0f;
    private static final int FADE_IN_TICKS = 4;
    private static final int FADE_OUT_TICKS = 24;

    /**
     * A hand: day ticks per turn, and whether it counts from 6:00 (the day starts at 6:00: the hour hand); its length,
     * half width and tail behind the centre (texels); colour; how strong its blur is.
     */
    private record Hand(double period, boolean fromSix, float length, float halfWidth, float tail, int colour, float blur) {}

    private static final Hand[] HANDS = {
            new Hand(12000, true, 8.5f, 1.0f, 0f, ModColors.RACING_CLOCK_HAND, 0.5f),
            new Hand(1000, false, 12.5f, 0.6f, 0f, ModColors.RACING_CLOCK_HAND, 0.5f),
            new Hand(1000.0 / 60, false, 14.5f, 0.5f, 3.5f, ModColors.RACING_CLOCK_SECOND_HAND, 0.3f),
    };

    /** The face's texels: column, row, x and y of its centre from the dial's centre, radius, angle (turns, clockwise from 12). */
    private static final float[][] FACE = facePixels();

    /** How long it lasts and how much is left (ticks); whether the server says it runs. */
    private static int duration;
    private static int ticksLeft;
    private static boolean on;
    /** How much it shows (0..1), this tick and the last. */
    private static float shown;
    private static float shownO;

    private RacingClock() {}

    public static void onPayload(RacingClockPayload payload) {
        on = payload.ticksLeft() > 0;
        ticksLeft = Math.max(0, payload.ticksLeft());
        if (on) {
            duration = Math.max(1, payload.duration());
        }
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(CraftingRequiem.id("epitaph"), CraftingRequiem.id("racing_clock"), RacingClock::render);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().isPaused()) {
            return;
        }
        shownO = shown;
        if (on) {
            ticksLeft = Math.max(0, ticksLeft - 1);
            shown = Math.min(1f, shown + 1f / FADE_IN_TICKS);
        } else if (shown > 0f && !AcceleratedSkyClient.skyAhead()) { // stays while Accelerated World's sky glides back
            shown = Math.max(0f, shown - 1f / FADE_OUT_TICKS);
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        on = false;
        shown = shownO = 0f;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float x = Mth.lerp(partialTick, shownO, shown);
        float alpha = x * x * (3 - 2 * x);
        ClientLevel level = Minecraft.getInstance().level;
        if (alpha <= 0.001f || level == null) {
            return;
        }
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        int left = graphics.guiWidth() / 2 - DIAL_TEXELS / 2;
        int top = TOP_GAP + RING_OUTER - DIAL_TEXELS / 2;
        float timeLeft = on ? Mth.clamp((ticksLeft - partialTick) / duration, 0f, 1f) : 0f;
        RING.draw(graphics, left + DIAL_TEXELS / 2, top + DIAL_TEXELS / 2, alpha, timeLeft,
                ModColors.RACING_CLOCK_RING_EDGE, ModColors.RACING_CLOCK_RING_LEFT, ModColors.RACING_CLOCK_RING_GONE);
        Minecraft.getInstance().getTextureManager().getTexture(DIAL).setFilter(false, false); // pixel art: no smoothing
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        graphics.blit(DIAL, left, top, 0f, 0f, DIAL_TEXELS, DIAL_TEXELS, DIAL_TEXELS, DIAL_TEXELS);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        drawHands(graphics, left, top, alpha, AcceleratedSkyClient.clockTime(level, partialTick),
                AcceleratedSkyClient.clockSpeed(level));
        graphics.flush();

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /**
     * The hands at {@code time} (day ticks), turning {@code speed} day ticks a tick: each texel of the face gets the
     * hands' blur and the hands over it (hour, then minute, then second), then the cap, as one pixel.
     */
    private static void drawHands(GuiGraphics graphics, int left, int top, float alpha, double time, double speed) {
        double[] turn = new double[HANDS.length];
        double[] sweep = new double[HANDS.length];
        double[] dirX = new double[HANDS.length];
        double[] dirY = new double[HANDS.length];
        for (int h = 0; h < HANDS.length; h++) {
            Hand hand = HANDS[h];
            double turns = (time + (hand.fromSix ? 6000 : 0)) / hand.period;
            turn[h] = turns - Math.floor(turns);
            sweep[h] = Math.max(0, speed) * BLUR_TICKS / hand.period;
            dirX[h] = Math.sin(turn[h] * 2 * Math.PI);
            dirY[h] = -Math.cos(turn[h] * 2 * Math.PI);
        }
        for (float[] texel : FACE) {
            float x = texel[2];
            float y = texel[3];
            float r = texel[4];
            float[] colour = {0f, 0f, 0f, 0f}; // red, green, blue (0..255), alpha (0..1)
            for (int h = 0; h < HANDS.length; h++) {
                Hand hand = HANDS[h];
                if (r >= 1f && r <= hand.length) {
                    double behind = turn[h] - texel[5];
                    over(colour, hand.colour, blurAlpha(behind - Math.floor(behind), sweep[h], hand.blur));
                }
                if (segmentDistance(x, y, dirX[h], dirY[h], -hand.tail, hand.length) <= hand.halfWidth) {
                    over(colour, hand.colour, solidAlpha(sweep[h]));
                }
            }
            if (r <= CAP_RADIUS) {
                int cap = x < 0 && y < 0 ? ModColors.RACING_CLOCK_CAP_LIGHT : ModColors.RACING_CLOCK_CAP;
                colour = new float[] {FastColor.ARGB32.red(cap), FastColor.ARGB32.green(cap), FastColor.ARGB32.blue(cap), 1f};
            }
            if (colour[3] > 0.004f) {
                int px = left + (int) texel[0];
                int py = top + (int) texel[1];
                graphics.fill(px, py, px + 1, py + 1, FastColor.ARGB32.color(Math.round(colour[3] * alpha * 255),
                        Math.round(colour[0]), Math.round(colour[1]), Math.round(colour[2])));
            }
        }
    }

    /** A hand turning fast is no longer crisp: whole below a fifth of a turn per blur, gone from a whole turn. */
    private static double solidAlpha(double sweep) {
        return Mth.clamp(1.0 - (sweep - 0.2) / 0.8, 0.0, 1.0);
    }

    /**
     * How much of a hand's blur covers a spot {@code behind} (turns, 0..1) the hand, for a sweep of {@code sweep} turns:
     * a fan fading toward where the hand was {@link #BLUR_TICKS} ago; from {@link #DISC_FROM} of a turn it evens out
     * into a disc, which gets fainter the faster the hand spins.
     */
    private static double blurAlpha(double behind, double sweep, double strength) {
        if (sweep <= 0) {
            return 0;
        }
        if (sweep >= 1) {
            return strength * 0.5 / Math.sqrt(sweep);
        }
        double fan = Math.max(0, 1 - behind / sweep);
        double even = Mth.clamp((sweep - DISC_FROM) / (1 - DISC_FROM), 0, 1);
        return strength * (fan * (1 - even) + 0.5 * even);
    }

    /** Paints {@code argb}'s colour at {@code alpha} over {@code colour} (straight alpha). */
    private static void over(float[] colour, int argb, double alpha) {
        if (alpha <= 0) {
            return;
        }
        float a = (float) alpha;
        float outA = a + colour[3] * (1 - a);
        float under = colour[3] * (1 - a);
        colour[0] = (FastColor.ARGB32.red(argb) * a + colour[0] * under) / outA;
        colour[1] = (FastColor.ARGB32.green(argb) * a + colour[1] * under) / outA;
        colour[2] = (FastColor.ARGB32.blue(argb) * a + colour[2] * under) / outA;
        colour[3] = outA;
    }

    /** How far a point is from the segment along {@code (dx, dy)} from {@code start} to {@code end}. */
    private static double segmentDistance(double x, double y, double dx, double dy, double start, double end) {
        double along = Mth.clamp(x * dx + y * dy, start, end);
        return Math.hypot(x - along * dx, y - along * dy);
    }

    private static float[][] facePixels() {
        List<float[]> texels = new ArrayList<>();
        float centre = DIAL_TEXELS / 2f;
        for (int row = 0; row < DIAL_TEXELS; row++) {
            for (int column = 0; column < DIAL_TEXELS; column++) {
                float x = column + 0.5f - centre;
                float y = row + 0.5f - centre;
                float r = (float) Math.hypot(x, y);
                if (r > FACE_R) {
                    continue;
                }
                double angle = Math.atan2(x, -y) / (2 * Math.PI);
                texels.add(new float[] {column, row, x, y, r, (float) (angle - Math.floor(angle))});
            }
        }
        return texels.toArray(new float[0][]);
    }
}
