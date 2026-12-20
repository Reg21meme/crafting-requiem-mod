package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CraftingRequiem.MODID);

    /** Setup check item: proves the mod, textures, lang and creative tab load. */
    public static final DeferredItem<Item> TEST_ITEM = ITEMS.registerSimpleItem("test_item");

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }

    private ModItems() {}
}
