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

    // King Crimson's chop (left click with an empty hand while it is out)
    public static final ModConfigSpec.DoubleValue KING_CRIMSON_CHOP_DAMAGE = BUILDER
            .comment("Damage of each King Crimson chop, in half-hearts (5 = 2.5 hearts).")
            .defineInRange("kingCrimsonChopDamage", 5.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue KING_CRIMSON_CHOP_COOLDOWN = BUILDER
            .comment("Ticks between King Crimson chops (20 ticks = 1 second; a sword is about 12).")
            .defineInRange("kingCrimsonChopCooldownTicks", 12, 1, 200);

    public static final ModConfigSpec.DoubleValue KING_CRIMSON_CHOP_EXTRA_REACH = BUILDER
            .comment("King Crimson's chop reaches as far as the user's own melee attacks (3 blocks in survival),",
                    "plus this many blocks.")
            .defineInRange("kingCrimsonChopExtraReach", 0.0, -2.0, 8.0);

    public static final ModConfigSpec.IntValue CHOP_COMBO_WINDOW = BUILDER
            .comment("After a chop's cooldown ends, the next chop continues the combo (chop 1, 2, 3) if it starts",
                    "within this many ticks; otherwise the combo starts again from chop 1.")
            .defineInRange("chopComboWindowTicks", 10, 0, 200);

    // Block (right click with an empty hand while a Stand is out), shared by every Stand
    public static final ModConfigSpec.DoubleValue BLOCK_DAMAGE_MULTIPLIER = BUILDER
            .comment("While blocking, damage from the front that is not a Stand attack is multiplied by this",
                    "(0.5 = half damage). Stand attacks from the front are stopped completely.")
            .defineInRange("blockDamageMultiplier", 0.5, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue BLOCK_SPEED_PENALTY = BUILDER
            .comment("How much slower the user walks while blocking (0.4 = 40% slower).")
            .defineInRange("blockSpeedPenalty", 0.4, 0.0, 1.0);

    public static final ModConfigSpec.IntValue GUARD_BREAK_SLOW_TICKS = BUILDER
            .comment("How long a block breaker (e.g. Donut Punch) that lands on a blocking user slows them, in ticks.")
            .defineInRange("guardBreakSlowTicks", 20, 0, 200);

    public static final ModConfigSpec.IntValue GUARD_BREAK_BLOCK_COOLDOWN = BUILDER
            .comment("How long a block breaker that breaks the guard stops its user from blocking again, in ticks.")
            .defineInRange("guardBreakBlockCooldownTicks", 60, 0, 400);

    // Z/X/C/V abilities
    public static final ModConfigSpec.BooleanValue ABILITY_COOLDOWNS = BUILDER
            .comment("Whether Stand abilities (Z/X/C/V) have cooldowns. Off: every ability can be used again at once",
                    "(for testing). Also set by /jojo abilities cooldowns <true|false>. The basic attack keeps its speed.")
            .define("abilityCooldowns", true);

    // King Crimson's Time Skip (X while it is out)
    public static final ModConfigSpec.DoubleValue TIME_SKIP_DISTANCE = BUILDER
            .comment("How far King Crimson's Time Skip moves the user, in blocks (less if a wall is in the way).")
            .defineInRange("timeSkipDistance", 6.0, 1.0, 32.0);

    public static final ModConfigSpec.IntValue TIME_SKIP_COOLDOWN = BUILDER
            .comment("Ticks before Time Skip can be used again (20 ticks = 1 second).")
            .defineInRange("timeSkipCooldownTicks", 120, 0, 72000);

    // King Crimson's Time Erase (V while it is out; V again ends it early)
    public static final ModConfigSpec.IntValue TIME_ERASE_DURATION = BUILDER
            .comment("How long Time Erase lasts at most, in ticks (20 ticks = 1 second). The default, 167 (8.35 s),",
                    "brings the ending pink sweep in under the last part of the user's effect sound.")
            .defineInRange("timeEraseDurationTicks", 167, 20, 1200);

    public static final ModConfigSpec.DoubleValue TIME_ERASE_RADIUS = BUILDER
            .comment("Mobs and players within this many blocks when Time Erase starts are snapped back when it ends.")
            .defineInRange("timeEraseRadius", 32.0, 4.0, 128.0);

    public static final ModConfigSpec.IntValue TIME_ERASE_COOLDOWN = BUILDER
            .comment("Ticks before Time Erase can be used again, counted from when it ends.")
            .defineInRange("timeEraseCooldownTicks", 800, 0, 72000);

    public static final ModConfigSpec.DoubleValue TIME_ERASE_SPEED_BONUS = BUILDER
            .comment("Extra walking speed during Time Erase: 1.0 = +100% (twice as fast).")
            .defineInRange("timeEraseSpeedBonus", 1.0, 0.0, 4.0);

    public static final ModConfigSpec.DoubleValue TIME_ERASE_JUMP_BONUS = BUILDER
            .comment("How many blocks higher the user jumps during Time Erase.")
            .defineInRange("timeEraseJumpBonus", 1.0, 0.0, 4.0);

    public static final ModConfigSpec.DoubleValue DONUT_PUNCH_DAMAGE = BUILDER
            .comment("King Crimson's Donut Punch (Z) damage, in half-hearts. True damage: armor, Protection and",
                    "Resistance don't lower it.")
            .defineInRange("donutPunchDamage", 8.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue DONUT_PUNCH_WINDUP = BUILDER
            .comment("Ticks King Crimson draws its fist back before the Donut Punch lands.")
            .defineInRange("donutPunchWindupTicks", 10, 0, 100);

    public static final ModConfigSpec.DoubleValue DONUT_PUNCH_EXTRA_REACH = BUILDER
            .comment("How much further than the chop the Donut Punch reaches (King Crimson lunges), in blocks.")
            .defineInRange("donutPunchExtraReach", 1.0, 0.0, 8.0);

    public static final ModConfigSpec.IntValue DONUT_PUNCH_COOLDOWN = BUILDER
            .comment("Ticks before the Donut Punch can be used again, counted from the press.")
            .defineInRange("donutPunchCooldownTicks", 240, 0, 72000);

    public static final ModConfigSpec.IntValue DONUT_PUNCH_MISS_COOLDOWN = BUILDER
            .comment("Ticks before the Donut Punch can be used again after it hits nothing, counted from the punch.")
            .defineInRange("donutPunchMissCooldownTicks", 80, 0, 72000);

    public static final ModConfigSpec.IntValue BLEED_DURATION = BUILDER
            .comment("Ticks each stack of Bleeding lasts (every Donut Punch adds one).")
            .defineInRange("bleedDurationTicks", 120, 1, 72000);

    public static final ModConfigSpec.DoubleValue BLEED_DAMAGE = BUILDER
            .comment("Damage each stack of Bleeding deals every second, in half-hearts.")
            .defineInRange("bleedDamagePerSecond", 1.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue EPITAPH_WINDOW = BUILDER
            .comment("Ticks Epitaph (C) stays open, waiting for a hit to dodge.")
            .defineInRange("epitaphWindowTicks", 200, 1, 72000);

    public static final ModConfigSpec.IntValue EPITAPH_COOLDOWN = BUILDER
            .comment("Ticks before Epitaph can be used again, counted from when it closes.")
            .defineInRange("epitaphCooldownTicks", 400, 0, 72000);

    public static final ModConfigSpec.DoubleValue EPITAPH_BEHIND_GAP = BUILDER
            .comment("Blocks between the attacker's back and the user after Epitaph's dodge puts them behind it.")
            .defineInRange("epitaphBehindGap", 0.6, 0.0, 4.0);

    public static final ModConfigSpec.DoubleValue EPITAPH_SIDESTEP = BUILDER
            .comment("How many blocks Epitaph sidesteps a projectile (stopping at walls).")
            .defineInRange("epitaphSidestepDistance", 3.0, 0.5, 8.0);

    public static final ModConfigSpec.IntValue EPITAPH_SLOWNESS_TICKS = BUILDER
            .comment("Ticks of Slowness for whoever hits (or shoots) an Epitaph user and gets dodged. 0 = none.")
            .defineInRange("epitaphSlownessTicks", 60, 0, 1200);

    public static final ModConfigSpec.IntValue EPITAPH_SLOWNESS_LEVEL = BUILDER
            .comment("The level of that Slowness (1 = Slowness I).")
            .defineInRange("epitaphSlownessLevel", 3, 1, 10);

    public static final ModConfigSpec.IntValue EPITAPH_DAZE_TICKS = BUILDER
            .comment("Ticks after an Epitaph dodge during which whoever got dodged can't hurt the user, and a mob loses",
                    "them as its target and can't pick them again (even if the user hits it). 0 = none.")
            .defineInRange("epitaphDazeTicks", 40, 0, 1200);

    public static final ModConfigSpec.DoubleValue MADE_IN_HEAVEN_SPEED_BONUS = BUILDER
            .comment("Extra walking speed while Made in Heaven is out (its passive): 1.5 = +150% (2.5x as fast).")
            .defineInRange("madeInHeavenSpeedBonus", 1.5, 0.0, 9.0);

    public static final ModConfigSpec.DoubleValue MADE_IN_HEAVEN_JUMP_BONUS = BUILDER
            .comment("How many blocks higher the user jumps while Made in Heaven is out (its passive).")
            .defineInRange("madeInHeavenJumpBonus", 1.0, 0.0, 4.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ModCommonConfig() {}
}
