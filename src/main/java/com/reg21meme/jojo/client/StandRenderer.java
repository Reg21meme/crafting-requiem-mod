package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import com.reg21meme.jojo.stand.madeinheaven.AcceleratedRush;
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
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

/**
 * Renders a humanoid Stand from its GeckoLib files (geo/entity/&lt;name&gt;.geo.json,
 * textures/entity/&lt;name&gt;.png, animations/entity/&lt;name&gt;.animation.json).
 *
 * <ul>
 *   <li>Only players who have a Stand can see Stands.</li>
 *   <li>It is drawn where the entity's client-side follow puts it: trailing a little behind its spot
 *       when the owner moves or turns, turning after the owner, and leaning into their movement.</li>
 *   <li>It fades in while coming out of the owner's body and fades out going back in.</li>
 *   <li>In first person its owner sees it see-through ({@link #FIRST_PERSON_OPACITY}), so it never
 *       hides what is in front of them when it steps in front to attack or block, and it fades out
 *       completely while it passes right by their eyes ({@link #NEAR_HIDDEN}). Everyone else, and the
 *       owner in third person, sees it solid.</li>
 *   <li>A see-through Stand is drawn in two passes so its overlapping parts don't flicker
 *       ({@link StandRenderTypes}, {@link StandGhostLayer}), after the rest of the world
 *       ({@link StandGhostPass}), so it never hides what is behind it.</li>
 *   <li>Its head turns toward where the owner looks ({@link StandModel}).</li>
 *   <li>An S-tier Stand's glowing parts shine in the dark ({@link StandGlowLayer}).</li>
 * </ul>
 */
public class StandRenderer extends GeoEntityRenderer<StandEntity> {
    /** Humanoid Stands are exactly player sized (the player model renders at 15/16 scale). */
    public static final float PLAYER_SCALE = 0.9375f;
    /** The Stand leans about this height (model units, about waist height). */
    private static final float LEAN_PIVOT = 1.0f;
    /** How opaque its owner sees their own Stand in first person (1 = solid). */
    public static final float FIRST_PERSON_OPACITY = 0.35f;
    /**
     * In first person, the Stand is hidden while its upper body is closer than this to the camera (in
     * blocks), and fully see-through again from {@link #NEAR_VISIBLE}: when it darts from behind its owner
     * to the front it passes right by their eyes, and would fill the screen for a moment.
     */
    private static final double NEAR_HIDDEN = 0.5;
    private static final double NEAR_VISIBLE = 0.8;
    /** Height of the Stand's upper body above its feet, in blocks, for that distance. */
    private static final double UPPER_BODY = 1.55;

    public StandRenderer(EntityRendererProvider.Context context, String name) {
        this(context, name, PLAYER_SCALE);
    }

    /** @param scale how big its model is drawn (humanoid Stands: {@link #PLAYER_SCALE}) */
    public StandRenderer(EntityRendererProvider.Context context, String name, float scale) {
        super(context, new StandModel(CraftingRequiem.id(name)));
        withScale(scale);
        this.shadowRadius = 0f;
        addRenderLayer(new StandGhostLayer(this));
        addRenderLayer(new StandGlowLayer(this));
    }

    @Override
    public boolean shouldRender(StandEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        Player viewer = Minecraft.getInstance().player;
        if (viewer == null || !StandManager.data(viewer).hasStand()) {
            return false; // only Stand users can see Stands
        }
        Player owner = entity.getOwner();
        if (owner != null && owner != viewer && ErasedPlayers.isErased(owner)) {
            return false; // an erased player's Stand is erased too
        }
        if (owner != null && AcceleratedRush.isRushing(owner)) {
            return false; // gone with its user, who is dashing about (Accelerated Rush)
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
        float opacity = opacity(entity, partialTick);
        if (opacity < 0.01f) {
            return; // faded out completely
        }
        if (opacity < 1f && !StandGhostPass.isDrawing()) {
            StandGhostPass.queue(entity, partialTick); // drawn after the rest of the world
            return;
        }
        Vec3 drawn = entity.getRenderPosition(partialTick);
        if (drawn == null) {
            drawn = StandEntity.followPosition(owner.getPosition(partialTick), ownerYaw(owner, partialTick), progress);
        }
        Vec3 offset = drawn.subtract(entity.getPosition(partialTick)).add(turnShift(entity, partialTick));
        poseStack.pushPose();
        poseStack.translate(offset.x, offset.y, offset.z);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    @Override
    protected void applyRotations(StandEntity entity, PoseStack poseStack, float ageInTicks, float rotationYaw,
                                  float partialTick, float nativeScale) {
        // GeckoLib only turns living entities; Stands turn after the way their owner's body faces, plus the turn
        // their guard gives them (Made in Heaven's body across its owner's front)
        float yaw = facingYaw(entity, partialTick) + entity.getGuardTurn(partialTick);
        poseStack.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        // lean into the owner's movement; the model faces -Z here, so a negative X turn tips it forward
        float lean = entity.getLean(partialTick);
        if (lean != 0f) {
            poseStack.translate(0, LEAN_PIVOT, 0);
            poseStack.mulPose(Axis.XP.rotationDegrees(-lean));
            poseStack.translate(0, -LEAN_PIVOT, 0);
        }
    }

    private static float facingYaw(StandEntity entity, float partialTick) {
        return entity.getRenderPosition(partialTick) != null
                ? entity.getRenderYaw(partialTick)
                : Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
    }

    /**
     * The model turns round its origin; this moves it so it turns round the middle of its body instead
     * ({@link StandType.Guard#turnPivot}), which then stays where it was: the pivot sits behind the origin, at
     * {@code -facing * pivot}, and turning carries it to {@code -turnedFacing * pivot}.
     */
    private static Vec3 turnShift(StandEntity entity, float partialTick) {
        float turn = entity.getGuardTurn(partialTick);
        double pivot = entity.guardPlacement().turnPivot();
        if (turn == 0f || pivot == 0.0) {
            return Vec3.ZERO;
        }
        float yaw = facingYaw(entity, partialTick);
        return facing(yaw + turn).subtract(facing(yaw)).scale(pivot);
    }

    /** The horizontal way an entity with this yaw faces. */
    private static Vec3 facing(float yaw) {
        double rad = Math.toRadians(yaw);
        return new Vec3(-Math.sin(rad), 0, Math.cos(rad));
    }

    private static float ownerYaw(Player owner, float partialTick) {
        return Mth.rotLerp(partialTick, owner.yBodyRotO, owner.yBodyRot);
    }

    /**
     * 0..1: the emerge fade; when its owner looks out in first person, also times
     * {@link #FIRST_PERSON_OPACITY} and the fade near the camera.
     */
    private static float opacity(StandEntity entity, float partialTick) {
        float opacity = entity.getEmergeProgress(partialTick);
        Minecraft mc = Minecraft.getInstance();
        Player owner = entity.getOwner();
        if (owner != null && owner == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
            Vec3 drawn = entity.getRenderPosition(partialTick);
            if (drawn == null) {
                drawn = entity.getPosition(partialTick);
            }
            double distance = mc.gameRenderer.getMainCamera().getPosition().distanceTo(drawn.add(0, UPPER_BODY, 0));
            float near = (float) Mth.clamp((distance - NEAR_HIDDEN) / (NEAR_VISIBLE - NEAR_HIDDEN), 0.0, 1.0);
            opacity *= FIRST_PERSON_OPACITY * near * near * (3f - 2f * near);
        }
        return opacity;
    }

    /** Whether the Stand is drawn see-through this frame (then in two passes, see {@link StandRenderTypes}). */
    public boolean isSeeThrough(StandEntity entity, float partialTick) {
        return opacity(entity, partialTick) < 1f;
    }

    @Override
    public Color getRenderColor(StandEntity entity, float partialTick, int packedLight) {
        int alpha = Mth.clamp(Math.round(opacity(entity, partialTick) * 255f), 0, 255);
        int tint = ModColors.STAND_TINT;
        return Color.ofARGB(alpha, (tint >> 16) & 0xFF, (tint >> 8) & 0xFF, tint & 0xFF);
    }

    @Nullable
    @Override
    public RenderType getRenderType(StandEntity entity, ResourceLocation texture, @Nullable MultiBufferSource bufferSource,
                                    float partialTick) {
        // see-through: this pass only writes depth; StandGhostLayer then draws the colour
        return isSeeThrough(entity, partialTick)
                ? StandRenderTypes.ghostDepth(texture)
                : RenderType.entityCutoutNoCull(texture);
    }
}
