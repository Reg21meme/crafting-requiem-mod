package com.reg21meme.jojo.client.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the Time Erase ghosts draw an entity standing still, then put its walk back as it was. */
@Mixin(WalkAnimationState.class)
public interface WalkAnimationStateAccessor {
    @Accessor("speed")
    float craftingrequiem$getSpeed();

    @Accessor("speed")
    void craftingrequiem$setSpeed(float speed);

    @Accessor("speedOld")
    float craftingrequiem$getSpeedOld();

    @Accessor("speedOld")
    void craftingrequiem$setSpeedOld(float speedOld);

    @Accessor("position")
    float craftingrequiem$getPosition();

    @Accessor("position")
    void craftingrequiem$setPosition(float position);
}
