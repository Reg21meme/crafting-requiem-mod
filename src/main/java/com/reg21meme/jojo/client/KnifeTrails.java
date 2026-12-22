package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.ThrownKnife;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The white trail of light each thrown knife leaves in the air (Made in Heaven's speed): a thin blocky beam like the
 * rush's along the knife's path. It is not part of the knife (the user's ask): it stays where the knife passed. Once the
 * knife lands (or hits something), the trail fades away from its old end, where it was thrown, to its new end, where
 * it hit, over {@link #LIFE_TICKS} (half a second, the user's ask), thinning as it goes. A knife still flying after
 * that long (thrown into the sky) loses the trail behind it the same way. The trail starts {@link #START_GAP} out from
 * where the knife was thrown from ({@link ThrownKnife#origin}), so nothing shows at the thrower's hand.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
final class KnifeTrails {
    /** How long a trail takes to fade away once its knife has landed, and how long one lasts behind a flying knife. */
    private static final double LIFE_TICKS = 10;
    /** How much of the trail the fade's soft edge covers (a share of its length) as it runs from the old end to the new. */
    private static final double SOFT = 0.6;
    /** How far from where the knife was thrown from the trail starts (blocks): none at the thrower's hand. */
    private static final double START_GAP = 1.0;
    /** The trail's square sizes (blocks): a white core in a glow in a faint halo, thinner than the rush's beams. */
    private static final float CORE_SIZE = 0.06f;
    private static final float GLOW_SIZE = 0.16f;
    private static final float HALO_SIZE = 0.32f;
    private static final double STEP = 0.25;

    /** The knife's path: where it was, and when (game time). */
    private static final class Trail {
        final List<Vec3> points = new ArrayList<>();
        final List<Double> times = new ArrayList<>();
        /** When the knife landed, hit something or was gone (game time), or -1 while it flies. */
        double endedAt = -1;

        void add(Vec3 at, double time) {
            if (points.isEmpty() || points.get(points.size() - 1).distanceToSqr(at) > 1.0e-6) {
                points.add(at);
                times.add(time);
            }
        }

        boolean ended() {
            return endedAt >= 0;
        }
    }

    /** Every trail in the air, by knife entity id. */
    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    /** Knives whose trail has faded away while they are still there (stuck in a block): they get no new one. */
    private static final Set<Integer> DONE = new HashSet<>();

    private KnifeTrails() {}

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        Set<Integer> seen = new HashSet<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof ThrownKnife knife) {
                seen.add(knife.getId());
                if (DONE.contains(knife.getId())) {
                    continue;
                }
                Trail trail = TRAILS.computeIfAbsent(knife.getId(), id -> {
                    Trail fresh = new Trail();
                    fresh.add(knife.origin(), now - 1); // it left the hand about a tick ago
                    return fresh;
                });
                if (!trail.ended()) {
                    trail.add(knife.position(), now);
                    if (knife.isStuck()) {
                        trail.endedAt = now; // landed: the trail stays where it is, and fades
                    }
                }
            }
        }
        TRAILS.forEach((id, trail) -> {
            if (!trail.ended() && !seen.contains(id)) {
                trail.endedAt = now; // it hit something (or went out of sight)
            }
        });
        TRAILS.entrySet().removeIf(entry -> {
            boolean faded = entry.getValue().ended() && now - entry.getValue().endedAt > LIFE_TICKS;
            if (faded && seen.contains(entry.getKey())) {
                DONE.add(entry.getKey());
            }
            return faded;
        });
        DONE.retainAll(seen);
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
        for (boolean core : new boolean[] {false, true}) { // the glows, then the white cores over them
            for (Map.Entry<Integer, Trail> entry : TRAILS.entrySet()) {
                Trail trail = entry.getValue();
                List<Vec3> points = new ArrayList<>(trail.points);
                List<Double> times = new ArrayList<>(trail.times);
                if (!trail.ended() && points.size() >= 2
                        && mc.level.getEntity(entry.getKey()) instanceof ThrownKnife knife) {
                    // up to where the knife is drawn now, if that's ahead of where it was last (it is drawn between
                    // ticks, and at this speed that can be well behind)
                    Vec3 drawn = knife.getPosition(partialTick);
                    Vec3 last = points.get(points.size() - 1);
                    if (drawn.subtract(last).dot(last.subtract(points.get(points.size() - 2))) > 0) {
                        points.add(drawn);
                        times.add(now);
                    }
                }
                drawPath(out, pose, eye, trail, points, times, now, core);
            }
        }
        buffers.endBatch(LightBeams.BEAM);
    }

    /**
     * One trail along its path in steps, from {@link #START_GAP} on, each as bright and thick as is left of it: the fade
     * after the knife landed runs from the old end to the new; before that, only what the knife left over
     * {@link #LIFE_TICKS} ago fades.
     */
    private static void drawPath(VertexConsumer out, Matrix4f pose, Vec3 eye, Trail trail, List<Vec3> points,
                                 List<Double> times, double now, boolean core) {
        double total = 0;
        for (int i = 0; i + 1 < points.size(); i++) {
            total += points.get(i).distanceTo(points.get(i + 1));
        }
        if (total <= START_GAP) {
            return;
        }
        // how far the fade has run since the knife landed: 0 (none) .. 1 + SOFT (the new end gone too)
        double wipe = trail.ended() ? (now - trail.endedAt) / LIFE_TICKS * (1 + SOFT) : 0;
        double clock = trail.ended() ? trail.endedAt : now; // what the trail behind a flying knife is aged by
        double travelled = 0;
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3 a = points.get(i);
            Vec3 b = points.get(i + 1);
            double length = a.distanceTo(b);
            if (length < 1.0e-4) {
                continue;
            }
            LightBeams.Frame frame = LightBeams.Frame.along(b.subtract(a));
            int steps = Math.max(1, (int) Math.ceil(length / STEP));
            double stepLength = length / steps;
            for (int s = 0; s < steps; s++) {
                double along = travelled + (s + 0.5) * stepLength;
                if (along < START_GAP) {
                    continue;
                }
                double u = (along - START_GAP) / (total - START_GAP); // 0 at the old end, 1 at the new
                double age = clock - Mth.lerp((s + 0.5) / steps, times.get(i), times.get(i + 1));
                float left = (float) (Mth.clamp((u + SOFT - wipe) / SOFT, 0, 1)
                        * Mth.clamp((LIFE_TICKS - age) / (LIFE_TICKS / 2), 0, 1));
                if (left <= 0f) {
                    continue;
                }
                float thin = 0.4f + 0.6f * left; // it thins as it fades away
                Vec3 start = a.add(frame.dir().scale(s * stepLength)).subtract(eye);
                if (core) {
                    LightBeams.box(out, pose, frame, start, stepLength, CORE_SIZE * thin, ModColors.KNIFE_TRAIL, left, false);
                } else {
                    LightBeams.box(out, pose, frame, start, stepLength, HALO_SIZE * thin, ModColors.KNIFE_TRAIL, 0.14f * left, false);
                    LightBeams.box(out, pose, frame, start, stepLength, GLOW_SIZE * thin, ModColors.KNIFE_TRAIL, 0.4f * left, false);
                }
            }
            travelled += length;
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TRAILS.clear();
        DONE.clear();
    }
}
