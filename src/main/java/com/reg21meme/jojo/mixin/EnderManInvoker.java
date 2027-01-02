package com.reg21meme.jojo.mixin;

import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * An enderman's own random teleport: Wonder of U's Calamity drops water on an enderman chasing its user, and it
 * teleports away as it does from rain ({@code BadLuck.ENDERMAN_WATER}).
 */
@Mixin(EnderMan.class)
public interface EnderManInvoker {
    @Invoker("teleport")
    boolean craftingrequiem$teleport();
}
