package com.reg21meme.jojo.item;

import com.reg21meme.jojo.stand.StandDiscs;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * An Empty Disc: right click stores your Stand in it. You no longer have a Stand, and the disc becomes that Stand's
 * disc (in your hand, or your inventory if you held several). Does nothing without a Stand.
 */
public class EmptyStandDiscItem extends Item {
    public EmptyStandDiscItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Optional<StandType> current = StandManager.getStand(player); // the client has its own copy (synced)
        if (current.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.disc.nothing_to_store"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        StandManager.clearStand(serverPlayer);
        player.awardStat(Stats.ITEM_USED.get(this));
        player.displayClientMessage(Component.translatable("message.craftingrequiem.disc.stored", current.get().displayName()), true);
        return InteractionResultHolder.success(ItemUtils.createFilledResult(stack, player, StandDiscs.disc(current.get()), false));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.craftingrequiem.empty_stand_disc.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
