package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.StandEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The whitish light blue trail Made in Heaven's user leaves as they run while Accelerated World (C) or Universe Reset
 * (V) speeds them up (the user's ask: light blue, not white). Everyone near sees it, Stand user or not, like the rush's
 * light. Its Stand says when ({@link StandEntity#hasSpeedTrail}, synced).
 *
 * <p>A blocky beam like the rush's and the knives' ({@link LightBeams}), at the middle of the body, left in the air along
 * the path they ran: each bit fades and thins over {@link #LIFE_TICKS} after they passed it, so standing still leaves
 * nothing and running leaves a streak behind. In first person the user's own trail starts {@link #OWN_GAP} behind them,
 * so it doesn't fill the bottom of their view. A jump of more than {@link #BREAK_DISTANCE} in one tick (a teleport)
 * starts a new streak.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
final class SpeedTrails {
    /** How long a bit of trail lasts after they passed it (ticks). */
    private static final double LIFE_TICKS = 10;
    /** The trail's square sizes (blocks): a pale core in a light blue glow in a faint halo. */
    private static final float CORE_SIZE = 0.09f;
    private static final float GLOW_SIZE = 0.22f;
    private static final float HALO_SIZE = 0.46f;
    private static final double STEP = 0.5;
    /** Where on the body it runs (a share of its height from the feet). */
    private static final double HEIGHT = 0.5;
    /** In first person, the user's own trail starts this far behind them (blocks). */
    private static final double OWN_GAP = 1.2;
    /** Further than this in one tick is a teleport, not running: the trail breaks there. */
    private static final double BREAK_DISTANCE = 12;

    /** Each runner's path: where they were and when (game time); a null point breaks it. */
    private static final class Trail {
        final List<Vec3> points = new ArrayList<>();
        final List<Long> times = new ArrayList<>();
        @Nullable
        Vec3 last;

        void add(Vec3 at, long time) {
            if (last != null && last.distanceToSqr(at) < 1.0e-4) {
                return; // standing still
            }
            if (last == null ? !points.isEmpty() : last.distanceToSqr(at) > BREAK_DISTANCE * BREAK_DISTANCE) {
                // a teleport, or running again after it stopped: don't join it on to the old streak
                points.add(null);
                times.add(time);
            }
            points.add(at);
            times.add(time);
            last = at;
        }

        /** Drops what has faded from the old end. */
        void prune(long now) {
            while (!times.isEmpty() && (points.get(0) == null
                    || times.size() > 1 && now - times.get(1) > LIFE_TICKS)) {
                points.remove(0);
                times.remove(0);
            }
            if (points.size() == 1 && now - times.get(0) > LIFE_TICKS) {
                points.clear();
                times.clear();
            }
        }
    }

    /** By the runner's entity id. */
    private static final Map<Integer, Trail> TRAILS = new HashMap<>();

    private SpeedTrails() {}

    private static Vec3 bodyPoint(Entity runner, float partialTick) {
        return runner.getPosition(partialTick).add(0, runner.getBbHeight() * HEIGHT, 0);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        long now = mc.level.getGameTime();
        Set<Integer> running = new HashSet<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof StandEntity stand && stand.hasSpeedTrail() && stand.getOwner() instanceof Player runner
                    && !runner.isInvisible()) { // not while the rush hides them
                running.add(runner.getId());
                TRAILS.computeIfAbsent(runner.getId(), id -> new Trail()).add(bodyPoint(runner, 1f), now);
            }
        }
        TRAILS.entrySet().removeIf(entry -> {
            Trail trail = entry.getValue();
            if (!running.contains(entry.getKey())) {
                trail.last = null; // it stopped: nothing new joins on to it
            }
            trail.prune(now);
            return trail.points.isEmpty() && !running.contains(entry.getKey());
        });
    }

    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || TRAILS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = mc.level.getGameTime() + partialTick;
        Vec3 eye = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(LightBeams.BEAM);
        Matrix4f pose = event.getPoseStack().last().pose();
        for (boolean core : new boolean[] {false, true}) { // the glows, then the cores over them
            for (Map.Entry<Integer, Trail> entry : TRAILS.entrySet()) {
                Trail trail = entry.getValue();
                List<Vec3> points = new ArrayList<>(trail.points);
                List<Double> times = new ArrayList<>(trail.times.size() + 1);
                trail.times.forEach(time -> times.add((double) time));
                Entity runner = mc.level.getEntity(entry.getKey());
                double gap = 0;
                if (trail.last != null && runner != null) {
                    // the newest point is where they are at the end of this tick, which their drawn self (between the
                    // last tick and this one) hasn't reached: at 7.5x up to 2 blocks ahead of them, so the trail ran
                    // out in front of the user (the user saw it). It ends where they are drawn instead.
                    if (!points.isEmpty() && points.get(points.size() - 1) == trail.last) {
                        points.remove(points.size() - 1);
                        times.remove(times.size() - 1);
                    }
                    points.add(bodyPoint(runner, partialTick)); // on to where they are drawn now
                    times.add(now);
                    if (runner == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
                        gap = OWN_GAP;
                    }
                }
                drawPath(out, pose, eye, points, times, now, gap, core);
            }
        }
        buffers.endBatch(LightBeams.BEAM);
    }

    /** One trail, newest end last, in steps each as bright and thick as is left of it; none within {@code gap} of the end. */
    private static void drawPath(VertexConsumer out, Matrix4f pose, Vec3 eye, List<Vec3> points, List<Double> times,
                                 double now, double gap, boolean core) {
        // how far along it is from each point to the newest end, for the gap
        double[] toEnd = new double[points.size()];
        for (int i = points.size() - 2; i >= 0; i--) {
            Vec3 a = points.get(i);
            Vec3 b = points.get(i + 1);
            toEnd[i] = toEnd[i + 1] + (a == null || b == null ? 0 : a.distanceTo(b));
        }
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3 a = points.get(i);
            Vec3 b = points.get(i + 1);
            if (a == null || b == null) {
                continue; // a teleport
            }
            double length = a.distanceTo(b);
            if (length < 1.0e-4) {
                continue;
            }
            LightBeams.Frame frame = LightBeams.Frame.along(b.subtract(a));
            int steps = Math.max(1, (int) Math.ceil(length / STEP));
            double stepLength = length / steps;
            for (int s = 0; s < steps; s++) {
                if (toEnd[i] - (s + 1) * stepLength < gap) {
                    break; // the rest of it is within the gap
                }
                double age = now - Mth.lerp((s + 0.5) / steps, times.get(i), times.get(i + 1));
                float left = (float) Mth.clamp((LIFE_TICKS - age) / (LIFE_TICKS / 2), 0, 1);
                if (left <= 0f) {
                    continue;
                }
                float thin = 0.35f + 0.65f * left; // it thins as it fades away
                Vec3 start = a.add(frame.dir().scale(s * stepLength)).subtract(eye);
                if (core) {
                    LightBeams.box(out, pose, frame, start, stepLength, CORE_SIZE * thin, ModColors.SPEED_TRAIL_CORE,
                            0.9f * left, false);
                } else {
                    LightBeams.box(out, pose, frame, start, stepLength, HALO_SIZE * thin, ModColors.SPEED_TRAIL_HALO,
                            0.16f * left, false);
                    LightBeams.box(out, pose, frame, start, stepLength, GLOW_SIZE * thin, ModColors.SPEED_TRAIL_GLOW,
                            0.45f * left, false);
                }
            }
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TRAILS.clear();
    }
}
