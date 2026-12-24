package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.network.TimeEraseViewPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The ghosts of the user's Time Erase: a see-through red copy of every captured mob and player, standing
 * where it will be snapped back to and facing the way it will face, so the user doesn't have to remember.
 * They are drawn last and over everything (even through walls), in their own model's shape but one flat
 * colour, standing still ({@link FlatGhosts}).
 */
final class TimeEraseGhosts {
    private TimeEraseGhosts() {}

    static void render(PoseStack poseStack, Vec3 camera, MultiBufferSource.BufferSource buffers, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || TimeEraseClient.ghosts().isEmpty()) {
            return;
        }
        List<FlatGhosts.Ghost> ghosts = new ArrayList<>();
        for (TimeEraseViewPayload.Ghost ghost : TimeEraseClient.ghosts()) {
            Entity entity = mc.level.getEntity(ghost.entityId());
            if (entity != null && entity.isAlive()) { // standing still, facing where it will face
                ghosts.add(new FlatGhosts.Ghost(entity, ghost.x(), ghost.y(), ghost.z(), ghost.yRot(), ghost.yRot(),
                        ghost.headRot(), ghost.xRot(), 0f, 0f, 0f, ModColors.TIME_ERASE_GHOST, false));
            }
        }
        FlatGhosts.render(ghosts, poseStack, camera, buffers, partialTick);
    }
}
