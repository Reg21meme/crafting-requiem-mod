package com.reg21meme.jojo.client;

import com.reg21meme.jojo.entity.StandEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * GeckoLib model for a humanoid Stand. On top of its animations, the Stand's head turns part of the
 * way toward where its owner is looking (up, down and to the sides).
 */
public class StandModel extends DefaultedEntityGeoModel<StandEntity> {
    /** How much of the owner's look the Stand's head follows (1 = all of it). */
    private static final float HEAD_FOLLOW = 0.7f;
    private static final float MAX_HEAD_PITCH = 50f;
    private static final float MAX_HEAD_YAW = 60f;

    public StandModel(ResourceLocation assetSubpath) {
        super(assetSubpath);
    }

    @Override
    public void setCustomAnimations(StandEntity stand, long instanceId, AnimationState<StandEntity> state) {
        super.setCustomAnimations(stand, instanceId, state);
        Player owner = stand.getOwner();
        GeoBone head = getAnimationProcessor().getBone("head");
        if (owner == null || head == null) {
            return;
        }
        float partialTick = state.getPartialTick();
        float pitch = Mth.clamp(owner.getViewXRot(partialTick), -MAX_HEAD_PITCH, MAX_HEAD_PITCH);
        float headYaw = Mth.rotLerp(partialTick, owner.yHeadRotO, owner.yHeadRot);
        float yaw = Mth.clamp(Mth.wrapDegrees(headYaw - stand.getRenderYaw(partialTick)), -MAX_HEAD_YAW, MAX_HEAD_YAW);
        // Added on top of the animation's head pose, which GeckoLib sets fresh every frame.
        // GeckoLib bones use negated pitch and yaw (the same as its own head turning).
        head.setRotX(head.getRotX() - pitch * HEAD_FOLLOW * Mth.DEG_TO_RAD);
        head.setRotY(head.getRotY() - yaw * HEAD_FOLLOW * Mth.DEG_TO_RAD);
    }
}
