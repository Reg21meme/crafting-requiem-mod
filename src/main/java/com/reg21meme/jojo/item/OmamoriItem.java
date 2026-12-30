package com.reg21meme.jojo.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * An omamori, a Japanese lucky charm, themed after a Stand: its blessing in four kanji on both sides. Held, it marks
 * whom its holder protects from their Wonder of U ({@link Omamori}). The tooltip gives the blessing
 * ({@code <name>.blessing}), what it means ({@code <name>.meaning}) and how to use it. Its art and two-sided model come
 * from {@code tools/omamori/make_omamori.py}.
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
        tooltip.add(Component.translatable("tooltip.craftingrequiem.omamori.use").withStyle(ChatFormatting.GRAY));
    }
}
