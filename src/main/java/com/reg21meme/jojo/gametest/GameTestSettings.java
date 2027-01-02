package com.reg21meme.jojo.gametest;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.reg21meme.jojo.CraftingRequiem;
import com.reg21meme.jojo.config.ModCommonConfig;
import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.server.ServerStartingEvent;

/**
 * The test server reads the same run/config file as the game, which may hold settings changed for play
 * (e.g. {@code /jojo abilities cooldowns false}), or a value a setting's old default wrote (the file keeps it when the
 * default changes). The tests expect the defaults, so the test server puts every setting back to its default when it
 * starts: in memory only, the file is not touched.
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

    /** Every setting in {@code values} (and the sections in it) back to its default. */
    private static void resetAll(UnmodifiableConfig values) {
        for (Object value : values.valueMap().values()) {
            if (value instanceof UnmodifiableConfig section) {
                resetAll(section);
            } else if (value instanceof ModConfigSpec.ConfigValue<?> setting) {
                reset(setting);
            }
        }
    }

    private static <T> void reset(ModConfigSpec.ConfigValue<T> setting) {
        setting.set(setting.getDefault());
    }

    @SubscribeEvent
    static void onServerStarting(ServerStartingEvent event) {
        if (event.getServer() instanceof GameTestServer) {
            resetAll(ModCommonConfig.SPEC.getValues());
            setAfterimagesChance(0);
            ModCommonConfig.GIVE_STAND_COMPENDIUM.set(false);
            event.getServer().setPvpAllowed(true);
        }
    }
}
