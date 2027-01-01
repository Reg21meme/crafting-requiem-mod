package com.reg21meme.jojo.item;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.registry.ModAttachments;
import com.reg21meme.jojo.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * The Stand Compendium: a Patchouli book about every Stand (its model, tier, stats, moves and facts), and the basics.
 * Its pages are {@code assets/craftingrequiem/patchouli_books/stand_compendium/} (made by
 * {@code tools/stand_compendium/make_stand_compendium.py}); the client side is {@code client/book/}.
 * Every player is given one the first time they join a world ({@code giveStandCompendium}); it is also crafted from a
 * book and an Empty Disc.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class StandCompendium {
    /** The Patchouli book's id: data/craftingrequiem/patchouli_books/stand_compendium/book.json. */
    public static final ResourceLocation BOOK_ID = CraftingRequiem.id("stand_compendium");

    private StandCompendium() {}

    /**
     * Gives the player a Stand Compendium if they were never given one, unless the config turns it off: into the
     * backpack (not the hotbar, so a new player's hand stays empty for their Stand), else anywhere in the inventory,
     * else dropped at their feet. Returns whether it gave one.
     */
    public static boolean giveOnFirstJoin(ServerPlayer player) {
        if (!ModCommonConfig.GIVE_STAND_COMPENDIUM.get() || player.getData(ModAttachments.GOT_STAND_COMPENDIUM)) {
            return false;
        }
        player.setData(ModAttachments.GOT_STAND_COMPENDIUM, true);
        ItemStack book = new ItemStack(ModItems.STAND_COMPENDIUM.get());
        Inventory inventory = player.getInventory();
        for (int slot = Inventory.getSelectionSize(); slot < inventory.items.size(); slot++) {
            if (inventory.items.get(slot).isEmpty()) {
                inventory.setItem(slot, book);
                return true;
            }
        }
        if (!inventory.add(book)) {
            player.drop(book, false);
        }
        return true;
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            giveOnFirstJoin(player);
        }
    }
}
