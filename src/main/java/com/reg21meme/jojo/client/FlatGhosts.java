package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.reg21meme.jojo.client.mixin.CompositeRenderTypeAccessor;
import com.reg21meme.jojo.client.mixin.CompositeStateAccessor;
import com.reg21meme.jojo.client.mixin.TextureStateShardInvoker;
import com.reg21meme.jojo.client.mixin.WalkAnimationStateAccessor;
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
import org.joml.Vector3f;

/**
 * Draws entities as see-through copies of themselves in one colour, frozen in a pose at a spot of their own: Time
 * Erase's red ghosts ({@link TimeEraseGhosts}) and Made in Heaven's light blue afterimages ({@link AfterimageClient}).
 * Each is its own model's shape in its colour (the {@code time_erase_ghost} shader: the texture only cuts out the
 * model's see-through parts), drawn in two passes like the see-through Stand so it doesn't flicker
 * ({@link StandRenderTypes}): depth first, then colour on the front-most faces.
 */
final class FlatGhosts {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final RenderStateShard.ShaderStateShard SHADER = new RenderStateShard.ShaderStateShard(TimeEraseShaders::ghostShader);
    private static final Function<ResourceLocation, RenderType> DEPTH = Util.memoize(texture -> RenderType.create(
            "craftingrequiem_flat_ghost_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setCullState(RenderStateShard.CULL)
                    .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
                    .createCompositeState(false)));
    private static final Function<ResourceLocation, RenderType> COLOUR = Util.memoize(texture -> RenderType.create(
            "craftingrequiem_flat_ghost_colour", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)));
    private static boolean drawing;

    private FlatGhosts() {}

    /**
     * One copy to draw: the entity, the spot and facing to draw it at, its limbs frozen where they were (the walk
     * cycle's position and speed, and the swing), its colour (ARGB), and whether it is shaded by the faces' facing
     * like an entity in daylight (else one flat colour).
     */
    record Ghost(Entity entity, double x, double y, double z, float yRot, float bodyRot, float headRot, float xRot,
                 float walkPosition, float walkSpeed, float attackAnim, int colour, boolean shaded) {}

    /** True while copies are being drawn (then entities draw no name tags). */
    static boolean isDrawing() {
        return drawing;
    }

    static void render(List<Ghost> ghosts, PoseStack poseStack, Vec3 camera, MultiBufferSource.BufferSource buffers,
                       float partialTick) {
        if (ghosts.isEmpty()) {
            return;
        }
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        boolean hitboxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        drawing = true;
        try {
            for (Function<ResourceLocation, RenderType> pass : List.of(DEPTH, COLOUR)) {
                for (Ghost ghost : ghosts) {
                    MultiBufferSource ghostBuffers = type -> isGlint(type) ? Discard.INSTANCE
                            : new Flat(buffers.getBuffer(pass.apply(textureOf(type))), ghost.colour(), ghost.shaded());
                    drawAt(dispatcher, ghost, camera, poseStack, ghostBuffers, partialTick);
                }
                buffers.endBatch(); // all of this pass before the next
            }
        } finally {
            drawing = false;
            dispatcher.setRenderShadow(true);
            dispatcher.setRenderHitBoxes(hitboxes);
        }
    }

    /**
     * The enchantment shine. A copy draws none: an enchanted item is drawn into its shine's buffer and its own at once
     * (VertexMultiConsumer), and both would be this pass's one shared buffer, the second taken ending the first
     * (a crash: "Not building!", an afterimage of a player holding an enchanted sword).
     */
    private static boolean isGlint(RenderType type) {
        return type == RenderType.glint() || type == RenderType.glintTranslucent()
                || type == RenderType.entityGlint() || type == RenderType.entityGlintDirect()
                || type == RenderType.armorEntityGlint();
    }

    /** The texture a render type draws with (for its see-through parts), or plain white. */
    private static ResourceLocation textureOf(RenderType type) {
        if (type instanceof CompositeRenderTypeAccessor composite) {
            Object texture = ((CompositeStateAccessor) (Object) composite.craftingrequiem$getState()).craftingrequiem$getTextureState();
            return ((TextureStateShardInvoker) texture).craftingrequiem$cutoutTexture().orElse(WHITE);
        }
        return WHITE;
    }

    /** Draws the entity at the ghost's spot, facing and pose, then puts its own back. */
    private static void drawAt(EntityRenderDispatcher dispatcher, Ghost ghost, Vec3 camera, PoseStack poseStack,
                               MultiBufferSource buffers, float partialTick) {
        Entity entity = ghost.entity();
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
        float attack = 0;
        float attackO = 0;
        if (living != null) {
            body = living.yBodyRot;
            bodyO = living.yBodyRotO;
            head = living.yHeadRot;
            headO = living.yHeadRotO;
            WalkAnimationStateAccessor walk = (WalkAnimationStateAccessor) living.walkAnimation;
            walkSpeed = walk.craftingrequiem$getSpeed();
            walkSpeedO = walk.craftingrequiem$getSpeedOld();
            walkPosition = walk.craftingrequiem$getPosition();
            attack = living.attackAnim;
            attackO = living.oAttackAnim;
            living.yBodyRot = living.yBodyRotO = ghost.bodyRot();
            living.yHeadRot = living.yHeadRotO = ghost.headRot();
            walk.craftingrequiem$setSpeed(ghost.walkSpeed());
            walk.craftingrequiem$setSpeedOld(ghost.walkSpeed());
            // the renderer reads position - speed * (1 - partialTick): this makes that the frozen position
            walk.craftingrequiem$setPosition(ghost.walkPosition() + ghost.walkSpeed() * (1f - partialTick));
            living.attackAnim = living.oAttackAnim = ghost.attackAnim();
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
                living.attackAnim = attack;
                living.oAttackAnim = attackO;
            }
        }
    }

    /** Takes vertices and draws nothing. */
    private enum Discard implements VertexConsumer {
        INSTANCE;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    /**
     * Draws whatever it is given in the ghost's colour (the shader ignores light and the hurt flash); shaded, each face
     * is darkened by its facing the way vanilla lights entities (two lights from above, front and back), so the
     * limbs stand out against the body.
     */
    private record Flat(VertexConsumer target, int colour, boolean shaded) implements VertexConsumer {
        private static final Vector3f LIGHT_0 = new Vector3f(0.2f, 1.0f, -0.7f).normalize();
        private static final Vector3f LIGHT_1 = new Vector3f(-0.2f, 1.0f, 0.7f).normalize();
        /** How dark the faces facing away from both lights get (1 = not at all). */
        private static final float AMBIENT = 0.6f;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            target.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            target.setColor(colour);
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

        /** Models and items send every vertex whole through here, normal and all, so the shade can use the normal. */
        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                              float normalX, float normalY, float normalZ) {
            int shadedColour = colour;
            if (shaded) {
                float lit = Math.max(0f, LIGHT_0.x * normalX + LIGHT_0.y * normalY + LIGHT_0.z * normalZ)
                        + Math.max(0f, LIGHT_1.x * normalX + LIGHT_1.y * normalY + LIGHT_1.z * normalZ);
                float shade = AMBIENT + (1f - AMBIENT) * Math.min(1f, lit);
                shadedColour = (colour & 0xFF000000)
                        | Math.round(((colour >> 16) & 0xFF) * shade) << 16
                        | Math.round(((colour >> 8) & 0xFF) * shade) << 8
                        | Math.round((colour & 0xFF) * shade);
            }
            target.addVertex(x, y, z).setColor(shadedColour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(normalX, normalY, normalZ);
        }
    }
}
