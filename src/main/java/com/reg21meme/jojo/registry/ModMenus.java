package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.menu.TrainingDummyMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, CraftingRequiem.MODID);

    /** A Training Dummy's armor and settings; the client finds the dummy by the entity id sent with it. */
    public static final DeferredHolder<MenuType<?>, MenuType<TrainingDummyMenu>> TRAINING_DUMMY =
            MENUS.register("training_dummy", () -> IMenuTypeExtension.create(TrainingDummyMenu::fromNetwork));

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }

    private ModMenus() {}
}
