package com.reg21meme.jojo.client.book;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.StandType;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import org.lwjgl.glfw.GLFW;
import vazkii.patchouli.api.IComponentRenderContext;

/**
 * A Stand drawn on a page of the Stand Compendium, in Patchouli's entity frame: its real model idling (from the moment
 * the page opens, with no summon), turning slowly; drag it to turn it. A Stand the player never
 * had is drawn as a flat dark silhouette. A Stand entity of its own, never in the world ({@link StandEntity#showInBook}).
 */
final class BookStandView {
    /** Patchouli's entity frame in its book texture (512x256), as its entity pages draw it. */
    static final int FRAME_U = 405;
    static final int FRAME_V = 149;
    static final int FRAME_SIZE = 106;
    /** Degrees a second it turns by itself, and per GUI unit the mouse is dragged. */
    private static final float SPIN_SPEED = 24f;
    private static final float DRAG_SPEED = 1.6f;
    /** Where it faces when the page opens: three quarters toward the reader, like Patchouli's entity pages. */
    private static final float START_YAW = -35f;
    /** Degrees it is tipped toward the reader, so it is seen a little from above. */
    private static final float TILT = -8f;

    private final StandType type;
    /** Pixels per block, how far up (blocks) its feet sit from the frame's bottom, how far behind its origin (blocks) it turns round. */
    private final float scale;
    private final float lift;
    private final float pivot;

    @Nullable
    private StandEntity stand;
    private int shownAt;
    private float yaw = START_YAW;
    private long lastFrame;
    private boolean dragging;
    private double dragX;

    BookStandView(StandType type, float scale, float lift, float pivot) {
        this.type = type;
        this.scale = scale;
        this.lift = lift;
        this.pivot = pivot;
    }

    /** The page came into view: a fresh Stand, idling from the start, facing the reader. */
    void onDisplayed(IComponentRenderContext context) {
        stand = null;
        shownAt = context.getTicksInBook();
        yaw = START_YAW;
        lastFrame = 0;
        dragging = false;
    }

    /**
     * A click in the frame starts dragging it round. The mouse is Patchouli's (see
     * {@link StandGalleryComponent#mouseClicked}), so the frame is tested with {@link IComponentRenderContext#isAreaHovered}.
     */
    boolean mouseClicked(IComponentRenderContext context, int frameX, int frameY, double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && context.isAreaHovered((int) mouseX, (int) mouseY, frameX, frameY, FRAME_SIZE, FRAME_SIZE)) {
            dragging = true;
            dragX = mouseX;
            return true;
        }
        return false;
    }

    /** Draws the frame at (frameX, frameY) and the Stand in it. */
    void render(GuiGraphics graphics, IComponentRenderContext context, float partialTick, int mouseX, int frameX,
                int frameY, boolean silhouette) {
        RenderSystem.enableBlend();
        graphics.blit(context.getBookTexture(), frameX, frameY, FRAME_U, FRAME_V, FRAME_SIZE, FRAME_SIZE, 512, 256);
        turn(mouseX);
        Minecraft mc = Minecraft.getInstance();
        if (stand == null && mc.level != null) {
            stand = type.entityType().create(mc.level);
        }
        if (stand == null) {
            return;
        }
        stand.showInBook(Math.max(0, context.getTicksInBook() - shownAt));
        // the frame's bottom middle, a little above its edge
        drawModel(graphics, stand, partialTick, frameX + FRAME_SIZE / 2f, frameY + FRAME_SIZE - lift * scale, scale, yaw,
                pivot, silhouette);
    }

    /**
     * Draws a Stand's model with its feet at (x, feetY) in the GUI, {@code scale} GUI units per block, turned
     * {@code yaw} degrees from facing the reader (round a point {@code pivot} blocks behind its origin), tipped toward
     * the reader, and as a flat black silhouette if asked. Its age ({@link StandEntity#showInBook}) is the caller's.
     */
    static void drawModel(GuiGraphics graphics, StandEntity stand, float partialTick, float x, float feetY, float scale,
                          float yaw, float pivot, boolean silhouette) {
        Minecraft mc = Minecraft.getInstance();
        graphics.flush(); // what is drawn under it first: the silhouette's colour would tint it too
        stand.setYRot(180f); // facing the reader before the pose turns it
        stand.yRotO = 180f;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, feetY, 100);
        pose.scale(scale, scale, -scale);
        pose.mulPose(Axis.ZP.rotationDegrees(180f)); // the GUI's y points down
        pose.mulPose(Axis.XP.rotationDegrees(TILT));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        // turn round the middle of its body, not its origin (a model's back is +z: it faces -z before the pose turns it);
        // +pivot turned Made in Heaven round a point in front of it, so its feathers swung out of the frame
        pose.translate(0, 0, -pivot);
        Lighting.setupForEntityInInventory();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        if (silhouette) {
            int tint = ModColors.BOOK_SILHOUETTE_MODEL;
            RenderSystem.setShaderColor(((tint >> 16) & 0xFF) / 255f, ((tint >> 8) & 0xFF) / 255f, (tint & 0xFF) / 255f, 1f);
        }
        RenderSystem.runAsFancy(() -> dispatcher.render(stand, 0, 0, 0, 0f, partialTick, pose, graphics.bufferSource(),
                LightTexture.FULL_BRIGHT));
        graphics.flush(); // drawn now, while the silhouette's colour is set
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        dispatcher.setRenderShadow(true);
        pose.popPose();
        Lighting.setupFor3DItems();
    }

    /** Turns it by itself, or after the mouse while it is dragged. */
    private void turn(int mouseX) {
        long now = Util.getMillis();
        float seconds = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (dragging) {
            long window = Minecraft.getInstance().getWindow().getWindow();
            if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) {
                yaw += (float) (mouseX - dragX) * DRAG_SPEED;
                dragX = mouseX;
                return;
            }
            dragging = false;
        }
        yaw += SPIN_SPEED * seconds;
    }
}
