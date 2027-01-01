package com.reg21meme.jojo.item;

import com.reg21meme.jojo.CraftingRequiem;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Joseph's Glove, a plain leather glove (the user's ask: an item that acts like an empty hand). In the main hand it
 * counts as an empty hand, so the Stand still takes the clicks (item tag {@code craftingrequiem:counts_as_empty_hand}).
 * It is drawn worn on the arm, never held ({@code client/JosephGloveClient}). Crafted from three leather or rabbit hide
 * in an L, either or both.
 */
public final class JosephGlove {
    /** Items the Stand treats as an empty hand. */
    public static final TagKey<Item> COUNTS_AS_EMPTY_HAND =
            TagKey.create(Registries.ITEM, CraftingRequiem.id("counts_as_empty_hand"));

    /** Whether the player's main hand is free for their Stand: empty, or holding something that counts as empty. */
    public static boolean handFree(Player player) {
        ItemStack stack = player.getMainHandItem();
        return stack.isEmpty() || stack.is(COUNTS_AS_EMPTY_HAND);
    }

    private JosephGlove() {}
}
