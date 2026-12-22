package com.reg21meme.jojo.client;

import com.reg21meme.jojo.entity.StandEntity;
import com.reg21meme.jojo.stand.kingcrimson.EpitaphGaze;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * GeckoLib model for a humanoid Stand. On top of its animations, the Stand's head turns part of the
 * way toward where its owner is looking (up, down and to the sides), except while a Stand that guards with crossed
 * arms stands guard: then the head stays still behind them (turning it would push it into them).
 */
public class StandModel extends DefaultedEntityGeoModel<StandEntity> {
    /** How much of the owner's look the Stand's head follows (1 = all of it). */
    private static final float HEAD_FOLLOW = 0.7f;
    private static final float MAX_HEAD_PITCH = 50f;
    private static final float MAX_HEAD_YAW = 60f;
    /** How far Epitaph's pupils move, in model pixels (one texel of its face). */
    private static final float EPITAPH_PUPIL_REACH = 0.25f;

    public StandModel(ResourceLocation assetSubpath) {
        super(assetSubpath);
    }

    @Override
    public void setCustomAnimations(StandEntity stand, long instanceId, AnimationState<StandEntity> state) {
        super.setCustomAnimations(stand, instanceId, state);
        lookAround(stand, state.getPartialTick());
        Player owner = stand.getOwner();
        GeoBone head = getAnimationProcessor().getBone("head");
        if (owner == null || head == null) {
            return;
        }
        float partialTick = state.getPartialTick();
        // a Stand that guards with its arms crossed (King Crimson) holds its head still meanwhile; one that turns
        // its body across its owner's front (Made in Heaven) keeps looking where its owner looks, over the turn
        float follow = stand.guardPlacement().keepsLooking()
                ? HEAD_FOLLOW
                : HEAD_FOLLOW * (1f - stand.getGuard(partialTick));
        if (follow <= 0f) {
            return;
        }
        float pitch = Mth.clamp(owner.getViewXRot(partialTick), -MAX_HEAD_PITCH, MAX_HEAD_PITCH);
        float headYaw = Mth.rotLerp(partialTick, owner.yHeadRotO, owner.yHeadRot);
        float bodyYaw = stand.getRenderYaw(partialTick) + stand.getGuardTurn(partialTick);
        float yaw = Mth.clamp(Mth.wrapDegrees(headYaw - bodyYaw), -MAX_HEAD_YAW, MAX_HEAD_YAW);
        // Added on top of the animation's head pose, which GeckoLib sets fresh every frame.
        // GeckoLib bones use negated pitch and yaw (the same as its own head turning).
        head.setRotX(head.getRotX() - pitch * follow * Mth.DEG_TO_RAD);
        head.setRotY(head.getRotY() - yaw * follow * Mth.DEG_TO_RAD);
        // Setting a rotation marks the bone as changed, and GeckoLib only puts a bone its animations don't move
        // (Made in Heaven's still head) back to its rest pose on the next frame if it isn't marked: without
        // this, the look was added again on top of the last frame's every frame and the head spun round.
        head.resetStateChanges();
    }

    /**
     * King Crimson's Epitaph (the face on its forehead) looks around while Epitaph is open: its pupils (their
     * own bones; other Stands have none) glide to each diagonal in turn ({@link EpitaphGaze}, the same looks at the
     * same time as the face on the user's screen), starting and ending at the centre. Looking up they only go sideways: the lid covers the top of the eye. Set every frame,
     * since no animation moves them.
     */
    private void lookAround(StandEntity stand, float partialTick) {
        GeoBone right = getAnimationProcessor().getBone("epitaph_pupil_right");
        GeoBone left = getAnimationProcessor().getBone("epitaph_pupil_left");
        if (right == null || left == null) {
            return;
        }
        float dx = 0f;
        float dy = 0f;
        EpitaphGaze.Gaze gaze = stand.getEpitaphGaze(partialTick);
        if (gaze != null) {
            // +X is the viewer's right; one texel of its face is a quarter pixel. The pupils glide between looks,
            // and back to the centre at the end
            dx = gaze.lerp(look -> look.x) * EPITAPH_PUPIL_REACH;
            dy = gaze.lerp(look -> look.y < 0 ? -1 : 0) * EPITAPH_PUPIL_REACH;
        }
        for (GeoBone pupil : new GeoBone[] {right, left}) {
            pupil.setPosX(dx);
            pupil.setPosY(dy);
        }
    }
}
