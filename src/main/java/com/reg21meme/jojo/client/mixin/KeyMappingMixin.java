package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.client.ModKeyMappings;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Stand Attack shares the left mouse button with Attack/Destroy, and Stand Block the right one with
 * Use Item, on purpose (the Stand only takes the click with an empty hand). NeoForge marks any two
 * keybinds on the same button as conflicting (red in the controls screen); this makes those two
 * pairs not count as a conflict. Every other pair is checked as usual.
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void craftingrequiem$standButtonsAreShared(KeyMapping other, CallbackInfoReturnable<Boolean> result) {
        if (ModKeyMappings.sharesButtonOnPurpose((KeyMapping) (Object) this, other)) {
            result.setReturnValue(false);
        }
    }
}
