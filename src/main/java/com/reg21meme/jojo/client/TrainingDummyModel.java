package com.reg21meme.jojo.client;

import com.reg21meme.jojo.entity.TrainingDummy;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/**
 * The Training Dummy: a humanoid model (built from its script's geo, {@link GeoBoxModel}) that holds the pose it was
 * built in, arms spread. Being a {@link HumanoidModel}, vanilla's armor layer puts worn armor exactly on its parts.
 */
public class TrainingDummyModel extends HumanoidModel<TrainingDummy> {
    public TrainingDummyModel(ModelPart root) {
        super(root);
    }

    /** It never moves on its own (the renderer rocks the whole dummy when it's hit). */
    @Override
    public void setupAnim(TrainingDummy dummy, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        head.resetPose();
        hat.resetPose();
        body.resetPose();
        rightArm.resetPose();
        leftArm.resetPose();
        rightLeg.resetPose();
        leftLeg.resetPose();
    }
}
