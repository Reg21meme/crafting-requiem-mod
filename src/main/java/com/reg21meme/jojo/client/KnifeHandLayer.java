package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;

/** The knives in a throwing player's hand, from when they come out of the pocket until they're thrown (third person). */
final class KnifeHandLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    KnifeHandLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!KnifeThrowClient.knivesInHand(KnifeThrowClient.progress(player, partialTick))) {
            return;
        }
        HumanoidArm arm = player.getMainArm();
        pose.pushPose();
        getParentModel().translateToHand(arm, pose);
        KnifeThrowClient.renderKnivesInHand(pose, buffers, light, arm);
        pose.popPose();
    }
}
