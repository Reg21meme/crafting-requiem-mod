package com.reg21meme.jojo.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.network.RacingClockPayload;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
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
import org.slf4j.Logger;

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
 * World ends the clock stays while its sky slows down onto the real time, then fades.
 *
 * <p>Universe Reset's clock breaks (the user's ask: it goes so fast the clock cracks): its glass cracks as the day
 * races faster, a stage at a time ({@link #CRACK_AT}), the clock jolting at each; at the reset it shatters along its
 * cracks, the pieces flung away from where it first cracked and falling, drawn over the reset's white flash
 * ({@link #renderShards}). Cancelled (G, ...), the cracked clock just fades.
 *
 * <p>The pictures are {@code tools/racing_clock/make_racing_clock.py}'s: the dial, a crack frame per stage, and the
 * piece each face texel belongs to; the script draws the hands and moves the pieces the same way for its previews, so
 * the numbers here must match its.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class RacingClock {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation DIAL = CraftingRequiem.id("textures/gui/racing_clock/dial.png");
    private static final ResourceLocation CRACKS = CraftingRequiem.id("textures/gui/racing_clock/cracks.png");
    private static final ResourceLocation SHARDS = CraftingRequiem.id("textures/gui/racing_clock/shards.png");
    private static final int DIAL_TEXELS = 40;
    /** The face inside the bezel (texels from the centre): the hands and their blur stay in it, and it is what shatters. */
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

    /** How far through Universe Reset each stage of cracks shows (the script's CRACK_AT; a frame each in cracks.png). */
    private static final float[] CRACK_AT = {0.30f, 0.45f, 0.58f, 0.70f, 0.81f, 0.91f};
    /** How the clock jolts as more cracks show (GUI units), by the jolt's ticks left - 1. */
    private static final int[][] SHAKE = {{0, -1}, {-1, 1}, {1, 0}};
    private static final int[] STILL = {0, 0};
    // The shatter (the script's IMPACT, SHATTER_*, FLING*, LIFT, GRAVITY): texels, GUI units and ticks.
    private static final double IMPACT_X = 4.6;
    private static final double IMPACT_Y = -5.6;
    private static final int SHATTER_TICKS = 28;
    private static final int SHATTER_FADE_FROM = 8;
    private static final double FLING = 0.9;
    private static final double FLING_MORE = 1.3;
    private static final double LIFT = 1.3;
    private static final double GRAVITY = 0.3;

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

    /**
     * What the shatter is drawn from, read from the pictures once: the dial's colours and the last crack frame's (ARGB,
     * a texel each, row by row), the piece each texel is in (0: none), and each piece's middle (texels from the centre).
     */
    private record Shards(int[] dial, int[] cracks, int[] piece, double[][] centre) {}

    /** How long it lasts and how much is left (ticks); whether the server says it runs. */
    private static int duration;
    private static int ticksLeft;
    private static boolean on;
    /** How much it shows (0..1), this tick and the last. */
    private static float shown;
    private static float shownO;
    /** Whether its glass cracks as it goes (Universe Reset's); how many stages of cracks show; ticks of jolt left. */
    private static boolean breaks;
    private static int cracks;
    private static int shakeTicks;
    /** Ticks since it shattered; -1 while it hasn't. */
    private static int shatterTicks = -1;
    @Nullable
    private static Shards shards;

    private RacingClock() {}

    public static void onPayload(RacingClockPayload payload) {
        on = payload.ticksLeft() > 0;
        ticksLeft = Math.max(0, payload.ticksLeft());
        if (on) {
            duration = Math.max(1, payload.duration());
            breaks = payload.breaks();
            cracks = 0;
            shakeTicks = 0;
            shatterTicks = -1;
        } else if (payload.breaks() && shown > 0f) {
            shatterTicks = 0; // the reset: it breaks along every crack
            cracks = CRACK_AT.length;
        }
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(CraftingRequiem.id("epitaph"), CraftingRequiem.id("racing_clock"), RacingClock::render);
    }

    /** The shatter goes over the reset's white flash: registered after it. */
    static void registerShards(RegisterGuiLayersEvent event) {
        event.registerAbove(CraftingRequiem.id("universe_reset"), CraftingRequiem.id("racing_clock_shards"),
                RacingClock::renderShards);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().isPaused()) {
            return;
        }
        shownO = shown;
        if (shakeTicks > 0) {
            shakeTicks--;
        }
        if (on) {
            ticksLeft = Math.max(0, ticksLeft - 1);
            shown = Math.min(1f, shown + 1f / FADE_IN_TICKS);
            if (breaks) {
                int stage = crackStage(1f - (float) ticksLeft / duration);
                if (stage > cracks) { // more of the glass gives: a jolt
                    cracks = stage;
                    shakeTicks = SHAKE.length;
                }
            }
        } else if (shown > 0f && !AcceleratedSkyClient.skyAhead()) { // stays while Accelerated World's sky slows down
            shown = Math.max(0f, shown - 1f / FADE_OUT_TICKS);
        }
        if (shatterTicks >= 0 && ++shatterTicks > SHATTER_TICKS) {
            shatterTicks = -1;
        }
    }

    private static int crackStage(float run) {
        int stage = 0;
        while (stage < CRACK_AT.length && run >= CRACK_AT[stage]) {
            stage++;
        }
        return stage;
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        on = false;
        shown = shownO = 0f;
        cracks = 0;
        shakeTicks = 0;
        shatterTicks = -1;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float alpha = alpha(partialTick);
        ClientLevel level = Minecraft.getInstance().level;
        if (alpha <= 0.001f || level == null || shatterTicks >= 0) { // shattered: renderShards draws it
            return;
        }
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        int[] shake = shakeTicks > 0 ? SHAKE[shakeTicks - 1] : STILL;
        int left = graphics.guiWidth() / 2 - DIAL_TEXELS / 2 + shake[0];
        int top = TOP_GAP + RING_OUTER - DIAL_TEXELS / 2 + shake[1];
        float timeLeft = on ? Mth.clamp((ticksLeft - partialTick) / duration, 0f, 1f) : 0f;
        RING.draw(graphics, left + DIAL_TEXELS / 2, top + DIAL_TEXELS / 2, alpha, timeLeft,
                ModColors.RACING_CLOCK_RING_EDGE, ModColors.RACING_CLOCK_RING_LEFT, ModColors.RACING_CLOCK_RING_GONE);
        Minecraft.getInstance().getTextureManager().getTexture(DIAL).setFilter(false, false); // pixel art: no smoothing
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        graphics.blit(DIAL, left, top, 0f, 0f, DIAL_TEXELS, DIAL_TEXELS, DIAL_TEXELS, DIAL_TEXELS);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        drawHands(graphics, left, top, alpha, AcceleratedSkyClient.clockTime(level, partialTick),
                AcceleratedSkyClient.clockSpeed(level));
        graphics.flush(); // the hands are batched; the cracks go over them
        if (cracks > 0) { // the glass's cracks, over the hands
            Minecraft.getInstance().getTextureManager().getTexture(CRACKS).setFilter(false, false);
            RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
            graphics.blit(CRACKS, left, top, (cracks - 1) * DIAL_TEXELS, 0f, DIAL_TEXELS, DIAL_TEXELS,
                    DIAL_TEXELS * CRACK_AT.length, DIAL_TEXELS);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** How much the clock shows (0..1, eased). */
    private static float alpha(float partialTick) {
        float x = Mth.lerp(partialTick, shownO, shown);
        return x * x * (3 - 2 * x);
    }

    /**
     * The shattered clock, over the reset's white flash: the bezel fading with the clock, and each face texel (dial,
     * hands and cracks, as they were) moved with its piece, the pieces fading as they fall.
     */
    private static void renderShards(GuiGraphics graphics, DeltaTracker delta) {
        ClientLevel level = Minecraft.getInstance().level;
        if (shatterTicks < 0 || level == null) {
            return;
        }
        if (shards == null) {
            shards = loadShards();
            if (shards == null) {
                shatterTicks = -1; // it just fades then
                return;
            }
        }
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        double t = shatterTicks + partialTick;
        float bezelAlpha = alpha(partialTick);
        float pieceAlpha = (float) Mth.clamp(1.0 - (t - SHATTER_FADE_FROM) / (SHATTER_TICKS - SHATTER_FADE_FROM), 0.0, 1.0);
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        int left = graphics.guiWidth() / 2 - DIAL_TEXELS / 2;
        int top = TOP_GAP + RING_OUTER - DIAL_TEXELS / 2;
        for (int row = 0; row < DIAL_TEXELS; row++) { // the bezel stays where it was
            for (int column = 0; column < DIAL_TEXELS; column++) {
                int argb = shards.dial[row * DIAL_TEXELS + column];
                float r = (float) Math.hypot(column + 0.5 - DIAL_TEXELS / 2.0, row + 0.5 - DIAL_TEXELS / 2.0);
                if (r > FACE_R && FastColor.ARGB32.alpha(argb) > 0 && bezelAlpha > 0.001f) {
                    graphics.fill(left + column, top + row, left + column + 1, top + row + 1,
                            FastColor.ARGB32.color(Math.round(FastColor.ARGB32.alpha(argb) * bezelAlpha), argb));
                }
            }
        }
        if (pieceAlpha > 0.001f) {
            float[][] hands = handColours(AcceleratedSkyClient.clockTime(level, partialTick), AcceleratedSkyClient.clockSpeed(level));
            for (int f = 0; f < FACE.length; f++) {
                int column = (int) FACE[f][0];
                int row = (int) FACE[f][1];
                int index = row * DIAL_TEXELS + column;
                int piece = shards.piece[index];
                if (piece <= 0) {
                    continue;
                }
                int dial = shards.dial[index];
                float[] colour = {FastColor.ARGB32.red(dial), FastColor.ARGB32.green(dial), FastColor.ARGB32.blue(dial),
                        FastColor.ARGB32.alpha(dial) / 255f};
                over(colour, hands[f][0], hands[f][1], hands[f][2], hands[f][3]);
                int crack = shards.cracks[index];
                over(colour, FastColor.ARGB32.red(crack), FastColor.ARGB32.green(crack), FastColor.ARGB32.blue(crack),
                        FastColor.ARGB32.alpha(crack) / 255.0);
                int[] offset = shardOffset(piece, shards.centre[piece], t);
                int px = left + column + offset[0];
                int py = top + row + offset[1];
                graphics.fill(px, py, px + 1, py + 1, FastColor.ARGB32.color(Math.round(colour[3] * pieceAlpha * 255),
                        Math.round(colour[0]), Math.round(colour[1]), Math.round(colour[2])));
            }
        }
        graphics.flush();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /**
     * Where a piece has got to {@code t} ticks after the shatter (whole GUI units): flung away from where the glass
     * first cracked and up, then falling (the script's shard_offset).
     */
    private static int[] shardOffset(int piece, double[] centre, double t) {
        double dx = centre[0] - IMPACT_X;
        double dy = centre[1] - IMPACT_Y;
        double n = Math.hypot(dx, dy);
        if (n < 0.5) {
            dx = 0;
            dy = -1;
            n = 1;
        }
        double h = (piece * 0.6180339887 + 0.137) % 1.0;
        double v = FLING + FLING_MORE * h;
        double x = dx / n * v * t;
        double y = dy / n * v * t - LIFT * t + 0.5 * GRAVITY * t * t;
        return new int[] {(int) Math.floor(x + 0.5), (int) Math.floor(y + 0.5)};
    }

    @Nullable
    private static Shards loadShards() {
        try {
            int[] dial = argb(DIAL, 0);
            int[] cracked = argb(CRACKS, (CRACK_AT.length - 1) * DIAL_TEXELS); // every crack: it breaks along them all
            int[] map = argb(SHARDS, 0);
            int[] piece = new int[map.length];
            int pieces = 0;
            for (int i = 0; i < map.length; i++) {
                piece[i] = FastColor.ARGB32.alpha(map[i]) > 0 ? FastColor.ARGB32.red(map[i]) : 0;
                pieces = Math.max(pieces, piece[i]);
            }
            double[][] centre = new double[pieces + 1][3]; // x, y, texels
            for (int i = 0; i < piece.length; i++) {
                double[] c = centre[piece[i]];
                c[0] += i % DIAL_TEXELS + 0.5 - DIAL_TEXELS / 2.0;
                c[1] += i / DIAL_TEXELS + 0.5 - DIAL_TEXELS / 2.0;
                c[2]++;
            }
            for (double[] c : centre) {
                if (c[2] > 0) {
                    c[0] /= c[2];
                    c[1] /= c[2];
                }
            }
            return new Shards(dial, cracked, piece, centre);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Couldn't read the racing clock's pictures for its shatter", e);
            return null;
        }
    }

    /** A 40x40 square of a picture's pixels from {@code fromColumn}, as ARGB, row by row. */
    private static int[] argb(ResourceLocation texture, int fromColumn) throws IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture);
             NativeImage image = NativeImage.read(in)) {
            int[] out = new int[DIAL_TEXELS * DIAL_TEXELS];
            for (int row = 0; row < DIAL_TEXELS; row++) {
                for (int column = 0; column < DIAL_TEXELS; column++) {
                    int abgr = image.getPixelRGBA(fromColumn + column, row); // ABGR, despite the name
                    out[row * DIAL_TEXELS + column] = FastColor.ARGB32.color(abgr >>> 24, abgr & 0xFF, (abgr >> 8) & 0xFF,
                            (abgr >> 16) & 0xFF);
                }
            }
            return out;
        }
    }

    /** The hands at {@code time} (day ticks), turning {@code speed} day ticks a tick, as {@link #handColours} has them. */
    private static void drawHands(GuiGraphics graphics, int left, int top, float alpha, double time, double speed) {
        float[][] colours = handColours(time, speed);
        for (int f = 0; f < FACE.length; f++) {
            float[] colour = colours[f];
            if (colour[3] > 0.004f) {
                int px = left + (int) FACE[f][0];
                int py = top + (int) FACE[f][1];
                graphics.fill(px, py, px + 1, py + 1, FastColor.ARGB32.color(Math.round(colour[3] * alpha * 255),
                        Math.round(colour[0]), Math.round(colour[1]), Math.round(colour[2])));
            }
        }
    }

    /**
     * Each face texel's hands (in {@link #FACE}'s order; red, green, blue 0..255, alpha 0..1): the hands' blur and the
     * hands over it (hour, then minute, then second), then the cap.
     */
    private static float[][] handColours(double time, double speed) {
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
        float[][] out = new float[FACE.length][];
        for (int f = 0; f < FACE.length; f++) {
            float[] texel = FACE[f];
            float x = texel[2];
            float y = texel[3];
            float r = texel[4];
            float[] colour = {0f, 0f, 0f, 0f};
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
            out[f] = colour;
        }
        return out;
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
        over(colour, FastColor.ARGB32.red(argb), FastColor.ARGB32.green(argb), FastColor.ARGB32.blue(argb), alpha);
    }

    /** Paints red, green, blue (0..255) at {@code alpha} over {@code colour} (straight alpha). */
    private static void over(float[] colour, float red, float green, float blue, double alpha) {
        if (alpha <= 0) {
            return;
        }
        float a = (float) alpha;
        float outA = a + colour[3] * (1 - a);
        float under = colour[3] * (1 - a);
        colour[0] = (red * a + colour[0] * under) / outA;
        colour[1] = (green * a + colour[1] * under) / outA;
        colour[2] = (blue * a + colour[2] * under) / outA;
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
