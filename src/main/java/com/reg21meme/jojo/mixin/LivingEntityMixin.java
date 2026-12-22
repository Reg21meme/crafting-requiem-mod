package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An erased player (King Crimson's Time Erase) is out of reach on both sides: crosshairs and projectiles
 * go through them ({@code isPickable}, which projectiles check), and they neither push nor get pushed. Nothing
 * gives them away either: their potion effects (and Bleeding's drips) shed no particles, which invisible
 * entities otherwise still do now and then, and putting armour on makes no sound. And no mob notices them: every
 * mob's looking, fleeing, being tempted and targeting goes through {@code TargetingConditions}, which asks
 * {@code canBeSeenByAnyone} first (invisibility alone only shrinks how far a mob notices you, never under 2 blocks,
 * so wild cats still fled from an erased player standing next to them).
 */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$notPickableWhileErased(CallbackInfoReturnable<Boolean> cir) {
        if (ErasedPlayers.isErased((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "canBeSeenByAnyone", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$unseenWhileErased(CallbackInfoReturnable<Boolean> cir) {
        if (ErasedPlayers.isErased((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$notPushableWhileErased(CallbackInfoReturnable<Boolean> cir) {
        if (ErasedPlayers.isErased((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    /** The effect particle, the last thing {@code tickEffects} does. */
    @Inject(method = "tickEffects", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void craftingrequiem$noEffectParticlesWhileErased(CallbackInfo ci) {
        if (ErasedPlayers.isErased((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }

    /** The armour sound (only a game event follows it, which can go too). */
    @Inject(method = "onEquipItem", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V"))
    private void craftingrequiem$noEquipSoundWhileErased(CallbackInfo ci) {
        if (ErasedPlayers.isErased((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$pushNothingWhileErased(CallbackInfo ci) {
        if (ErasedPlayers.isErased((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
