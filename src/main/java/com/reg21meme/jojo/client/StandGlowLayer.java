package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.StandType;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * An S-tier Stand's glow ({@link com.reg21meme.jojo.stand.StandTier#glows}): its glow map
 * ({@code textures/entity/<name>_glowmask.png}, painted by its model script) drawn over it full-bright, so its glowing
 * parts shine in the dark (Made in Heaven: every clock dial, the red eyes, the feathers' tips and the gold tube fully,
 * the skin faintly). The map's alpha says how much each texel glows.
 *
 * <p>It is drawn with the Stand's own colour, so it fades with it (coming out, going back in, and see-through in first
 * person). It writes no depth and only draws where its face is as near as the depth there, so over a see-through
 * Stand (whose first pass wrote its front faces' depth, {@link StandRenderTypes}) it lands on the front faces only,
 * like the see-through colour, and never on parts behind them.
 */
public class StandGlowLayer extends GeoRenderLayer<StandEntity> {
    private static final Function<ResourceLocation, ResourceLocation> GLOW_MAP = Util.memoize(
            texture -> texture.withPath(path -> path.replace(".png", "_glowmask.png")));

    private final StandRenderer standRenderer;
    /** Whether this renderer's Stand glows (one renderer per Stand entity type), worked out on first use. */
    @Nullable
    private Boolean glows;

    public StandGlowLayer(StandRenderer renderer) {
        super(renderer);
        this.standRenderer = renderer;
    }

    @Override
    public void render(PoseStack poseStack, StandEntity stand, BakedGeoModel model, @Nullable RenderType renderType,
                       MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, float partialTick,
                       int packedLight, int packedOverlay) {
        if (glows == null) {
            glows = StandType.forEntity(stand.getType()).map(type -> type.tier().glows()).orElse(false);
        }
        if (!glows) {
            return;
        }
        RenderType glow = RenderType.entityTranslucentEmissive(GLOW_MAP.apply(standRenderer.getTextureLocation(stand)));
        standRenderer.reRender(model, poseStack, bufferSource, stand, glow, bufferSource.getBuffer(glow), partialTick,
                LightTexture.FULL_BRIGHT, packedOverlay, standRenderer.getRenderColor(stand, partialTick, packedLight).argbInt());
    }
}
