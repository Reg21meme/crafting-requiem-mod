package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.reg21meme.jojo.entity.CalamityObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.MinecartModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

/**
 * Draws what Wonder of U's Calamity drops on a chaser: its block, as a falling block is drawn (a branch tumbling end
 * over end, dripstone as a stalactite of two), or a minecart.
 */
public class CalamityObjectRenderer extends EntityRenderer<CalamityObject> {
    private static final ResourceLocation MINECART = ResourceLocation.withDefaultNamespace("textures/entity/minecart.png");
    /** A tumbling branch turns this many degrees a tick. */
    private static final float TUMBLE_DEGREES = 24f;

    private final BlockRenderDispatcher blocks;
    private final MinecartModel<CalamityObject> minecart;

    public CalamityObjectRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blocks = context.getBlockRenderDispatcher();
        this.minecart = new MinecartModel<>(context.bakeLayer(ModelLayers.MINECART));
        this.shadowRadius = 0.4f;
    }

    @Override
    public void render(CalamityObject object, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        if (object.getKind() == CalamityObject.MINECART) {
            pose.translate(0, 0.375, 0);
            pose.mulPose(Axis.YP.rotationDegrees(180f - yaw));
            pose.scale(-1f, -1f, 1f);
            minecart.setupAnim(object, 0, 0, -0.1f, 0, 0);
            minecart.renderToBuffer(pose, buffers.getBuffer(minecart.renderType(MINECART)), light, OverlayTexture.NO_OVERLAY);
        } else {
            BlockState state = object.getState();
            pose.translate(0, 0.5, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            if (object.tumbles()) {
                pose.mulPose(Axis.XP.rotationDegrees((object.tickCount + partialTicks) * TUMBLE_DEGREES));
            }
            pose.translate(-0.5, -0.5, -0.5);
            blocks.renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            if (state.is(Blocks.POINTED_DRIPSTONE)) { // a stalactite, not a lone tip
                pose.translate(0, 1, 0);
                blocks.renderSingleBlock(state.setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.FRUSTUM)
                        .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN), pose, buffers, light, OverlayTexture.NO_OVERLAY);
            }
        }
        pose.popPose();
        super.render(object, yaw, partialTicks, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(CalamityObject object) {
        return object.getKind() == CalamityObject.MINECART ? MINECART : TextureAtlas.LOCATION_BLOCKS;
    }
}
