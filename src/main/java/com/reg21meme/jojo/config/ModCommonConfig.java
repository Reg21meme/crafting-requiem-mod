package com.reg21meme.jojo.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** COMMON config: saved as config/craftingrequiem-common.toml. */
public final class ModCommonConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue LOG_STARTUP_MESSAGE = BUILDER
            .comment("Log a message during common setup to confirm the mod loaded.")
            .define("logStartupMessage", true);

    public static final ModConfigSpec.BooleanValue STAND_SUMMON_VOICE = BUILDER
            .comment("Play the user's voice calling the Stand out when it is summoned (everyone nearby hears it).")
            .define("standSummonVoice", true);

    public static final ModConfigSpec.BooleanValue STAND_SUMMON_EFFECT = BUILDER
            .comment("Play the Stand's sound effect when it is summoned (only Stand users hear it).")
            .define("standSummonEffect", true);

    public static final ModConfigSpec.BooleanValue STAND_UNSUMMON_EFFECT = BUILDER
            .comment("Play the Stand's sound effect when it is put away (only Stand users hear it).")
            .define("standUnsummonEffect", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ModCommonConfig() {}
}
