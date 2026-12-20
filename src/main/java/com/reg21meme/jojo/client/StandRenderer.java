package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.StandManager;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

/**
 * Renders a humanoid Stand from its GeckoLib files (geo/entity/&lt;name&gt;.geo.json,
 * textures/entity/&lt;name&gt;.png, animations/entity/&lt;name&gt;.animation.json).
 *
 * <ul>
 *   <li>Only players who have a Stand can see Stands.</li>
 *   <li>Every frame the Stand is placed from its owner's interpolated position, so it follows smoothly.</li>
 *   <li>It fades in while coming out of the owner's body and fades out going back in.</li>
 * </ul>
 */
public class StandRenderer extends GeoEntityRenderer<StandEntity> {
    /** Humanoid Stands are exactly player sized (the player model renders at 15/16 scale). */
    public static final float PLAYER_SCALE = 0.9375f;

    public StandRenderer(EntityRendererProvider.Context context, String name) {
        super(context, new DefaultedEntityGeoModel<>(CraftingRequiem.id(name)));
        withScale(PLAYER_SCALE);
        this.shadowRadius = 0f;
    }

    @Override
    public boolean shouldRender(StandEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        Player viewer = Minecraft.getInstance().player;
        if (viewer == null || !StandManager.data(viewer).hasStand()) {
            return false; // only Stand users can see Stands
        }
        return super.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public void render(StandEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        Player owner = entity.getOwner();
        if (owner == null) {
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float progress = entity.getEmergeProgress(partialTick);
        if (owner == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson() && progress < 1f) {
            return; // don't fill the owner's screen while it passes through their head
        }
        Vec3 target = StandEntity.followPosition(owner.getPosition(partialTick), ownerYaw(owner, partialTick), progress);
        Vec3 offset = target.subtract(entity.getPosition(partialTick));
        poseStack.pushPose();
        poseStack.translate(offset.x, offset.y, offset.z);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    @Override
    protected void applyRotations(StandEntity entity, PoseStack poseStack, float ageInTicks, float rotationYaw,
                                  float partialTick, float nativeScale) {
        // GeckoLib only turns living entities; Stands face the way their owner's body faces
        Player owner = entity.getOwner();
        float yaw = owner != null ? ownerYaw(owner, partialTick) : Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(180f - yaw));
    }

    private static float ownerYaw(Player owner, float partialTick) {
        return Mth.rotLerp(partialTick, owner.yBodyRotO, owner.yBodyRot);
    }

    @Override
    public Color getRenderColor(StandEntity entity, float partialTick, int packedLight) {
        int alpha = Mth.clamp(Math.round(entity.getEmergeProgress(partialTick) * 255f), 0, 255);
        int tint = ModColors.STAND_TINT;
        return Color.ofARGB(alpha, (tint >> 16) & 0xFF, (tint >> 8) & 0xFF, tint & 0xFF);
    }

    @Nullable
    @Override
    public RenderType getRenderType(StandEntity entity, ResourceLocation texture, @Nullable MultiBufferSource bufferSource,
                                    float partialTick) {
        return entity.getEmergeProgress(partialTick) < 1f
                ? RenderType.entityTranslucent(texture)
                : RenderType.entityCutoutNoCull(texture);
    }
}
