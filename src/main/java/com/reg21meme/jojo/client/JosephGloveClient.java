package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Joseph's Glove is worn, not held: it is drawn as one more layer over the arm of the hand holding it, a little bigger
 * than a sleeve, so it sits over any skin. In third person a render layer on both player models; in first person the
 * hand holding it is drawn as an empty hand ({@code client/mixin/ItemInHandRendererMixin}) with the glove over it
 * ({@link #onRenderArm}, which every first-person arm goes through, Knife Throw's throwing arm too). The arm hangs as
 * with an empty hand, and the item model shows nothing in the hand. Textures: {@code tools/joseph_glove/make_joseph_glove.py}, in
 * the player skin's layout (the sleeves' places), wide and slim.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class JosephGloveClient {
    /** How far the glove stands off the arm, in pixels (a sleeve: 0.25). The script's GLOVE_GROW. */
    static final float GROW = 0.35f;
    private static final ResourceLocation WIDE = CraftingRequiem.id("textures/entity/joseph_glove.png");
    private static final ResourceLocation SLIM = CraftingRequiem.id("textures/entity/joseph_glove_slim.png");
    private static final ModelPart WIDE_RIGHT = part(false, true);
    private static final ModelPart WIDE_LEFT = part(false, false);
    private static final ModelPart SLIM_RIGHT = part(true, true);
    private static final ModelPart SLIM_LEFT = part(true, false);

    /** The arm's box as {@code PlayerModel} makes it, grown, on the sleeve's place in the texture. */
    private static ModelPart part(boolean slim, boolean right) {
        MeshDefinition mesh = new MeshDefinition();
        int width = slim ? 3 : 4;
        float x = right ? 1 - width : -1; // the right arm's box ends at x 1, the left's starts at -1
        mesh.getRoot().addOrReplaceChild("glove", CubeListBuilder.create().texOffs(right ? 40 : 48, right ? 32 : 48)
                .addBox(x, -2f, -2f, width, 12f, 4f, new CubeDeformation(GROW)), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("glove");
    }

    /** Whether the hand on that arm holds the glove. */
    public static boolean wears(LivingEntity entity, HumanoidArm arm) {
        InteractionHand hand = arm == entity.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        return entity.getItemInHand(hand).is(ModItems.JOSEPH_GLOVE);
    }

    /** The glove over one of the model's arms, posed as that arm is now. */
    private static void draw(PlayerModel<?> model, boolean slim, HumanoidArm arm, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        boolean right = arm == HumanoidArm.RIGHT;
        ModelPart glove = slim ? (right ? SLIM_RIGHT : SLIM_LEFT) : (right ? WIDE_RIGHT : WIDE_LEFT);
        glove.copyFrom(right ? model.rightArm : model.leftArm);
        glove.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(slim ? SLIM : WIDE)), light, overlay);
    }

    /** Whether {@link #onRenderArm} is drawing the arm itself (the event it fires again lets vanilla draw it). */
    private static boolean drawingArm;

    /**
     * A first-person arm (fired by {@code PlayerRenderer.renderRightHand}/{@code renderLeftHand}, before they pose and
     * draw it): with the glove on, the arm is drawn here (through the same call, the event it fires again passing
     * through), then the glove over it, once drawing has posed the arm part.
     */
    @SubscribeEvent
    static void onRenderArm(RenderArmEvent event) {
        AbstractClientPlayer player = event.getPlayer();
        HumanoidArm arm = event.getArm();
        if (drawingArm || !wears(player, arm)) {
            return;
        }
        event.setCanceled(true);
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        PoseStack pose = event.getPoseStack();
        drawingArm = true;
        try {
            if (arm == HumanoidArm.RIGHT) {
                renderer.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
            } else {
                renderer.renderLeftHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
            }
        } finally {
            drawingArm = false;
        }
        draw(renderer.getModel(), player.getSkin().model() == PlayerSkin.Model.SLIM, arm, pose,
                event.getMultiBufferSource(), event.getPackedLight(), OverlayTexture.NO_OVERLAY);
    }

    /** The glove layer on both player models (wide and slim arms). */
    static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new Layer(renderer, skin == PlayerSkin.Model.SLIM));
            }
        }
    }

    /** The arm hangs as with an empty hand (not held out like an item). */
    static void registerExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return HumanoidModel.ArmPose.EMPTY;
            }
        }, ModItems.JOSEPH_GLOVE.get());
    }

    private static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private final boolean slim;

        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
            super(parent);
            this.slim = slim;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
                           float headPitch) {
            for (HumanoidArm arm : HumanoidArm.values()) {
                if (wears(player, arm)) {
                    draw(getParentModel(), slim, arm, pose, buffers, light, LivingEntityRenderer.getOverlayCoords(player, 0f));
                }
            }
        }
    }

    private JosephGloveClient() {}
}
