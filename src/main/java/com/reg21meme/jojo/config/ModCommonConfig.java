package com.reg21meme.jojo.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** COMMON config: saved as config/craftingrequiem-common.toml. */
public final class ModCommonConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue LOG_STARTUP_MESSAGE = BUILDER
            .comment("Log a message during common setup to confirm the mod loaded.")
            .define("logStartupMessage", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ModCommonConfig() {}
}
