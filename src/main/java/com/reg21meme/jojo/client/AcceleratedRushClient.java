package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.network.AcceleratedRushPayload;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedRush;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * What this client sees of Made in Heaven's Accelerated Rush ({@link AcceleratedRushPayload}).
 *
 * <ul>
 *   <li><b>Everyone</b> (Stand user or not): the user is gone from their spot (their model, armor, name tag and Stand
 *       aren't drawn) and every dash leaves a blocky beam of white light: square beams nested like a beacon's (a solid
 *       white core in a white glow in a faint halo), built of {@link LightBeams#STEP}-block steps that get brighter toward
 *       the head. It shoots from where the dash starts to where it ends in the dash's travel ticks, with a white cube
 *       at its head while it moves, then fades out over {@link #FADE_TICKS}.</li>
 *   <li><b>The user</b> rides the head of their own light ({@link #cameraPosition}: their view flies the star while
 *       their body stays put), without their hand, and their
 *       screen gets white speed lines and glowing edges ({@link AcceleratedRushOverlay}), with a white flash as they
 *       set off and as they come back.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class AcceleratedRushClient {
    /** Ticks a streak takes to fade once its dash is over (so two or three are in the air at once). */
    static final int FADE_TICKS = 10;
    /** Ticks of the white flash on the user's screen as they set off and as they come back. */
    static final int FLASH_TICKS = 5;
    /** If the end never arrives, the user is shown again this long after the last dash should have ended. */
    private static final int GIVE_UP_TICKS = 40;

    /** The beams' square sizes, in blocks. */
    private static final float HALO_SIZE = 0.8f;
    private static final float GLOW_SIZE = 0.42f;
    private static final float CORE_SIZE = 0.18f;
    /** The cube at the head of a moving beam (and its glow). */
    private static final float HEAD_SIZE = 0.36f;
    /** How far behind the rider's camera their own moving beam stops, so they never fly inside its glow. */
    private static final double RIDER_GAP = 1.0;
    /** How bright a beam's tail step is next to its head step: the glow, and the white core (which stays whiter). */
    private static final float TAIL = 0.3f;
    private static final float CORE_TAIL = 0.7f;

    private static final class Rush {
        final List<Vec3> points;
        final int dashTicks;
        final int travelTicks;
        final long startedAt;
        long endedAt = Long.MAX_VALUE;

        Rush(List<Vec3> points, int dashTicks, int travelTicks, long startedAt) {
            this.points = points;
            this.dashTicks = dashTicks;
            this.travelTicks = Mth.clamp(travelTicks, 1, dashTicks);
            this.startedAt = startedAt;
        }

        long plannedEnd() {
            return startedAt + (long) (points.size() - 1) * dashTicks;
        }

        /** Where the head of the light is {@code elapsed} ticks in: on the dash going on, else where the last one ended. */
        Vec3 headAt(double elapsed) {
            int dashes = points.size() - 1;
            int dash = (int) Math.floor(Math.max(0, elapsed) / dashTicks);
            if (dash >= dashes) {
                return points.get(dashes);
            }
            double into = Mth.clamp((elapsed - (double) dash * dashTicks) / travelTicks, 0, 1);
            return points.get(dash).lerp(points.get(dash + 1), into);
        }
    }

    /** The rushes on screen (going on, or with streaks still fading), by user. */
    private static final Map<UUID, Rush> RUSHES = new HashMap<>();
    /** When this client's own player set off and came back (client game time). */
    private static long ownStartedAt = Long.MIN_VALUE;
    private static long ownEndedAt = Long.MIN_VALUE;

    private AcceleratedRushClient() {}

    public static void onPayload(AcceleratedRushPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        boolean own = mc.player != null && payload.user().equals(mc.player.getUUID());
        if (payload.isOver()) {
            AcceleratedRush.setRushingOnClient(payload.user(), false);
            Rush rush = RUSHES.get(payload.user());
            if (rush != null && rush.endedAt == Long.MAX_VALUE) {
                rush.endedAt = now;
            }
            if (own && ownEndedAt < ownStartedAt) {
                ownEndedAt = now;
            }
            return;
        }
        AcceleratedRush.setRushingOnClient(payload.user(), true);
        RUSHES.put(payload.user(), new Rush(List.copyOf(payload.points()), Math.max(1, payload.dashTicks()),
                payload.travelTicks(), now));
        if (own) {
            ownStartedAt = now;
        }
    }

    // ------------------------------------------------------------------ the user's screen

    /**
     * Where the rushing user's camera is (their own client only): riding the head of their light, at eye height above
     * it, so they fly the star themselves (the user's ask: better than watching it from where they stood). Their body
     * never moves, on the server or here; only the view travels, and the star ends where it began. Null when this
     * isn't their own rush going on. Called by {@code CameraMixin} as the camera is placed, before third person's
     * pull-back.
     */
    public static @Nullable Vec3 cameraPosition(Entity entity, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || entity != mc.player) {
            return null;
        }
        Rush rush = RUSHES.get(entity.getUUID());
        if (rush == null || rush.endedAt != Long.MAX_VALUE) {
            return null;
        }
        Vec3 head = rush.headAt(mc.level.getGameTime() + partialTick - rush.startedAt);
        return head.add(0, entity.getEyeHeight() - AcceleratedRush.HEIGHT, 0);
    }

    /** How much of the user's screen effects show (0..1): on quickly as they set off, off quickly as they come back. */
    static float ownShown(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ownStartedAt == Long.MIN_VALUE) {
            return 0f;
        }
        double now = mc.level.getGameTime() + partialTick;
        float in = (float) Mth.clamp((now - ownStartedAt) / 2.0, 0, 1);
        if (ownEndedAt < ownStartedAt) {
            return in;
        }
        return in * (float) Mth.clamp(1 - (now - ownEndedAt) / 3.0, 0, 1);
    }

    /** The white flash on the user's screen (0..1) as they set off and as they come back. */
    static float ownFlash(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return 0f;
        }
        double now = mc.level.getGameTime() + partialTick;
        return Math.max(flashAt(now, ownStartedAt), flashAt(now, ownEndedAt));
    }

    private static float flashAt(double now, long at) {
        if (at == Long.MIN_VALUE || now < at) {
            return 0f;
        }
        float t = (float) ((now - at) / FLASH_TICKS);
        return t >= 1f ? 0f : (1f - t) * (1f - t);
    }

    /** Ticks since the user's own rush started, for the speed lines' flicker. */
    static long ownTicks() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() - ownStartedAt;
    }

    // ------------------------------------------------------------------ the streaks

    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RUSHES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        double now = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera camera = event.getCamera();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(LightBeams.BEAM);
        Matrix4f pose = event.getPoseStack().last().pose();
        Rush own = mc.player == null ? null : RUSHES.get(mc.player.getUUID());
        for (boolean core : new boolean[] {false, true}) { // the glow, then the white core over it
            for (Rush rush : RUSHES.values()) {
                drawRush(out, pose, camera, rush, now, core, rush == own && rush.endedAt == Long.MAX_VALUE);
            }
        }
        buffers.endBatch(LightBeams.BEAM);
    }

    /**
     * One rush's beams: their glow, or ({@code core}) their white cores and head cubes. {@code riding}: this client's
     * own rush, whose camera rides the head, so the moving beam stops {@link #RIDER_GAP} short and has no head cube.
     */
    private static void drawRush(VertexConsumer out, Matrix4f pose, Camera camera, Rush rush, double now, boolean core,
                                 boolean riding) {
        Vec3 eye = camera.getPosition();
        double elapsed = now - rush.startedAt;
        double cut = rush.endedAt == Long.MAX_VALUE ? Double.MAX_VALUE : rush.endedAt - rush.startedAt;
        for (int dash = 0; dash + 1 < rush.points.size(); dash++) {
            double begin = (double) dash * rush.dashTicks;
            if (elapsed < begin || begin >= cut) {
                break; // not yet (or the rush was over first)
            }
            double over = Math.min(begin + rush.travelTicks, cut); // when it stopped growing
            double head = Mth.clamp((Math.min(elapsed, over) - begin) / rush.travelTicks, 0, 1);
            float fade = elapsed <= over ? 1f : (float) (1 - (elapsed - over) / FADE_TICKS);
            if (fade <= 0f || head <= 0) {
                continue;
            }
            Vec3 from = rush.points.get(dash).subtract(eye);
            Vec3 to = rush.points.get(dash + 1).subtract(eye);
            boolean moving = elapsed < over;
            boolean ridden = riding && moving;
            double shown = head;
            if (ridden) {
                double length = to.subtract(from).length();
                shown = length < 1.0e-4 ? 0 : head - RIDER_GAP / length;
                if (shown <= 0) {
                    continue;
                }
            }
            float thin = 0.5f + 0.5f * fade; // it thins as it fades
            Vec3 tip = from.lerp(to, head);
            LightBeams.Frame frame = LightBeams.Frame.along(to.subtract(from));
            if (core) {
                LightBeams.beam(out, pose, from, to, shown, CORE_SIZE * thin, ModColors.ACCELERATED_RUSH_CORE, fade, CORE_TAIL);
                if (moving && !ridden) {
                    LightBeams.box(out, pose, frame, tip.subtract(frame.dir().scale(HEAD_SIZE / 2)), HEAD_SIZE, HEAD_SIZE,
                            ModColors.ACCELERATED_RUSH_CORE, 1f, true);
                }
            } else {
                LightBeams.beam(out, pose, from, to, shown, HALO_SIZE * thin, ModColors.ACCELERATED_RUSH_HALO, 0.16f * fade, TAIL);
                LightBeams.beam(out, pose, from, to, shown, GLOW_SIZE * thin, ModColors.ACCELERATED_RUSH_GLOW, 0.4f * fade, TAIL);
                if (moving && !ridden) {
                    LightBeams.box(out, pose, frame, tip.subtract(frame.dir().scale(HEAD_SIZE)), HEAD_SIZE * 2, HEAD_SIZE * 2,
                            ModColors.ACCELERATED_RUSH_GLOW, 0.4f, true);
                }
            }
        }
    }

    // ------------------------------------------------------------------ hiding the user

    /** The user's model, armor, held items and name tag, for everyone (themselves in third person too). */
    @SubscribeEvent
    static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (AcceleratedRush.isRushing(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** The user's own hand in first person. */
    @SubscribeEvent
    static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && AcceleratedRush.isRushing(mc.player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (RUSHES.isEmpty() || mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        for (Iterator<Map.Entry<UUID, Rush>> it = RUSHES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Rush> entry = it.next();
            Rush rush = entry.getValue();
            if (rush.endedAt == Long.MAX_VALUE) {
                if (now > rush.plannedEnd() + GIVE_UP_TICKS) {
                    rush.endedAt = now; // the end got lost (they went out of sight): show them again
                    AcceleratedRush.setRushingOnClient(entry.getKey(), false);
                    if (mc.player != null && entry.getKey().equals(mc.player.getUUID()) && ownEndedAt < ownStartedAt) {
                        ownEndedAt = now;
                    }
                }
            } else if (now > Math.min(rush.endedAt, rush.plannedEnd()) + FADE_TICKS + 1) {
                it.remove(); // over, and every streak has faded
            }
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        RUSHES.clear();
        AcceleratedRush.clearOnClient();
        ownStartedAt = ownEndedAt = Long.MIN_VALUE;
    }
}
