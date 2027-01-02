package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.reg21meme.jojo.entity.LiftedBlock;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a block Wonder of U's Object Strike lifted, as a falling block is drawn, round its middle: turning slowly while
 * it floats beside its user, tumbling end over end once it is flung or drops.
 */
public class LiftedBlockRenderer extends EntityRenderer<LiftedBlock> {
    /** Degrees a tick it turns while it floats, and tumbles once it flies. */
    private static final float SPIN_DEGREES = 3f;
    private static final float TUMBLE_DEGREES = 20f;
    /** A slight tilt while it floats, so it shows two of its sides and its top. */
    private static final float FLOAT_TILT = 12f;

    private final BlockRenderDispatcher blocks;

    public LiftedBlockRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blocks = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.4f;
    }

    @Override
    public void render(LiftedBlock block, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = block.tickCount + partialTicks;
        pose.pushPose();
        pose.translate(0, block.getBbHeight() / 2, 0);
        pose.mulPose(Axis.YP.rotationDegrees(age * SPIN_DEGREES));
        if (block.isFloating()) {
            pose.mulPose(Axis.XP.rotationDegrees(FLOAT_TILT));
        } else {
            pose.mulPose(Axis.XP.rotationDegrees(age * TUMBLE_DEGREES));
        }
        pose.translate(-0.5, -0.5, -0.5);
        blocks.renderSingleBlock(block.getState(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(block, yaw, partialTicks, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(LiftedBlock block) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
