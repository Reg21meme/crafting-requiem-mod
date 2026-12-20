package com.reg21meme.jojo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/** The mod's keybinds (rebindable in Options > Controls > Key Binds > Crafting Requiem). */
public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories.craftingrequiem";

    public static final KeyMapping SUMMON_STAND = new KeyMapping(
            "key.craftingrequiem.summon_stand", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    private ModKeyMappings() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(SUMMON_STAND);
    }
}
