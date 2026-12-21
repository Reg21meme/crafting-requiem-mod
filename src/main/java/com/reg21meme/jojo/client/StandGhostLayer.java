package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reg21meme.jojo.entity.StandEntity;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * The second pass of a see-through Stand (see {@link StandRenderTypes}): after the main pass has
 * written the Stand's depth, this draws it again, in the same pose, with see-through colour on its
 * front-most faces only.
 */
public class StandGhostLayer extends GeoRenderLayer<StandEntity> {
    private final StandRenderer standRenderer;

    public StandGhostLayer(StandRenderer renderer) {
        super(renderer);
        this.standRenderer = renderer;
    }

    @Override
    public void render(PoseStack poseStack, StandEntity stand, BakedGeoModel model, @Nullable RenderType renderType,
                       MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        if (!standRenderer.isSeeThrough(stand, partialTick)) {
            return;
        }
        RenderType colour = StandRenderTypes.ghostColour(standRenderer.getTextureLocation(stand));
        standRenderer.reRender(model, poseStack, bufferSource, stand, colour, bufferSource.getBuffer(colour), partialTick,
                packedLight, packedOverlay, standRenderer.getRenderColor(stand, partialTick, packedLight).argbInt());
    }
}
