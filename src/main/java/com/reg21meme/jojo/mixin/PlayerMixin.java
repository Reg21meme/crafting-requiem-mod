package com.reg21meme.jojo.mixin;

import com.reg21meme.jojo.stand.kingcrimson.ErasedPlayers;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Nobody hears an erased player (King Crimson's Time Erase): their footsteps and other sounds go out
 * through this method. Their own client plays their sounds through {@code LocalPlayer}'s version, so
 * they still hear themselves.
 */
@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$silentWhileErased(SoundEvent sound, float volume, float pitch, CallbackInfo ci) {
        if (ErasedPlayers.isErased((Player) (Object) this)) {
            ci.cancel();
        }
    }
}
