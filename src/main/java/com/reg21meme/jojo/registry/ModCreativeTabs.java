package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CraftingRequiem.MODID);

    /** The mod's one creative tab. Shows every item registered in ModItems but the test item (the user's ask). */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB = CREATIVE_MODE_TABS.register(
            CraftingRequiem.MODID,
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + CraftingRequiem.MODID))
                    .icon(() -> ModItems.STAND_COMPENDIUM.get().getDefaultInstance())
                    .displayItems((params, output) ->
                            ModItems.ITEMS.getEntries().stream()
                                    .filter(item -> item != ModItems.TEST_ITEM)
                                    .forEach(item -> output.accept(item.get())))
                    .build());

    public static void register(IEventBus modEventBus) {
        CREATIVE_MODE_TABS.register(modEventBus);
    }

    private ModCreativeTabs() {}
}
