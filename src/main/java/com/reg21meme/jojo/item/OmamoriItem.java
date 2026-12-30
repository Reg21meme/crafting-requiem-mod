package com.reg21meme.jojo.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * An omamori, a Japanese lucky charm, themed after a Stand: its blessing in four kanji on both sides. No use yet (the
 * user's ask: in the game for now). The tooltip gives the blessing ({@code <name>.blessing}) and what it means
 * ({@code <name>.meaning}). Its art and two-sided model come from {@code tools/omamori/make_omamori.py}.
 */
public class OmamoriItem extends Item {
    public OmamoriItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".blessing").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(getDescriptionId() + ".meaning")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
