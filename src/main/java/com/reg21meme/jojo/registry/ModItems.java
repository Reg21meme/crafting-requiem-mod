package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.item.EmptyStandDiscItem;
import com.reg21meme.jojo.item.OmamoriItem;
import com.reg21meme.jojo.item.StandCompendiumItem;
import com.reg21meme.jojo.item.StandDiscItem;
import com.reg21meme.jojo.item.TrainingDummyItem;
import com.reg21meme.jojo.stand.StandType;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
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

    /** The Stand Compendium: right click opens the Patchouli book about every Stand (see {@code StandCompendium}). */
    public static final DeferredItem<StandCompendiumItem> STAND_COMPENDIUM =
            ITEMS.registerItem("stand_compendium", StandCompendiumItem::new, new Item.Properties().stacksTo(1));

    /**
     * Omamori, lucky charms themed after Stands ("&lt;stand&gt;_omamori"): no use yet, in the game for now (the user's
     * ask). Their art and models: {@code tools/omamori/make_omamori.py} (its IN_GAME list).
     */
    public static final DeferredItem<OmamoriItem> KING_CRIMSON_OMAMORI = omamori("king_crimson");
    public static final DeferredItem<OmamoriItem> THE_HAND_OMAMORI = omamori("the_hand");
    public static final DeferredItem<OmamoriItem> STICKY_FINGERS_OMAMORI = omamori("sticky_fingers");
    public static final DeferredItem<OmamoriItem> STAR_PLATINUM_OMAMORI = omamori("star_platinum");
    public static final List<DeferredItem<OmamoriItem>> OMAMORI =
            List.of(KING_CRIMSON_OMAMORI, THE_HAND_OMAMORI, STICKY_FINGERS_OMAMORI, STAR_PLATINUM_OMAMORI);

    /**
     * Joseph's Glove: counts as an empty hand for the Stand, and is drawn worn on the arm (see {@code JosephGlove}).
     * Its art: {@code tools/joseph_glove/make_joseph_glove.py}.
     */
    public static final DeferredItem<Item> JOSEPH_GLOVE =
            ITEMS.registerSimpleItem("joseph_glove", new Item.Properties().stacksTo(1));

    private static DeferredItem<OmamoriItem> omamori(String stand) {
        return ITEMS.registerItem(stand + "_omamori", OmamoriItem::new, new Item.Properties().stacksTo(16));
    }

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
