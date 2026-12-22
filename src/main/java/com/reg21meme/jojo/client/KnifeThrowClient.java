package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.network.KnifeThrowPayload;
import com.reg21meme.jojo.stand.madeinheaven.KnifeThrow;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Knife Throw on this client ({@link KnifeThrowPayload}): the thrower's arm and the knives in their hand, for everyone
 * who sees them, and the knife model ({@code tools/knife/make_knife.py}, loaded on its own, drawn by {@link KnifeRenderer}
 * too).
 *
 * <p>The throw, in ticks from the press (the same in both views; the user's ask: from the pocket on the other side, the
 * arm across the body in a natural way, all the way up, then back down, the knives leaving at the realistic moment):
 * <ul>
 *   <li>0..3: the throwing hand reaches across the body for the pocket on the other side; the torso turns toward it.</li>
 *   <li>3..{@link #PULL}: in the pocket.</li>
 *   <li>{@link #PULL}..{@link #RELEASE}: it pulls out the knives, fanned in its fingers, and swings them across the
 *       front; they leave as the arm passes in front, pointing where the user looks ({@link KnifeThrow#RELEASE_TICKS},
 *       when the server throws them).</li>
 *   <li>{@link #RELEASE}..10: the swing carries on up until the arm is raised all the way; the torso turns the other
 *       way. Held up there until 12.</li>
 *   <li>12..{@link #END}: lowered back down.</li>
 * </ul>
 * In third person {@code PlayerModelMixin} poses the arm ({@link #pose}), aimed where the head looks, and
 * {@link KnifeHandLayer} draws the knives; the body turns to the head meanwhile. In first person {@link #onRenderHand}
 * draws the arm and the knives itself: the same swing from a shoulder moved into view (it comes up from low on the
 * other side, flings the knives ahead and goes up past the top), eased from and back to the resting hand.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID, value = Dist.CLIENT)
public final class KnifeThrowClient {
    static final ModelResourceLocation KNIFE_MODEL =
            ModelResourceLocation.standalone(CraftingRequiem.id("item/made_in_heaven_knife"));
    /** The knife model's size: its sprite is a block across, the knife 14/16 of it, so a knife is ~0.44 blocks long. */
    static final float KNIFE_SCALE = 0.5f;
    /** Where the knife is along its sprite (16ths, from the pommel's side): the tip's far edge, and the handle's middle. */
    static final float TIP_X = 15f;
    private static final float HANDLE_X = 4f;

    static final float PULL = 4.5f;
    static final float RELEASE = KnifeThrow.RELEASE_TICKS;
    static final float END = 18f;
    /** Degrees between the knives fanned in the fingers. */
    private static final float HAND_FAN = 16f;

    /** Key times of the throw (ticks from the press). */
    private static final float[] TIMES = {0, 3, PULL, RELEASE, 10, 12, END};
    // For a right-handed thrower (a left-handed one is mirrored): the throwing arm's xRot and yRot (HumanoidModel's:
    // xRot -pi/2 points it forward, -pi straight up; yRot turns it toward the model's right), and the torso's turn
    // (negative: toward the model's left, the right shoulder forward). Radians. In the pocket (PULL) the hand is in
    // front of the other hip; at the release it points ahead; at 10 it is raised all the way, out to the side.
    private static final float[] ARM_X = {0, -0.75f, -0.7f, -1.6f, -2.75f, -2.8f, 0};
    private static final float[] ARM_Y = {0, -1.3f, -1.4f, 0.15f, 0.7f, 0.75f, 0};
    private static final float[] TWIST = {0, -0.45f, -0.5f, 0f, 0.35f, 0.3f, 0};
    // First person: the same swing, a little wider (the hand comes up from low on the other side, flings the knives
    // ahead and goes up past the top of the view), about a shoulder lower and further ahead than the real one
    // (FP_SHOULDER: right, up, back from the eye, in blocks), so the swing crosses the view.
    private static final float[] FP_ARM_X = {0, -0.75f, -1.0f, -2.0f, -3.05f, -3.05f, 0};
    private static final float[] FP_ARM_Y = {0, -1.15f, -1.3f, 0f, 0.85f, 0.9f, 0};
    private static final float FP_SHOULDER_X = 0.36f;
    private static final float FP_SHOULDER_Y = -0.55f;
    private static final float FP_SHOULDER_Z = -0.3f;
    /** The arm part's pivot (model pixels, right arm) and the turn vanilla's idle bob gives it in first person. */
    private static final float ARM_PIVOT_X = -5f;
    private static final float ARM_PIVOT_Y = 2f;
    private static final float ARM_BOB = 0.1f;

    /** When each thrower started (client game time), by user. */
    private static final Map<UUID, Long> STARTED = new HashMap<>();

    private KnifeThrowClient() {}

    public static void onPayload(KnifeThrowPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (payload.throwing()) {
            STARTED.put(payload.user(), mc.level.getGameTime());
        } else {
            STARTED.remove(payload.user());
        }
    }

    /** Ticks since {@code player} pressed Knife Throw (with the partial tick), or -1 when they aren't throwing. */
    static float progress(Player player, float partialTick) {
        Long start = STARTED.get(player.getUUID());
        if (start == null) {
            return -1f;
        }
        float t = (float) (player.level().getGameTime() - start) + partialTick;
        return t >= END ? -1f : Math.max(0f, t);
    }

    /** Whether the knives are in the hand {@code t} ticks into the throw: pulled out, not yet thrown. */
    static boolean knivesInHand(float t) {
        return t >= PULL && t < RELEASE;
    }

    private static float partialTick() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    // ------------------------------------------------------------------ third person

    /** Poses a throwing player's model (after vanilla has): called by {@code PlayerModelMixin}. */
    public static void pose(PlayerModel<?> model, LivingEntity entity) {
        if (STARTED.isEmpty() || !(entity instanceof Player player)) {
            return;
        }
        float t = progress(player, partialTick());
        if (t < 0) {
            return;
        }
        // eased in from (and back out to) whatever vanilla had the arm doing, such as walking
        float w = smooth(t / 1.5f) * (1f - smooth((t - (END - 3f)) / 3f));
        // aimed where the head looks around the release, like a bow (the body also turns to the head: onClientTick)
        float aim = smooth((t - 3f) / 3f) * (1f - smooth((t - 8f) / 3f));
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        float side = right ? 1f : -1f;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart other = right ? model.leftArm : model.rightArm;
        arm.xRot = Mth.lerp(w, arm.xRot, spline(ARM_X, t) + aim * model.head.xRot);
        arm.yRot = Mth.lerp(w, arm.yRot, side * spline(ARM_Y, t) + model.head.yRot);
        arm.zRot = Mth.lerp(w, arm.zRot, 0f);
        float twist = side * spline(TWIST, t) * w;
        model.body.yRot += twist;
        other.yRot += twist;
        // the shoulders turn with the torso, as in a vanilla swing
        model.rightArm.z = Mth.sin(model.body.yRot) * 5f;
        model.rightArm.x = -Mth.cos(model.body.yRot) * 5f;
        model.leftArm.z = -Mth.sin(model.body.yRot) * 5f;
        model.leftArm.x = Mth.cos(model.body.yRot) * 5f;
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.jacket.copyFrom(model.body);
    }

    /** The knife layer on both player models. */
    static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new KnifeHandLayer(renderer));
            }
        }
    }

    static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(KNIFE_MODEL);
    }

    // ------------------------------------------------------------------ first person

    /** The user's own throwing arm in first person: moved along the throw, with the knives in it. */
    @SubscribeEvent
    static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || STARTED.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        float t = progress(player, event.getPartialTick());
        if (t < 0) {
            return;
        }
        event.setCanceled(true); // whatever is held is put away for the throw
        HumanoidArm arm = player.getMainArm();
        float f = arm == HumanoidArm.RIGHT ? 1f : -1f;
        // Where the arm part goes (its pivot and turn, in view space): where vanilla puts an empty hand
        // (ItemInHandRenderer.renderPlayerArm, not swinging, fully raised; then the part's own pivot and idle bob) ...
        Matrix4f rest = new Matrix4f()
                .translate(f * 0.64000005f, -0.6f, -0.71999997f)
                .rotateY(f * 45f * Mth.DEG_TO_RAD)
                .translate(f * -1f, 3.6f, 3.5f)
                .rotateZ(f * 120f * Mth.DEG_TO_RAD)
                .rotateX(200f * Mth.DEG_TO_RAD)
                .rotateY(f * -135f * Mth.DEG_TO_RAD)
                .translate(f * 5.6f, 0f, 0f)
                .translate(f * ARM_PIVOT_X / 16f, ARM_PIVOT_Y / 16f, 0f)
                .rotateZ(f * ARM_BOB);
        // ... and where the throw has it: swung from the shoulder, which turns with the torso round the neck. The
        // model is upside down and back to front in view space (a half turn about z).
        float twist = spline(TWIST, t);
        Matrix4f thrown = new Matrix4f()
                .translate(f * FP_SHOULDER_X * Mth.cos(twist), FP_SHOULDER_Y, FP_SHOULDER_Z + FP_SHOULDER_X * Mth.sin(twist))
                .rotateZ(Mth.PI)
                .rotate(new Quaternionf().rotationZYX(0f, f * spline(FP_ARM_Y, t), spline(FP_ARM_X, t)));
        // eased in from the resting hand and back to it at the end, so it never jumps
        Matrix4f placed = blend(rest, thrown, smooth(t / 2f) * (1f - smooth((t - (END - 3f)) / 3f)));
        // renderRightHand puts the part at its pivot and gives it its bob itself: undo those
        placed.rotateZ(-f * ARM_BOB).translate(-f * ARM_PIVOT_X / 16f, -ARM_PIVOT_Y / 16f, 0f);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.mulPose(placed);
        PlayerRenderer renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
        } else {
            renderer.renderLeftHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
        }
        if (knivesInHand(t)) {
            renderer.getModel().translateToHand(arm, pose);
            renderKnivesInHand(pose, event.getMultiBufferSource(), event.getPackedLight(), arm);
        }
        pose.popPose();
    }

    // ------------------------------------------------------------------ drawing knives

    /**
     * The knives fanned in a fist, in the arm's own frame (the arm hangs along +y from the shoulder): handles in the
     * fist, blades on past it along the arm, spread sideways.
     */
    static void renderKnivesInHand(PoseStack pose, MultiBufferSource buffers, int light, HumanoidArm arm) {
        int count = Mth.clamp(ModCommonConfig.KNIFE_THROW_KNIVES.get(), 1, 5);
        pose.pushPose();
        pose.translate((arm == HumanoidArm.RIGHT ? -1f : 1f) / 16f, 10.5f / 16f, 0f); // the middle of the fist
        pose.mulPose(Axis.ZP.rotationDegrees(90f)); // the knife's tip way (+x) down the arm (+y)
        for (int i = 0; i < count; i++) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees((i - (count - 1) / 2f) * HAND_FAN));
            renderKnife(pose, buffers, light, HANDLE_X);
            pose.popPose();
        }
        pose.popPose();
    }

    /**
     * One knife lying along +x (tip ahead), its blade's flat sides facing ±z, with the point {@code anchor} 16ths along
     * it (from the pommel's side of its sprite) at the origin.
     */
    static void renderKnife(PoseStack pose, MultiBufferSource buffers, int light, float anchor) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(KNIFE_MODEL);
        pose.pushPose();
        pose.scale(KNIFE_SCALE, KNIFE_SCALE, KNIFE_SCALE);
        pose.translate(-anchor / 16f, -0.5f, -0.5f); // the sprite's middle row and the model's middle depth on the axis
        Minecraft.getInstance().getItemRenderer().renderModelLists(model, ItemStack.EMPTY, light, OverlayTexture.NO_OVERLAY,
                pose, buffers.getBuffer(Sheets.cutoutBlockSheet()));
        pose.popPose();
    }

    // ------------------------------------------------------------------ easing

    /** The throw's value at {@code t} through {@code values} at {@link #TIMES}: a smooth curve (Hermite, no stops). */
    static float spline(float[] values, float t) {
        float[] times = TIMES;
        int last = times.length - 1;
        if (t <= times[0]) {
            return values[0];
        }
        if (t >= times[last]) {
            return values[last];
        }
        int i = 0;
        while (t > times[i + 1]) {
            i++;
        }
        float dt = times[i + 1] - times[i];
        float u = (t - times[i]) / dt;
        float m0 = slope(values, i) * dt;
        float m1 = slope(values, i + 1) * dt;
        float u2 = u * u;
        float u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * values[i] + (u3 - 2 * u2 + u) * m0 + (-2 * u3 + 3 * u2) * values[i + 1] + (u3 - u2) * m1;
    }

    private static float slope(float[] values, int i) {
        if (i == 0 || i == TIMES.length - 1) {
            return 0f; // it starts and ends at rest
        }
        return (values[i + 1] - values[i - 1]) / (TIMES[i + 1] - TIMES[i - 1]);
    }

    /** A rigid placement {@code w} of the way from {@code a} to {@code b} (position along a line, turn by slerp). */
    private static Matrix4f blend(Matrix4f a, Matrix4f b, float w) {
        Vector3f at = a.getTranslation(new Vector3f()).lerp(b.getTranslation(new Vector3f()), w);
        Quaternionf turn = a.getNormalizedRotation(new Quaternionf()).slerp(b.getNormalizedRotation(new Quaternionf()), w);
        return new Matrix4f().translationRotate(at.x, at.y, at.z, turn);
    }

    private static float smooth(float x) {
        float c = Mth.clamp(x, 0f, 1f);
        return c * c * (3f - 2f * c);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (STARTED.isEmpty() || mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        STARTED.values().removeIf(start -> now - start > END + 1);
        // a thrower's body turns to where they look, as it does for a vanilla swing, so the throw goes there
        for (Player player : mc.level.players()) {
            if (STARTED.containsKey(player.getUUID())) {
                player.yBodyRot = Mth.rotLerp(0.5f, player.yBodyRot, player.getYHeadRot());
            }
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        STARTED.clear();
    }
}
