package com.reg21meme.jojo.client.mixin;

import com.reg21meme.jojo.registry.ModItems;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Joseph's Glove is worn, not held: in first person the hand holding it is drawn as an empty hand, and
 * {@code JosephGloveClient.onRenderArm} puts the glove on it.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack craftingrequiem$gloveIsWorn(ItemStack stack) {
        return stack.is(ModItems.JOSEPH_GLOVE) ? ItemStack.EMPTY : stack;
    }
}
