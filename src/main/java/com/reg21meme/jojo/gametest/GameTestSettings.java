package com.reg21meme.jojo.gametest;

import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;

/**
 * The test server reads the same run/config file as the game, which may hold settings changed for play
 * (e.g. {@code /jojo abilities cooldowns false}). The tests expect the defaults for those, so the test
 * server puts them back when it starts: in memory only, the file is not touched.
 *
 * <p>It also allows PvP, as single player and a default server do (the test server has it off), so mock players
 * can hurt each other, and sets Afterimages' chances to 0, so a Made in Heaven user's hits land every time unless a
 * test about Afterimages sets them (a random dodge would make other tests fail now and then). Mock players join like
 * real ones, so it also stops the Stand Compendium being handed to them (only its own test turns that on).
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class GameTestSettings {
    private GameTestSettings() {}

    /** Every Afterimages chance (normally, during Accelerated World, during Universe Reset) to {@code chance}. */
    static void setAfterimagesChance(double chance) {
        ModCommonConfig.AFTERIMAGES_CHANCE.set(chance);
        ModCommonConfig.AFTERIMAGES_WORLD_CHANCE.set(chance);
        ModCommonConfig.AFTERIMAGES_RESET_CHANCE.set(chance);
    }

    @SubscribeEvent
    static void onServerStarting(ServerStartingEvent event) {
        if (event.getServer() instanceof GameTestServer) {
            ModCommonConfig.ABILITY_COOLDOWNS.set(true);
            setAfterimagesChance(0);
            ModCommonConfig.GIVE_STAND_COMPENDIUM.set(false);
            event.getServer().setPvpAllowed(true);
        }
    }
}
