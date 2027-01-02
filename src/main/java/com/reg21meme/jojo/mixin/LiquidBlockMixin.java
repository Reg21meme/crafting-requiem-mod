package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.madeinheaven.WaterRunning;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Made in Heaven's user runs over water during C and V ({@link WaterRunning}): the water's surface has a collision shape
 * for them. Both sides, since a player's own client moves them and the server checks the move.
 */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {
    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$runOnWater(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                                            CallbackInfoReturnable<VoxelShape> info) {
        VoxelShape surface = WaterRunning.surface(state, level, pos, context);
        if (surface != null) {
            info.setReturnValue(surface);
        }
    }
}
