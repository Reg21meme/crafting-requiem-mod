package com.reg21meme.jojo.item;

import com.reg21meme.jojo.stand.StandDiscs;
import com.reg21meme.jojo.stand.StandManager;
import com.reg21meme.jojo.stand.StandType;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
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
 * A Stand's disc ("King Crimson Disc", "No. 1 · Tier A"). Right click takes its Stand in: with no Stand you get it and
 * the disc is used up; with another Stand you swap, and the one you had goes back into its own disc, in your hand or
 * inventory. A disc of the Stand you already have does nothing.
 */
public class StandDiscItem extends Item {
    private final Supplier<? extends StandType> stand;

    public StandDiscItem(Supplier<? extends StandType> stand, Properties properties) {
        super(properties);
        this.stand = stand;
    }

    public StandType stand() {
        return stand.get();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        StandType type = stand();
        Optional<StandType> current = StandManager.getStand(player); // the client has its own copy (synced)
        if (current.isPresent() && current.get() == type) {
            player.displayClientMessage(Component.translatable("message.craftingrequiem.disc.already", type.displayName()), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        StandManager.giveStand(serverPlayer, type);
        player.awardStat(Stats.ITEM_USED.get(this));
        if (current.isEmpty()) {
            stack.consume(1, player);
            player.displayClientMessage(Component.translatable("message.craftingrequiem.disc.took_in", type.displayName()), true);
            return InteractionResultHolder.success(stack);
        }
        // the Stand they had goes into its disc: in the hand if the disc used was the last one, else the inventory
        ItemStack result = ItemUtils.createFilledResult(stack, player, StandDiscs.disc(current.get()), false);
        player.displayClientMessage(Component.translatable("message.craftingrequiem.disc.swapped", type.displayName(),
                current.get().displayName()), true);
        return InteractionResultHolder.success(result);
    }

    /** The name in its tier's colour. */
    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack)).withColor(StandDiscs.tierColour(stand().tier()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        StandType type = stand();
        Component tier = Component.literal(type.tier().label()).withColor(StandDiscs.tierColour(type.tier()));
        tooltip.add(Component.translatable("item.craftingrequiem.stand_disc.info", StandDiscs.number(type), tier)
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.craftingrequiem.stand_disc.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
