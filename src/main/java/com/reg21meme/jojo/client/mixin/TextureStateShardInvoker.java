package com.reg21meme.jojo.client.mixin;

import java.util.Optional;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** See {@link CompositeRenderTypeAccessor}. */
@Mixin(RenderStateShard.EmptyTextureStateShard.class)
public interface TextureStateShardInvoker {
    @Invoker("cutoutTexture")
    Optional<ResourceLocation> craftingrequiem$cutoutTexture();
}
