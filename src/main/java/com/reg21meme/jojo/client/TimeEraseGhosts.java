package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.client.mixin.CompositeRenderTypeAccessor;
import com.reg21meme.jojo.client.mixin.CompositeStateAccessor;
import com.reg21meme.jojo.client.mixin.TextureStateShardInvoker;
import com.reg21meme.jojo.client.mixin.WalkAnimationStateAccessor;
import com.reg21meme.jojo.network.TimeEraseViewPayload;
import java.util.List;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The ghosts of the user's Time Erase: a see-through red copy of every captured mob and player, standing
 * where it will be snapped back to and facing the way it will face, so the user doesn't have to remember.
 * They are drawn last and over everything (even through walls), in their own model's shape but one flat
 * colour (the {@code time_erase_ghost} shader: the texture only cuts out the model's see-through parts), in
 * two passes like the see-through Stand so they don't flicker ({@link StandRenderTypes}): depth first, then
 * colour on the front-most faces.
 */
final class TimeEraseGhosts {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final RenderStateShard.ShaderStateShard SHADER = new RenderStateShard.ShaderStateShard(TimeEraseShaders::ghostShader);
    private static final Function<ResourceLocation, RenderType> DEPTH = Util.memoize(texture -> RenderType.create(
            "craftingrequiem_time_erase_ghost_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setCullState(RenderStateShard.CULL)
                    .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
                    .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> COLOUR = Util.memoize(texture -> RenderType.create(
            "craftingrequiem_time_erase_ghost_colour", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)));
    private static boolean drawing;

    private TimeEraseGhosts() {}

    /** True while ghosts are being drawn (then entities draw no name tags). */
    static boolean isDrawing() {
        return drawing;
    }

    static void render(PoseStack poseStack, Vec3 camera, MultiBufferSource.BufferSource buffers, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || TimeEraseClient.ghosts().isEmpty()) {
            return;
        }
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        boolean hitboxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        drawing = true;
        try {
            for (Function<ResourceLocation, RenderType> pass : List.of(DEPTH, COLOUR)) {
                MultiBufferSource ghostBuffers = type -> new Flat(buffers.getBuffer(pass.apply(textureOf(type))));
                for (TimeEraseViewPayload.Ghost ghost : TimeEraseClient.ghosts()) {
                    Entity entity = mc.level.getEntity(ghost.entityId());
                    if (entity != null && entity.isAlive()) {
                        drawAt(dispatcher, entity, ghost, camera, poseStack, ghostBuffers, partialTick);
                    }
                }
                buffers.endBatch(); // all of this pass before the next
            }
        } finally {
            drawing = false;
            dispatcher.setRenderShadow(true);
            dispatcher.setRenderHitBoxes(hitboxes);
        }
    }

    /** The texture a render type draws with (for its see-through parts), or plain white. */
    private static ResourceLocation textureOf(RenderType type) {
        if (type instanceof CompositeRenderTypeAccessor composite) {
            Object texture = ((CompositeStateAccessor) (Object) composite.craftingrequiem$getState()).craftingrequiem$getTextureState();
            return ((TextureStateShardInvoker) texture).craftingrequiem$cutoutTexture().orElse(WHITE);
        }
        return WHITE;
    }

    /** Draws the entity at the ghost's spot and facing, standing still, then puts its own pose back. */
    private static void drawAt(EntityRenderDispatcher dispatcher, Entity entity, TimeEraseViewPayload.Ghost ghost, Vec3 camera,
                               PoseStack poseStack, MultiBufferSource buffers, float partialTick) {
        float yRot = entity.getYRot();
        float yRotO = entity.yRotO;
        float xRot = entity.getXRot();
        float xRotO = entity.xRotO;
        LivingEntity living = entity instanceof LivingEntity l ? l : null;
        float body = 0;
        float bodyO = 0;
        float head = 0;
        float headO = 0;
        float walkSpeed = 0;
        float walkSpeedO = 0;
        float walkPosition = 0;
        if (living != null) {
            body = living.yBodyRot;
            bodyO = living.yBodyRotO;
            head = living.yHeadRot;
            headO = living.yHeadRotO;
            WalkAnimationStateAccessor walk = (WalkAnimationStateAccessor) living.walkAnimation;
            walkSpeed = walk.craftingrequiem$getSpeed();
            walkSpeedO = walk.craftingrequiem$getSpeedOld();
            walkPosition = walk.craftingrequiem$getPosition();
            living.yBodyRot = living.yBodyRotO = ghost.yRot();
            living.yHeadRot = living.yHeadRotO = ghost.headRot();
            walk.craftingrequiem$setSpeed(0);
            walk.craftingrequiem$setSpeedOld(0);
        }
        entity.setYRot(ghost.yRot());
        entity.yRotO = ghost.yRot();
        entity.setXRot(ghost.xRot());
        entity.xRotO = ghost.xRot();
        try {
            dispatcher.render(entity, ghost.x() - camera.x, ghost.y() - camera.y, ghost.z() - camera.z, ghost.yRot(),
                    partialTick, poseStack, buffers, LightTexture.FULL_BRIGHT);
        } finally {
            entity.setYRot(yRot);
            entity.yRotO = yRotO;
            entity.setXRot(xRot);
            entity.xRotO = xRotO;
            if (living != null) {
                living.yBodyRot = body;
                living.yBodyRotO = bodyO;
                living.yHeadRot = head;
                living.yHeadRotO = headO;
                WalkAnimationStateAccessor walk = (WalkAnimationStateAccessor) living.walkAnimation;
                walk.craftingrequiem$setSpeed(walkSpeed);
                walk.craftingrequiem$setSpeedOld(walkSpeedO);
                walk.craftingrequiem$setPosition(walkPosition);
            }
        }
    }

    /** Draws whatever it is given in the ghost colour (the shader ignores light and the hurt flash). */
    private record Flat(VertexConsumer target) implements VertexConsumer {
        private static final int R = (ModColors.TIME_ERASE_GHOST >> 16) & 0xFF;
        private static final int G = (ModColors.TIME_ERASE_GHOST >> 8) & 0xFF;
        private static final int B = ModColors.TIME_ERASE_GHOST & 0xFF;
        private static final int A = (ModColors.TIME_ERASE_GHOST >>> 24) & 0xFF;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            target.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            target.setColor(R, G, B, A);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            target.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            target.setOverlay(OverlayTexture.NO_OVERLAY);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            target.setLight(LightTexture.FULL_BRIGHT);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            target.setNormal(x, y, z);
            return this;
        }
    }
}
