package com.reg21meme.jojo.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Draws the user's own Time Erase into the world:
 * <ol>
 *   <li>after the entities, the floating pieces of ground ({@link TimeEraseGround});</li>
 *   <li>after the whole world, the void: a full-screen shader ({@code shaders/core/time_erase_void}) that
 *       reads a copy of the finished world's colour and depth. Near the user the world is darkened and
 *       pushed toward purple, with black ink on the edges of every block face that touches air; beyond
 *       {@link TimeEraseClient#dissolveDistance} it crumbles into a starry purple space, block by block.
 *       The sky is all space;</li>
 *   <li>then the ghosts of the captured mobs and players, over everything ({@link TimeEraseGhosts}).</li>
 * </ol>
 * The red outlines are vanilla's glowing outline, drawn after all this (the client mixins).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
final class TimeEraseWorldRenderer {
    /** The world's camera position is wrapped to this, so the shader's block grid stays exact (floats). */
    private static final double WRAP = 1024.0;
    private static TextureTarget copy;

    private TimeEraseWorldRenderer() {}

    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (!TimeEraseClient.isVisible(partialTick)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            TimeEraseGround.render(event.getPoseStack(), camera, mc.renderBuffers().bufferSource(), partialTick);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            drawVoid(event, camera, partialTick);
            drawGhosts(event, camera, partialTick);
        }
    }

    private static void drawVoid(RenderLevelStageEvent event, Vec3 camera, float partialTick) {
        ShaderInstance shader = TimeEraseShaders.voidShader();
        if (shader == null) {
            return;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) {
            copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (copy.width != main.width || copy.height != main.height) {
            copy.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        if (main.isStencilEnabled() && !copy.isStencilEnabled()) {
            copy.enableStencil(); // the depth formats must match to copy
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, copy.width, copy.height,
                GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);

        shader.safeGetUniform("InvProjMat").set(new Matrix4f(event.getProjectionMatrix()).invert());
        shader.safeGetUniform("InvViewMat").set(new Matrix4f(event.getModelViewMatrix()).invert());
        shader.safeGetUniform("CameraPos").set((float) wrap(camera.x), (float) wrap(camera.y), (float) wrap(camera.z));
        shader.safeGetUniform("Time").set(TimeEraseClient.seconds(partialTick));
        shader.safeGetUniform("Amount").set(TimeEraseClient.voidAmount(partialTick));
        shader.safeGetUniform("Dissolve").set(TimeEraseClient.dissolveDistance(partialTick));
        setColour(shader, "GradeColor", ModColors.TIME_ERASE_GRADE);
        setColour(shader, "InkColor", ModColors.TIME_ERASE_INK);
        setColour(shader, "SpaceColor", ModColors.TIME_ERASE_SPACE);
        setColour(shader, "NebulaColor", ModColors.TIME_ERASE_NEBULA);
        setColour(shader, "NebulaRedColor", ModColors.TIME_ERASE_NEBULA_RED);
        setColour(shader, "StarPinkColor", ModColors.TIME_ERASE_STAR_PINK);
        setColour(shader, "StarBlueColor", ModColors.TIME_ERASE_STAR_BLUE);

        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        RenderSystem.setShaderTexture(1, copy.getDepthTextureId());
        RenderSystem.setShader(() -> shader);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(-1f, -1f, 0f).setUv(0f, 0f);
        quad.addVertex(1f, -1f, 0f).setUv(1f, 0f);
        quad.addVertex(1f, 1f, 0f).setUv(1f, 1f);
        quad.addVertex(-1f, 1f, 0f).setUv(0f, 1f);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderTexture(1, 0); // the entity shaders read their overlay from slot 1
    }

    private static void drawGhosts(RenderLevelStageEvent event, Vec3 camera, float partialTick) {
        if (TimeEraseClient.ghosts().isEmpty()) {
            return;
        }
        // the ghosts show through everything: nothing before them counts (the hand clears depth after anyway)
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        try {
            TimeEraseGhosts.render(new PoseStack(), camera, Minecraft.getInstance().renderBuffers().bufferSource(), partialTick);
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    @SubscribeEvent
    static void onNameTag(RenderNameTagEvent event) {
        if (FlatGhosts.isDrawing()) { // Time Erase's ghosts, Made in Heaven's afterimages
            event.setCanRender(TriState.FALSE);
        }
    }

    private static double wrap(double value) {
        return value - Math.floor(value / WRAP) * WRAP;
    }

    static void setColour(ShaderInstance shader, String name, int argb) {
        shader.safeGetUniform(name).set(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f,
                ((argb >>> 24) & 0xFF) / 255f);
    }
}
