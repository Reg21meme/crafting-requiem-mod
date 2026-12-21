package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.reg21meme.jojo.ModColors;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The ground breaking away during the user's own Time Erase: pieces of the real surface around them
 * (copies of the blocks, with the biome's colours and the light where they were) lift off one after the
 * other and drift up and apart, turning slowly, like rocks floating in space; each leaves a dark hole.
 * Every block edge is inked black, like the ground. When Time Erase ends they slam back into place.
 *
 * <p>Only drawn on the user's screen; the world itself never changes.
 */
final class TimeEraseGround {
    private static final float INK_R = ((ModColors.TIME_ERASE_INK >> 16) & 0xFF) / 255f;
    private static final float INK_G = ((ModColors.TIME_ERASE_INK >> 8) & 0xFF) / 255f;
    private static final float INK_B = (ModColors.TIME_ERASE_INK & 0xFF) / 255f;
    private static final float INK_A = ((ModColors.TIME_ERASE_INK >>> 24) & 0xFF) / 255f;
    private static final int PIECES = 16;
    /** Blocks from the user: the ring the pieces come from (none right under their feet). */
    private static final double INNER = 4.5;
    private static final double OUTER = 15.0;
    /** Seconds for a piece to lift off, and for all of them to slam back at the end. */
    private static final float LIFT_SECONDS = 1.6f;
    private static final float RETURN_SECONDS = 0.25f;

    private record Part(BlockPos pos, BlockState state, boolean top) {}

    private record Piece(List<Part> parts, Vec3 pivot, int light, float delay, float rise, Vec3 drift,
                         Vector3f axis, float spin, float phase) {}

    private static List<Piece> pieces = List.of();
    private static long startedAt;
    private static long endedAt = Long.MIN_VALUE;

    private TimeEraseGround() {}

    /** Cuts the pieces around {@code around}; they start lifting off at game time {@code at}. */
    static void start(ClientLevel level, Vec3 around, long at) {
        RandomSource random = RandomSource.create(at ^ Double.doubleToLongBits(around.x * 31 + around.z));
        List<Piece> made = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < PIECES; i++) {
            double angle = i * golden + random.nextDouble() * 0.6;
            double distance = INNER + (OUTER - INNER) * Math.sqrt(random.nextDouble());
            int cx = Mth.floor(around.x + Math.cos(angle) * distance);
            int cz = Mth.floor(around.z + Math.sin(angle) * distance);
            Piece piece = cut(level, random, cx, cz, angle);
            if (piece != null) {
                made.add(piece);
            }
        }
        pieces = made;
        startedAt = at;
        endedAt = Long.MIN_VALUE;
    }

    /** The pieces slam back into place from game time {@code at}. */
    static void end(long at) {
        if (!pieces.isEmpty()) {
            endedAt = at;
        }
    }

    static void clear() {
        pieces = List.of();
        endedAt = Long.MIN_VALUE;
    }

    /** A roughly round piece of the surface around (cx, cz), thicker in the middle, like a floating rock. */
    // (the client only keeps the MOTION_BLOCKING and WORLD_SURFACE heightmaps; leaves on top are skipped below)
    private static Piece cut(ClientLevel level, RandomSource random, int cx, int cz, double angle) {
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cx, cz) - 1;
        double radius = 1.2 + random.nextDouble() * 1.3;
        List<Part> parts = new ArrayList<>();
        int reach = Mth.ceil(radius);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz) + random.nextDouble() * 0.35;
                if (r > radius) {
                    continue;
                }
                int x = cx + dx;
                int z = cz + dz;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (Math.abs(top - surface) > 1) {
                    continue; // a cliff or a hole: not part of this piece
                }
                int depth = Math.max(1, Math.round((float) ((1 - r / radius) * 3.2)));
                for (int k = 0; k < depth; k++) {
                    BlockPos pos = new BlockPos(x, top - k, z);
                    BlockState state = level.getBlockState(pos);
                    if (!isSolidModel(level, pos, state)) {
                        break;
                    }
                    parts.add(new Part(pos, state, k == 0));
                }
            }
        }
        if (parts.size() < 3) {
            return null;
        }
        double sx = 0;
        double sy = 0;
        double sz = 0;
        for (Part part : parts) {
            sx += part.pos().getX() + 0.5;
            sy += part.pos().getY() + 0.5;
            sz += part.pos().getZ() + 0.5;
        }
        Vec3 pivot = new Vec3(sx / parts.size(), sy / parts.size(), sz / parts.size());
        int light = LevelRenderer.getLightColor(level, new BlockPos(cx, surface + 1, cz));
        Vec3 outward = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(0.4 + random.nextDouble() * 1.4);
        Vector3f axis = new Vector3f((float) -Math.sin(angle), 0f, (float) Math.cos(angle)); // tips away from the user
        axis.add((random.nextFloat() - 0.5f) * 0.6f, 0f, (random.nextFloat() - 0.5f) * 0.6f).normalize();
        return new Piece(List.copyOf(parts), pivot, light, random.nextFloat() * 0.7f, 1.3f + random.nextFloat() * 2.8f,
                outward, axis, 8f + random.nextFloat() * 18f, random.nextFloat() * Mth.TWO_PI);
    }

    private static boolean isSolidModel(ClientLevel level, BlockPos pos, BlockState state) {
        return !state.isAir() && state.getRenderShape() == RenderShape.MODEL && state.getFluidState().isEmpty()
                && !state.hasBlockEntity() && state.isSolidRender(level, pos);
    }

    /** Draws the pieces and their holes (camera-relative, in the level's pose stack). */
    static void render(PoseStack poseStack, Vec3 camera, MultiBufferSource.BufferSource buffers, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (pieces.isEmpty() || mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        float seconds = ((now - startedAt) + partialTick) / 20f;
        float back = 1f;
        if (endedAt != Long.MIN_VALUE) {
            float t = Math.max(0f, ((now - endedAt) + partialTick) / 20f / RETURN_SECONDS); // (end may be scheduled ahead)
            if (t >= 1f) {
                clear();
                return;
            }
            back = 1f - t * t; // falls back faster and faster, then it's in place
        }
        BlockRenderDispatcher blocks = mc.getBlockRenderer();
        VertexConsumer holes = buffers.getBuffer(RenderType.debugQuads());
        for (Piece piece : pieces) {
            float lift = TimeEraseClient.ease((seconds - piece.delay()) / LIFT_SECONDS);
            if (lift <= 0f) {
                continue;
            }
            lift *= back;
            float drift = Math.max(0f, seconds - piece.delay() - LIFT_SECONDS) * 0.12f * back; // keeps floating up slowly
            Vec3 offset = piece.drift().scale(lift).add(0, piece.rise() * lift + drift + 0.12f * lift * Mth.sin(seconds * 1.7f + piece.phase()), 0);
            float angle = piece.spin() * lift + drift * 6f;
            drawHoles(poseStack, camera, holes, piece, lift);
            poseStack.pushPose();
            poseStack.translate(piece.pivot().x - camera.x + offset.x, piece.pivot().y - camera.y + offset.y,
                    piece.pivot().z - camera.z + offset.z);
            poseStack.mulPose(Axis.of(piece.axis()).rotationDegrees(angle));
            for (Part part : piece.parts()) {
                poseStack.pushPose();
                poseStack.translate(part.pos().getX() - piece.pivot().x, part.pos().getY() - piece.pivot().y,
                        part.pos().getZ() - piece.pivot().z);
                drawBlock(mc, blocks, poseStack, buffers, part, piece.light());
                poseStack.popPose();
            }
            poseStack.popPose();
        }
        buffers.endBatch(RenderType.debugQuads());
        buffers.endBatch(Sheets.solidBlockSheet());
        buffers.endBatch(Sheets.cutoutBlockSheet());
        buffers.endBatch(Sheets.translucentCullBlockSheet());
        // the ink goes on last, over the blocks
        VertexConsumer ink = buffers.getBuffer(RenderType.lines());
        for (Piece piece : pieces) {
            float lift = TimeEraseClient.ease((seconds - piece.delay()) / LIFT_SECONDS) * back;
            if (lift <= 0f) {
                continue;
            }
            float drift = Math.max(0f, seconds - piece.delay() - LIFT_SECONDS) * 0.12f * back;
            Vec3 offset = piece.drift().scale(lift).add(0, piece.rise() * lift + drift + 0.12f * lift * Mth.sin(seconds * 1.7f + piece.phase()), 0);
            poseStack.pushPose();
            poseStack.translate(piece.pivot().x - camera.x + offset.x, piece.pivot().y - camera.y + offset.y,
                    piece.pivot().z - camera.z + offset.z);
            poseStack.mulPose(Axis.of(piece.axis()).rotationDegrees(piece.spin() * lift + drift * 6f));
            for (Part part : piece.parts()) {
                double x = part.pos().getX() - piece.pivot().x;
                double y = part.pos().getY() - piece.pivot().y;
                double z = part.pos().getZ() - piece.pivot().z;
                LevelRenderer.renderLineBox(poseStack, ink, x, y, z, x + 1, y + 1, z + 1, INK_R, INK_G, INK_B, INK_A);
            }
            poseStack.popPose();
        }
        buffers.endBatch(RenderType.lines());
    }

    private static void drawBlock(Minecraft mc, BlockRenderDispatcher blocks, PoseStack poseStack,
                                  MultiBufferSource buffers, Part part, int light) {
        BlockState state = part.state();
        BakedModel model = blocks.getBlockModel(state);
        int tint = mc.getBlockColors().getColor(state, mc.level, part.pos(), 0);
        float r = tint == -1 ? 1f : ((tint >> 16) & 0xFF) / 255f;
        float g = tint == -1 ? 1f : ((tint >> 8) & 0xFF) / 255f;
        float b = tint == -1 ? 1f : (tint & 0xFF) / 255f;
        for (RenderType type : model.getRenderTypes(state, RandomSource.create(42), ModelData.EMPTY)) {
            blocks.getModelRenderer().renderModel(poseStack.last(), buffers.getBuffer(RenderTypeHelper.getEntityRenderType(type, false)),
                    state, model, r, g, b, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
        }
    }

    /** A dark hole just above each top block the piece took, fading in as it lifts off. */
    private static void drawHoles(PoseStack poseStack, Vec3 camera, VertexConsumer holes, Piece piece, float lift) {
        int colour = ModColors.TIME_ERASE_HOLE;
        int alpha = Math.round(((colour >>> 24) & 0xFF) * Math.min(1f, lift * 3f));
        int r = (colour >> 16) & 0xFF;
        int g = (colour >> 8) & 0xFF;
        int b = colour & 0xFF;
        Matrix4f pose = poseStack.last().pose();
        for (Part part : piece.parts()) {
            if (!part.top()) {
                continue;
            }
            float x = (float) (part.pos().getX() - camera.x);
            float y = (float) (part.pos().getY() + 1.002 - camera.y);
            float z = (float) (part.pos().getZ() - camera.z);
            holes.addVertex(pose, x, y, z).setColor(r, g, b, alpha);
            holes.addVertex(pose, x, y, z + 1).setColor(r, g, b, alpha);
            holes.addVertex(pose, x + 1, y, z + 1).setColor(r, g, b, alpha);
            holes.addVertex(pose, x + 1, y, z).setColor(r, g, b, alpha);
        }
    }
}
