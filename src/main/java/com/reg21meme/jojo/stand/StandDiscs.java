package com.reg21meme.jojo.stand;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.ModColors;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.item.StandDiscItem;
import com.reg21meme.jojo.registry.ModItems;
import com.reg21meme.jojo.registry.ModStands;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Stand Discs: how a player gets a Stand in survival. Every Wandering Trader sells one random Stand's disc (for emerald
 * blocks, by its tier) and Empty Discs, and says a line in chat when he sells one. See {@link StandDiscItem} for using
 * them.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class StandDiscs {
    /** How many times one trader sells his Stand's disc, and his Empty Discs. */
    public static final int STAND_DISC_USES = 1;
    public static final int EMPTY_DISC_USES = 4;
    /** A trader says nothing again to the same buyer within this many ticks (buying several Empty Discs at once). */
    private static final int LINE_GAP_TICKS = 60;

    /**
     * How many lines the trader has for each Stand's disc, by the Stand's id path: "trader.craftingrequiem.&lt;stand&gt;.N"
     * (1..count) in en_us.json. A Stand with none here gets the {@link #GENERIC_LINES}.
     */
    private static final Map<String, Integer> LINES = Map.of("king_crimson", 3, "made_in_heaven", 3);
    /** "trader.craftingrequiem.stand_disc.N": for a Stand he has no lines of its own for. */
    private static final int GENERIC_LINES = 2;
    /** "trader.craftingrequiem.empty_stand_disc.N". */
    private static final int EMPTY_LINES = 2;

    private record Said(long gameTime, String key) {}

    /** The last line each trader said, and when (weak: a gone trader is forgotten). */
    private static final Map<WanderingTrader, Said> LAST_LINE = new WeakHashMap<>();

    private StandDiscs() {}

    /** A Stand's number, like a Pokédex's: its place in {@link ModStands}, from 1 (King Crimson 1, Made in Heaven 2). */
    public static int number(StandType type) {
        int number = 1;
        for (DeferredHolder<StandType, ? extends StandType> holder : ModStands.STANDS.getEntries()) {
            if (holder.get() == type) {
                return number;
            }
            number++;
        }
        return 0;
    }

    /** The colour a tier is written in (a disc's name, its tooltip's tier). */
    public static int tierColour(StandTier tier) {
        return switch (tier) {
            case F -> ModColors.TIER_F;
            case E -> ModColors.TIER_E;
            case D -> ModColors.TIER_D;
            case C -> ModColors.TIER_C;
            case B -> ModColors.TIER_B;
            case A -> ModColors.TIER_A;
            case S -> ModColors.TIER_S;
            case INFINITY -> ModColors.TIER_INFINITY;
        };
    }

    /** What a Wandering Trader asks for a Stand's disc, in emerald blocks, by its tier (the config). */
    public static int price(StandTier tier) {
        return switch (tier) {
            case F -> ModCommonConfig.STAND_DISC_PRICE_F.get();
            case E -> ModCommonConfig.STAND_DISC_PRICE_E.get();
            case D -> ModCommonConfig.STAND_DISC_PRICE_D.get();
            case C -> ModCommonConfig.STAND_DISC_PRICE_C.get();
            case B -> ModCommonConfig.STAND_DISC_PRICE_B.get();
            case A -> ModCommonConfig.STAND_DISC_PRICE_A.get();
            case S -> ModCommonConfig.STAND_DISC_PRICE_S.get();
            case INFINITY -> ModCommonConfig.STAND_DISC_PRICE_INFINITY.get();
        };
    }

    /** One disc of the Stand. */
    public static ItemStack disc(StandType type) {
        return new ItemStack(ModItems.STAND_DISCS.get(type.id()).get());
    }

    /**
     * One disc of {@code used} turns into {@code into} (the Stand that went into it; empty = it's used up): in the hand
     * if it was the last one, else into the inventory (or dropped when that's full). Returns what the hand holds now.
     * The same in creative: vanilla's {@code consume} and {@code ItemUtils.createFilledResult} keep the used item there,
     * so a disc gave its Stand and stayed, and a swap handed out a second disc (the user's ask: a disc always changes).
     */
    public static ItemStack turnInto(ItemStack used, Player player, ItemStack into) {
        used.shrink(1);
        if (used.isEmpty()) {
            return into;
        }
        if (!into.isEmpty() && !player.getInventory().add(into)) {
            player.drop(into, false);
        }
        return used;
    }

    /**
     * Adds the trader's disc offers, after his own (from {@code WanderingTraderMixin}, once, when his offers are made):
     * every Stand's disc, in the order of their numbers (the user's ask), and the Empty Discs.
     */
    public static void addTrades(WanderingTrader trader, MerchantOffers offers) {
        for (DeferredHolder<StandType, ? extends StandType> holder : ModStands.STANDS.getEntries()) {
            StandType type = holder.get();
            offers.add(new MerchantOffer(new ItemCost(Items.EMERALD_BLOCK, price(type.tier())), disc(type),
                    STAND_DISC_USES, 1, 0f));
        }
        offers.add(new MerchantOffer(new ItemCost(Items.EMERALD_BLOCK, ModCommonConfig.EMPTY_STAND_DISC_PRICE.get()),
                new ItemStack(ModItems.EMPTY_STAND_DISC.get()), EMPTY_DISC_USES, 1, 0f));
    }

    /**
     * The line the trader says when he sells this, as a translation key: one of its Stand's (never the one he said
     * last), or null if it isn't a disc.
     */
    @Nullable
    public static String lineKey(ItemStack sold, RandomSource random, @Nullable String last) {
        String prefix;
        int count;
        if (sold.getItem() instanceof StandDiscItem disc) {
            String stand = disc.stand().id().getPath();
            count = LINES.getOrDefault(stand, 0);
            prefix = count > 0 ? stand : "stand_disc";
            count = count > 0 ? count : GENERIC_LINES;
        } else if (sold.is(ModItems.EMPTY_STAND_DISC.get())) {
            prefix = "empty_stand_disc";
            count = EMPTY_LINES;
        } else {
            return null;
        }
        String key;
        do {
            key = "trader." + CraftingRequiem.MODID + "." + prefix + "." + (1 + random.nextInt(count));
        } while (count > 1 && key.equals(last));
        return key;
    }

    /** Every line key there is, for each Stand, the generic ones and the Empty Disc's (to check en_us.json has them). */
    public static List<String> allLineKeys() {
        List<String> keys = new java.util.ArrayList<>();
        String root = "trader." + CraftingRequiem.MODID + ".";
        LINES.forEach((stand, count) -> {
            for (int i = 1; i <= count; i++) {
                keys.add(root + stand + "." + i);
            }
        });
        for (int i = 1; i <= GENERIC_LINES; i++) {
            keys.add(root + "stand_disc." + i);
        }
        for (int i = 1; i <= EMPTY_LINES; i++) {
            keys.add(root + "empty_stand_disc." + i);
        }
        return keys;
    }

    /** After a disc trade the Wandering Trader tells the buyer about it in chat, like "&lt;Wandering Trader&gt; ...". */
    @SubscribeEvent
    static void onTrade(TradeWithVillagerEvent event) {
        if (!(event.getAbstractVillager() instanceof WanderingTrader trader) || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long now = trader.level().getGameTime();
        Said last = LAST_LINE.get(trader);
        if (last != null && now - last.gameTime() < LINE_GAP_TICKS) {
            return; // one line for a handful bought at once
        }
        String key = lineKey(event.getMerchantOffer().getResult(), trader.getRandom(), last == null ? null : last.key());
        if (key == null) {
            return;
        }
        LAST_LINE.put(trader, new Said(now, key));
        player.sendSystemMessage(Component.translatable("chat.type.text", trader.getDisplayName(), Component.translatable(key)));
    }
}
