package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.TrainingDummy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;

/**
 * Draws a Training Dummy (its model from tools/training_dummy/make_training_dummy.py, at the player's 0.9375 scale)
 * with whatever it wears (vanilla's armor, head and elytra layers), rocking after each hit, and its readouts: the total
 * damage over its head, and its recent hits to its right as you look at it (past its arms), newest on top, each fading
 * out as its replay time runs out. Everyone sees them, Stand user or not.
 */
public class TrainingDummyRenderer extends LivingEntityRenderer<TrainingDummy, TrainingDummyModel> {
    private static final ResourceLocation TEXTURE = CraftingRequiem.id("textures/entity/training_dummy.png");
    private static final ResourceLocation GEO = CraftingRequiem.id("geo/entity/training_dummy.geo.json");
    private static final float SCALE = 0.9375f;
    /** The readouts show within this many blocks of the camera. */
    private static final double READOUT_RANGE = 48;
    /** The hit list starts this far to the viewer's right of the dummy's middle: past its spread arms' tips. */
    private static final float LIST_OFFSET = 1.15f;
    /** The height of the hit list's top line, and of the total over its head's top (more with a name tag showing). */
    private static final float LIST_TOP = 1.85f;
    private static final float TOTAL_RISE = 0.45f;
    private static final float NAME_TAG_RISE = 0.3f;
    /** Text sizes in blocks per font pixel: the total like a name tag, the list a little smaller. */
    private static final float TOTAL_TEXT_SCALE = 0.025f;
    private static final float LIST_TEXT_SCALE = 0.02f;
    private static final int LINE_HEIGHT = 10;
    /** At most this many hits are listed (then "+N more"). */
    private static final int LIST_LINES = 8;
    /** A hit fades out over the last this many ticks of its replay time. */
    private static final float FADE_TICKS = 20;
    /** Set while the dummy is drawn in its own menu, where the readouts would spill out of the preview. */
    static boolean inMenu;

    public TrainingDummyRenderer(EntityRendererProvider.Context context) {
        super(context, new TrainingDummyModel(GeoBoxModel.load(context.getResourceManager(), GEO)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getItemInHandRenderer()));
        addLayer(new ElytraLayer<>(this, context.getModelSet()));
    }

    @Override
    public ResourceLocation getTextureLocation(TrainingDummy dummy) {
        return TEXTURE;
    }

    /** Its name only when it has one and is looked at, or is set to show it (as for mobs); vanilla's default shows every
     *  living thing's. */
    @Override
    protected boolean shouldShowName(TrainingDummy dummy) {
        return super.shouldShowName(dummy) && (dummy.shouldShowName()
                || dummy.hasCustomName() && dummy == entityRenderDispatcher.crosshairPickEntity);
    }

    @Override
    protected void scale(TrainingDummy dummy, PoseStack pose, float partialTick) {
        pose.scale(SCALE, SCALE, SCALE);
    }

    /** Rocks round its feet after a hit, before it is turned to face its way. */
    @Override
    protected void setupRotations(TrainingDummy dummy, PoseStack pose, float bob, float yBodyRot, float partialTick, float scale) {
        Quaternionf rock = TrainingDummyClient.rock(dummy, partialTick);
        if (rock != null) {
            pose.mulPose(rock);
        }
        super.setupRotations(dummy, pose, bob, yBodyRot, partialTick, scale);
    }

    @Override
    public void render(TrainingDummy dummy, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(dummy, yaw, partialTick, pose, buffers, light);
        if (!inMenu && entityRenderDispatcher.distanceToSqr(dummy) <= READOUT_RANGE * READOUT_RANGE) {
            drawTotal(dummy, pose, buffers);
            drawReplay(dummy, partialTick, pose, buffers);
        }
    }

    private void drawTotal(TrainingDummy dummy, PoseStack pose, MultiBufferSource buffers) {
        if (!dummy.showsTotal()) {
            return;
        }
        float total = dummy.getTotal();
        Component text = Component.translatable("entity.craftingrequiem.training_dummy.total",
                TrainingDummyClient.number(total), TrainingDummyClient.number(total / 2));
        pose.pushPose();
        pose.translate(0, dummy.getBbHeight() + TOTAL_RISE + (shouldShowName(dummy) ? NAME_TAG_RISE : 0), 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(TOTAL_TEXT_SCALE, -TOTAL_TEXT_SCALE, TOTAL_TEXT_SCALE);
        Font font = getFont();
        draw(font, text, -font.width(text) / 2f, 0, ModColors.TRAINING_DUMMY_TOTAL, 1, pose.last().pose(), buffers);
        pose.popPose();
    }

    private void drawReplay(TrainingDummy dummy, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        if (!dummy.showsReplay()) {
            return;
        }
        List<TrainingDummyClient.Hit> hits = TrainingDummyClient.recentHits(dummy);
        if (hits.isEmpty()) {
            return;
        }
        long now = dummy.level().getGameTime();
        int replaySeconds = dummy.getReplaySeconds();
        float sum = 0;
        long first = now;
        for (TrainingDummyClient.Hit hit : hits) {
            sum += hit.damage();
            first = Math.min(first, hit.time());
        }
        // damage per second since the first hit still on show (at least a second, so one hit isn't "20 a second")
        float seconds = Mth.clamp((now - first + partialTick) / 20f, 1f, replaySeconds);
        Component header = Component.translatable("entity.craftingrequiem.training_dummy.replay", replaySeconds,
                TrainingDummyClient.number(sum), TrainingDummyClient.number(sum / seconds));

        pose.pushPose();
        pose.translate(0, LIST_TOP, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.translate(LIST_OFFSET, 0, 0); // facing the camera, +x is the viewer's right
        pose.scale(LIST_TEXT_SCALE, -LIST_TEXT_SCALE, LIST_TEXT_SCALE);
        Matrix4f matrix = pose.last().pose();
        Font font = getFont();
        draw(font, header, 0, 0, ModColors.TRAINING_DUMMY_HEADER, 1, matrix, buffers);
        int shown = Math.min(hits.size(), LIST_LINES);
        for (int i = 0; i < shown; i++) {
            TrainingDummyClient.Hit hit = hits.get(i);
            float left = replaySeconds * 20f - (now - hit.time() + partialTick);
            draw(font, line(hit), 0, LINE_HEIGHT * (i + 1) + 2, ModColors.TRAINING_DUMMY_LABEL, Mth.clamp(left / FADE_TICKS, 0.1f, 1f),
                    matrix, buffers);
        }
        if (hits.size() > shown) {
            Component more = Component.translatable("entity.craftingrequiem.training_dummy.more", hits.size() - shown);
            draw(font, more, 0, LINE_HEIGHT * (shown + 1) + 2, ModColors.TRAINING_DUMMY_BEFORE_ARMOR, 1, matrix, buffers);
        }
        pose.popPose();
    }

    /**
     * "4.52 (6)  Made in Heaven Strike": after armor, before armor (when armor took some), what did it. Each part its
     * own colour (a part appended to a coloured one would take its colour).
     */
    private static Component line(TrainingDummyClient.Hit hit) {
        MutableComponent line = Component.empty()
                .append(Component.literal(TrainingDummyClient.number(hit.damage())).withColor(ModColors.TRAINING_DUMMY_HIT & 0xFFFFFF));
        if (Math.abs(hit.beforeArmor() - hit.damage()) >= 0.005f) {
            line.append(Component.literal(" (" + TrainingDummyClient.number(hit.beforeArmor()) + ")")
                    .withColor(ModColors.TRAINING_DUMMY_BEFORE_ARMOR & 0xFFFFFF));
        }
        return line.append(Component.literal("  " + hit.label()).withColor(ModColors.TRAINING_DUMMY_LABEL & 0xFFFFFF));
    }

    /**
     * One line on a dark backing like a name tag's, both faded by {@code alpha}; hidden behind walls. The backing is its
     * own quad and the text is drawn pulled toward the camera over it (as vanilla's text displays do): drawn together,
     * at one depth, the backing hid parts of the letters.
     */
    private static void draw(Font font, Component text, float x, float y, int colour, float alpha, Matrix4f matrix, MultiBufferSource buffers) {
        int textAlpha = Math.max(0x10, Math.round(alpha * 255));
        int backing = Math.round(Minecraft.getInstance().options.getBackgroundOpacity(0.25f) * alpha * 255);
        if (backing > 0) {
            VertexConsumer quad = buffers.getBuffer(RenderType.textBackground());
            float left = x - 1;
            float top = y - 1;
            float right = x + font.width(text);
            float bottom = y + font.lineHeight;
            int argb = backing << 24;
            quad.addVertex(matrix, left, top, 0).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
            quad.addVertex(matrix, left, bottom, 0).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
            quad.addVertex(matrix, right, bottom, 0).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
            quad.addVertex(matrix, right, top, 0).setColor(argb).setLight(LightTexture.FULL_BRIGHT);
        }
        font.drawInBatch(text, x, y, textAlpha << 24 | colour & 0xFFFFFF, false, matrix, buffers, Font.DisplayMode.POLYGON_OFFSET,
                0, LightTexture.FULL_BRIGHT);
    }
}
