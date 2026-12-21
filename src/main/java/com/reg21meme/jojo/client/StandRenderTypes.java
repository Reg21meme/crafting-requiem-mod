package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Render types for drawing a Stand see-through without flicker. A see-through model whose parts
 * overlap (armour over the body, the hood over the head) flickers when drawn as ordinary translucent
 * geometry, because which overlapping face ends up on top changes from frame to frame. So it is drawn
 * twice: {@link #ghostDepth} writes only depth (nothing visible), then {@link #ghostColour} draws colour
 * only where a face is the front-most one. The result is one clean see-through surface.
 */
public final class StandRenderTypes {
    private static final Function<ResourceLocation, RenderType> GHOST_DEPTH = Util.memoize(texture -> RenderType.create(
            "craftingrequiem_stand_ghost_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setCullState(RenderStateShard.CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
                    .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> GHOST_COLOUR = Util.memoize(texture -> RenderType.create(
            "craftingrequiem_stand_ghost_colour", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.CULL)
                    .setLightmapState(RenderStateShard.LIGHTMAP)
                    .setOverlayState(RenderStateShard.OVERLAY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(true)));

    private StandRenderTypes() {}

    /** First pass: depth only, so the second pass can tell which faces are in front. */
    public static RenderType ghostDepth(ResourceLocation texture) {
        return GHOST_DEPTH.apply(texture);
    }

    /** Second pass: see-through colour on the front-most faces only. */
    public static RenderType ghostColour(ResourceLocation texture) {
        return GHOST_COLOUR.apply(texture);
    }
}
