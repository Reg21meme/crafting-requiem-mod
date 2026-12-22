package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.network.UniverseResetCracksPayload;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Universe Reset's cracks, for its user only (the server only tells them): everything they have hit during it is drawn
 * cracked, with Minecraft's own block-mining cracks (10 stages), growing with the hits stored on it. Fully cracked is
 * the 10-heart cap after its armor: more hits add nothing (the user's ask: to see it instead of guessing).
 *
 * <p>A render layer on every living entity's renderer draws its model again with the crack texture, multiplied over
 * it (the mining overlay's blending). The cracks follow the model's own texture coordinates, so they stay on the body
 * as it moves: {@link #CRACK_TILES} crack textures across its skin, about one per block for a 64-wide skin.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class UniverseResetCracks {
    /** How many crack textures fit across an entity's skin texture. */
    private static final float CRACK_TILES = 4f;
    private static final int STAGES = 10;

    /** How cracked each entity is, by id: the share (0..1) of the cap. */
    private static final Map<Integer, Float> SHARES = new HashMap<>();

    private UniverseResetCracks() {}

    public static void onPayload(UniverseResetCracksPayload payload) {
        if (payload.entity() < 0) {
            SHARES.clear();
        } else if (payload.share() <= 0f) {
            SHARES.remove(payload.entity());
        } else {
            SHARES.put(payload.entity(), payload.share());
        }
    }

    /** The mining crack stage (0..9) to draw on {@code entity}, or -1 for none. */
    static int stage(Entity entity) {
        if (SHARES.isEmpty()) {
            return -1;
        }
        Float share = SHARES.get(entity.getId());
        if (share == null || share <= 0f) {
            return -1;
        }
        return Mth.clamp((int) Math.ceil(share * STAGES) - 1, 0, STAGES - 1);
    }

    static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (EntityType<?> type : event.getEntityTypes()) {
            addTo(event.getRenderer(type));
        }
        for (PlayerSkin.Model skin : event.getSkins()) {
            addTo(event.getSkin(skin));
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"}) // every living renderer, whatever its entity and model
    private static void addTo(@Nullable EntityRenderer<?> renderer) {
        if (renderer instanceof LivingEntityRenderer living) {
            living.addLayer(new CrackLayer(living));
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        SHARES.clear();
    }

    private static final class CrackLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
        CrackLayer(RenderLayerParent<T, M> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing,
                           float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            int stage = stage(entity);
            if (stage < 0 || entity.isInvisible()) {
                return;
            }
            VertexConsumer cracks = new TiledUv(buffers.getBuffer(ModelBakery.DESTROY_TYPES.get(stage)), CRACK_TILES);
            getParentModel().renderToBuffer(poseStack, cracks, light, OverlayTexture.NO_OVERLAY);
        }
    }

    /** Passes the model's vertices on with its texture coordinates scaled (the crack texture repeats) and no tint. */
    private record TiledUv(VertexConsumer delegate, float tiles) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(255, 255, 255, 255);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u * tiles, v * tiles);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
