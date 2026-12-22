package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Made in Heaven's blocky white light (Accelerated Rush's beams, the thrown knives' trails): square beams built of
 * steps that get brighter toward the head, drawn relative to the camera into {@link #BEAM}.
 */
final class LightBeams {
    /** A beam is built of steps this long (by default), each one brighter toward the head; it grows a step at a time. */
    static final float STEP = 0.5f;

    /**
     * Ordinary see-through blending, so the light is white whatever is behind it (added light, like a beacon's, came
     * out lime over grass); written in order (glows, then cores over them) and drawn at once. No depth write: walls in
     * front still hide it.
     */
    static final RenderType BEAM = RenderType.create("craftingrequiem_light_beam",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false));

    private LightBeams() {}

    /**
     * A square beam {@code size} across from {@code from} toward {@code to} (relative to the camera), {@code shown} of the
     * way (0..1, rounded up to whole {@link #STEP}s), in steps that get brighter toward the head (from {@code tail}).
     */
    static void beam(VertexConsumer out, Matrix4f pose, Vec3 from, Vec3 to, double shown, float size,
                     int colour, float alpha, float tail) {
        beam(out, pose, from, to, shown, size, colour, alpha, tail, STEP);
    }

    /** {@link #beam(VertexConsumer, Matrix4f, Vec3, Vec3, double, float, int, float, float)} in steps {@code step} long. */
    static void beam(VertexConsumer out, Matrix4f pose, Vec3 from, Vec3 to, double shown, float size,
                     int colour, float alpha, float tail, float step) {
        Vec3 along = to.subtract(from);
        double length = along.length();
        if (length < 1.0e-4) {
            return;
        }
        Frame frame = Frame.along(along);
        int steps = Math.max(1, (int) Math.ceil(length / step));
        int lit = Mth.clamp((int) Math.ceil(shown * steps - 1.0e-6), 1, steps);
        double stepLength = length / steps;
        for (int i = 0; i < lit; i++) {
            float brightness = lit == 1 ? 1f : tail + (1f - tail) * i / (lit - 1);
            Vec3 start = from.add(frame.dir.scale(i * stepLength));
            box(out, pose, frame, start, stepLength, size, colour, alpha * brightness, i == 0 || i == lit - 1);
        }
    }

    /** Which way a beam runs, and two directions square to it and to each other (one level, where it can be). */
    record Frame(Vec3 dir, Vec3 side, Vec3 up) {
        static Frame along(Vec3 along) {
            Vec3 dir = along.lengthSqr() < 1.0e-10 ? new Vec3(1, 0, 0) : along.normalize();
            Vec3 side = dir.cross(new Vec3(0, 1, 0));
            if (side.lengthSqr() < 1.0e-6) {
                side = dir.cross(new Vec3(1, 0, 0)); // straight up or down
            }
            side = side.normalize();
            return new Frame(dir, side, side.cross(dir).normalize());
        }
    }

    /**
     * A box {@code length} long from {@code start} along the frame, {@code size} square across: its four long faces,
     * and its two ends if {@code ends} (the steps of a beam leave out the faces between them).
     */
    static void box(VertexConsumer out, Matrix4f pose, Frame frame, Vec3 start, double length, float size,
                    int colour, float alpha, boolean ends) {
        Vec3 s = frame.side.scale(size / 2);
        Vec3 u = frame.up.scale(size / 2);
        Vec3 end = start.add(frame.dir.scale(length));
        Vec3[] ring = {s.add(u), s.subtract(u), s.scale(-1).subtract(u), s.scale(-1).add(u)};
        for (int i = 0; i < 4; i++) {
            Vec3 a = ring[i];
            Vec3 b = ring[(i + 1) % 4];
            vertex(out, pose, start.add(a), colour, alpha);
            vertex(out, pose, start.add(b), colour, alpha);
            vertex(out, pose, end.add(b), colour, alpha);
            vertex(out, pose, end.add(a), colour, alpha);
        }
        if (ends) {
            for (Vec3 at : new Vec3[] {start, end}) {
                for (Vec3 corner : ring) {
                    vertex(out, pose, at.add(corner), colour, alpha);
                }
            }
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 at, int colour, float alpha) {
        out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(FastColor.ARGB32.red(colour),
                FastColor.ARGB32.green(colour), FastColor.ARGB32.blue(colour), Math.round(Mth.clamp(alpha, 0f, 1f) * 255));
    }
}
