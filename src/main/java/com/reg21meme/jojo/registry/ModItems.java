package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.item.EmptyStandDiscItem;
import com.reg21meme.jojo.item.StandDiscItem;
import com.reg21meme.jojo.item.TrainingDummyItem;
import com.reg21meme.jojo.stand.StandType;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CraftingRequiem.MODID);

    /** Setup check item: proves the mod, textures, lang and creative tab load. */
    public static final DeferredItem<Item> TEST_ITEM = ITEMS.registerSimpleItem("test_item");

    /** Places a Training Dummy (stacks to 16, like armor stands). */
    public static final DeferredItem<TrainingDummyItem> TRAINING_DUMMY =
            ITEMS.registerItem("training_dummy", TrainingDummyItem::new, new Item.Properties().stacksTo(16));

    /**
     * A Stand Disc for every Stand in {@link ModStands}, in its order, "&lt;stand&gt;_disc" (by the Stand's id): right
     * click takes its Stand in. Sold by Wandering Traders.
     */
    public static final Map<ResourceLocation, DeferredItem<StandDiscItem>> STAND_DISCS = standDiscs();

    /** An Empty Disc: right click stores your Stand in it (it becomes that Stand's disc). Sold by Wandering Traders. */
    public static final DeferredItem<EmptyStandDiscItem> EMPTY_STAND_DISC =
            ITEMS.registerItem("empty_stand_disc", EmptyStandDiscItem::new, new Item.Properties().stacksTo(16));

    private static Map<ResourceLocation, DeferredItem<StandDiscItem>> standDiscs() {
        Map<ResourceLocation, DeferredItem<StandDiscItem>> discs = new LinkedHashMap<>();
        for (DeferredHolder<StandType, ? extends StandType> stand : ModStands.STANDS.getEntries()) {
            discs.put(stand.getId(), ITEMS.registerItem(stand.getId().getPath() + "_disc",
                    properties -> new StandDiscItem(stand, properties), new Item.Properties().stacksTo(1)));
        }
        return Collections.unmodifiableMap(discs);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }

    private ModItems() {}
}
