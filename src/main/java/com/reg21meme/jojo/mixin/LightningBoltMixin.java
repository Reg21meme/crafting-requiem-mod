package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.wonderofu.BadLuck;
import java.util.List;
import net.minecraft.advancements.critereon.LightningStrikeTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A bolt Wonder of U's Calamity calls down only looks like lightning ({@code BadLuck.isCalamityBolt}): a visual-only
 * bolt still powers a lightning rod under it, scrapes the copper round it and counts for the Surge Protector
 * advancement, and bad luck changes nothing in the world (the user's ask).
 */
@Mixin(LightningBolt.class)
public abstract class LightningBoltMixin {
    @Inject(method = "powerLightningRod", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$noRod(CallbackInfo info) {
        if (BadLuck.isCalamityBolt((Entity) (Object) this)) {
            info.cancel();
        }
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LightningBolt;clearCopperOnLightningStrike(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void craftingrequiem$noCopper(Level level, BlockPos pos) {
        if (!BadLuck.isCalamityBolt((Entity) (Object) this)) {
            LightningBoltInvoker.craftingrequiem$clearCopper(level, pos);
        }
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/LightningStrikeTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/LightningBolt;Ljava/util/List;)V"))
    private void craftingrequiem$noAdvancement(LightningStrikeTrigger trigger, ServerPlayer player, LightningBolt bolt, List<Entity> struck) {
        if (!BadLuck.isCalamityBolt(bolt)) {
            trigger.trigger(player, bolt, struck);
        }
    }
}
