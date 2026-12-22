package com.reg21meme.jojo.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.reg21meme.jojo.stand.AbilitySlot;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The mod's keybinds (rebindable in Options > Controls > Key Binds > Crafting Requiem). */
public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories.craftingrequiem";

    public static final KeyMapping SUMMON_STAND = new KeyMapping(
            "key.craftingrequiem.summon_stand", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    /**
     * The Stand's basic attack and Block. By default they share the mouse buttons with vanilla's
     * Attack/Destroy and Use Item on purpose: with an empty main hand and the Stand out, the click
     * goes to the Stand ({@link ClientStandEvents}); otherwise it does what it normally does.
     */
    public static final KeyMapping STAND_ATTACK = new KeyMapping("key.craftingrequiem.stand_attack",
            KeyConflictContext.IN_GAME, InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_LEFT, CATEGORY);
    public static final KeyMapping STAND_BLOCK = new KeyMapping("key.craftingrequiem.stand_block",
            KeyConflictContext.IN_GAME, InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_RIGHT, CATEGORY);

    /**
     * The four ability slots every Stand shares: Z, X, C, V. X and C are also vanilla's creative
     * hotbar save/load keys (those only act together with a number key); that overlap is accepted.
     */
    public static final KeyMapping ABILITY_1 = abilityKey(AbilitySlot.ABILITY_1, GLFW.GLFW_KEY_Z);
    public static final KeyMapping ABILITY_2 = abilityKey(AbilitySlot.ABILITY_2, GLFW.GLFW_KEY_X);
    public static final KeyMapping ABILITY_3 = abilityKey(AbilitySlot.ABILITY_3, GLFW.GLFW_KEY_C);
    public static final KeyMapping ULTIMATE = abilityKey(AbilitySlot.ULTIMATE, GLFW.GLFW_KEY_V);

    private ModKeyMappings() {}

    /** key.craftingrequiem.ability_1 .. _3 and key.craftingrequiem.ultimate. */
    private static KeyMapping abilityKey(AbilitySlot slot, int key) {
        return new KeyMapping("key.craftingrequiem." + slot.getSerializedName(),
                KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key, CATEGORY);
    }

    /** The key of an ability slot. */
    public static KeyMapping ability(AbilitySlot slot) {
        return switch (slot) {
            case ABILITY_1 -> ABILITY_1;
            case ABILITY_2 -> ABILITY_2;
            case ABILITY_3 -> ABILITY_3;
            case ULTIMATE -> ULTIMATE;
        };
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(SUMMON_STAND);
        event.register(STAND_ATTACK);
        event.register(STAND_BLOCK);
        for (AbilitySlot slot : AbilitySlot.values()) {
            event.register(ability(slot));
        }
    }

    /**
     * True for the pairs that share a button on purpose (Stand Attack with Attack/Destroy, Stand Block
     * with Use Item), so the controls screen does not mark them as conflicting (see KeyMappingMixin).
     */
    public static boolean sharesButtonOnPurpose(KeyMapping a, KeyMapping b) {
        Options options = Minecraft.getInstance().options;
        if (options == null) {
            return false;
        }
        return isPair(a, b, STAND_ATTACK, options.keyAttack) || isPair(a, b, STAND_BLOCK, options.keyUse);
    }

    private static boolean isPair(KeyMapping a, KeyMapping b, KeyMapping first, KeyMapping second) {
        return (a == first && b == second) || (a == second && b == first);
    }
}
