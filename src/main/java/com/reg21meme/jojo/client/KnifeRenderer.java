package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.reg21meme.jojo.entity.ThrownKnife;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * A thrown knife: the knife model pointing the way it flies (like an arrow), its tip a little ahead of where it is, so a
 * knife stuck in a block has its tip buried; it quivers as it sticks. Its trail is {@link KnifeTrails}.
 */
public class KnifeRenderer extends EntityRenderer<ThrownKnife> {
    /** How far ahead of the knife's position its tip is (an arrow stops 0.05 short of the block). */
    private static final float TIP_AHEAD = 0.12f;

    public KnifeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ThrownKnife knife, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, knife.yRotO, knife.getYRot()) - 90f));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, knife.xRotO, knife.getXRot())));
        float shake = knife.shakeTime - partialTick;
        if (shake > 0f) {
            pose.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3f) * shake));
        }
        pose.translate(TIP_AHEAD, 0f, 0f);
        KnifeThrowClient.renderKnife(pose, buffers, light, KnifeThrowClient.TIP_X);
        pose.popPose();
        super.render(knife, entityYaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownKnife knife) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
