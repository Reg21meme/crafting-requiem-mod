package com.reg21meme.jojo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.entity.StandEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws see-through Stands after the rest of the world.
 *
 * <p>A see-through Stand writes depth (so its own overlapping parts don't flicker, see
 * {@link StandRenderTypes}). Drawn among the other entities, which are drawn in no particular order,
 * it would hide anything drawn after it that stands behind it, such as a creeper in front of its owner.
 * So {@link StandRenderer} only queues a see-through Stand, and this draws the queue once everything
 * behind it is on screen: after the weather, or with Fabulous graphics after the particles (from there
 * on, Fabulous draws into layers that no longer know the world's depth, so the Stand would show
 * through walls).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class StandGhostPass {
    private record Queued(StandEntity stand, float partialTick) {}

    private static final List<Queued> QUEUE = new ArrayList<>();
    private static boolean drawing;

    private StandGhostPass() {}

    /** True while this pass is drawing: then the renderer draws instead of queueing. */
    static boolean isDrawing() {
        return drawing;
    }

    static void queue(StandEntity stand, float partialTick) {
        QUEUE.add(new Queued(stand, partialTick));
    }

    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            QUEUE.clear(); // the first stage of a frame: nothing left over from a frame that stopped early
            return;
        }
        boolean fabulous = Minecraft.useShaderTransparency();
        RenderLevelStageEvent.Stage last = fabulous
                ? RenderLevelStageEvent.Stage.AFTER_PARTICLES
                : RenderLevelStageEvent.Stage.AFTER_WEATHER;
        if (stage != last || QUEUE.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        drawing = true;
        try {
            for (Queued queued : QUEUE) {
                StandEntity stand = queued.stand();
                float partialTick = queued.partialTick();
                // exactly what the level renderer passes for an entity
                double x = Mth.lerp(partialTick, stand.xOld, stand.getX()) - camera.x;
                double y = Mth.lerp(partialTick, stand.yOld, stand.getY()) - camera.y;
                double z = Mth.lerp(partialTick, stand.zOld, stand.getZ()) - camera.z;
                float yaw = Mth.lerp(partialTick, stand.yRotO, stand.getYRot());
                dispatcher.render(stand, x, y, z, yaw, partialTick, poseStack, buffers,
                        dispatcher.getPackedLightCoords(stand, partialTick));
            }
            buffers.endLastBatch(); // draw it now, at this stage
        } finally {
            drawing = false;
            QUEUE.clear();
        }
        if (!fabulous) {
            RenderSystem.depthMask(false); // the weather stage runs with depth writes off: leave it as it was
        }
    }
}
