package com.reg21meme.jojo.client;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.client.book.CompendiumClient;
import com.reg21meme.jojo.registry.ModEntities;
import com.reg21meme.jojo.registry.ModMenus;
import com.reg21meme.jojo.registry.ModParticles;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client-only entry point. Never loaded on a dedicated server. */
@Mod(value = CraftingRequiem.MODID, dist = Dist.CLIENT)
public class CraftingRequiemClient {
    public CraftingRequiemClient(IEventBus modEventBus, ModContainer container) {
        // Mods screen > Crafting Requiem > Config
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modEventBus.addListener(ModKeyMappings::register);
        modEventBus.addListener(CraftingRequiemClient::registerRenderers);
        modEventBus.addListener(TimeEraseShaders::register);
        modEventBus.addListener(TimeEraseOverlay::register);
        modEventBus.addListener(EpitaphOverlay::register); // after Time Erase's layer: it goes above it
        modEventBus.addListener(AcceleratedRushOverlay::register); // above Epitaph's
        modEventBus.addListener(RacingClock::register); // above Epitaph's too, so under the rush's (registered after it)
        modEventBus.addListener(FlowOfCalamityClient::register); // right above Epitaph's, under the clock and the rush
        modEventBus.addListener(UniverseResetClient::register); // above everything
        modEventBus.addListener(RacingClock::registerShards); // the racing clock's shatter, over the reset's flash
        modEventBus.addListener(UniverseResetCracks::addLayers);
        modEventBus.addListener(CraftingRequiemClient::registerParticles);
        modEventBus.addListener(KnifeThrowClient::addLayers); // the knives in a throwing player's hand
        modEventBus.addListener(KnifeThrowClient::registerModels); // the knife, loaded on its own (it is no item)
        modEventBus.addListener(CraftingRequiemClient::registerScreens);
        modEventBus.addListener(JosephGloveClient::addLayers); // the glove, worn on the arm
        modEventBus.addListener(JosephGloveClient::registerExtensions); // the arm hangs as if empty
        CompendiumClient.init(); // the Stand Compendium: every Stand "???" until the server says otherwise, $(jojo:...)
        RainfallClient.init(); // Wonder of U's Rainfall: this client's own isRainingAt in its circle
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.KING_CRIMSON.get(), context -> new StandRenderer(context, "king_crimson"));
        // the rider is player sized, so it is drawn at the player's scale too
        event.registerEntityRenderer(ModEntities.MADE_IN_HEAVEN.get(), context -> new StandRenderer(context, "made_in_heaven"));
        event.registerEntityRenderer(ModEntities.WONDER_OF_U.get(), context -> new StandRenderer(context, "wonder_of_u"));
        event.registerEntityRenderer(ModEntities.MADE_IN_HEAVEN_KNIFE.get(), KnifeRenderer::new);
        event.registerEntityRenderer(ModEntities.TRAINING_DUMMY.get(), TrainingDummyRenderer::new);
        event.registerEntityRenderer(ModEntities.CALAMITY_OBJECT.get(), CalamityObjectRenderer::new);
        event.registerEntityRenderer(ModEntities.LIFTED_BLOCK.get(), LiftedBlockRenderer::new);
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.TRAINING_DUMMY.get(), TrainingDummyScreen::new);
    }

    private static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.BLEED_DRIP.get(), BleedDripParticle.Provider::new);
    }
}
