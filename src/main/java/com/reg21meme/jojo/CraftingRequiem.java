package com.reg21meme.jojo;

import com.mojang.logging.LogUtils;
import com.reg21meme.jojo.config.ModCommonConfig;
import com.reg21meme.jojo.network.ModNetwork;
import com.reg21meme.jojo.registry.ModAttachments;
import com.reg21meme.jojo.registry.ModBlocks;
import com.reg21meme.jojo.registry.ModCreativeTabs;
import com.reg21meme.jojo.registry.ModEffects;
import com.reg21meme.jojo.registry.ModEntities;
import com.reg21meme.jojo.registry.ModItems;
import com.reg21meme.jojo.registry.ModMenus;
import com.reg21meme.jojo.registry.ModParticles;
import com.reg21meme.jojo.registry.ModSounds;
import com.reg21meme.jojo.registry.ModStands;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

@Mod(CraftingRequiem.MODID)
public class CraftingRequiem {
    public static final String MODID = "craftingrequiem";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CraftingRequiem(IEventBus modEventBus, ModContainer modContainer) {
        ModItems.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModEntities.register(modEventBus);
        ModSounds.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModParticles.register(modEventBus);
        ModEffects.register(modEventBus);
        ModAttachments.register(modEventBus);
        ModStands.register(modEventBus);
        ModMenus.register(modEventBus);

        modContainer.registerConfig(ModConfig.Type.COMMON, ModCommonConfig.SPEC);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(ModNetwork::register);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        if (ModCommonConfig.LOG_STARTUP_MESSAGE.get()) {
            LOGGER.info("Crafting Requiem loaded.");
        }
    }

    /** Shorthand for a ResourceLocation in this mod's namespace. */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
