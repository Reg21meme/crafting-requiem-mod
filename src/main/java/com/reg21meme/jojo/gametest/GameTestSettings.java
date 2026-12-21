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
 * can hurt each other.
 */
@EventBusSubscriber(modid = CraftingRequiem.MODID)
public final class GameTestSettings {
    private GameTestSettings() {}

    @SubscribeEvent
    static void onServerStarting(ServerStartingEvent event) {
        if (event.getServer() instanceof GameTestServer) {
            ModCommonConfig.ABILITY_COOLDOWNS.set(true);
            event.getServer().setPvpAllowed(true);
        }
    }
}
