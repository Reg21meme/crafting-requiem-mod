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

    public static final ModConfigSpec.IntValue STAND_SUMMON_KEY_COOLDOWN_TICKS = BUILDER
            .comment("After the summon key (G) brings a Stand out or puts it away, it does nothing for this many ticks",
                    "(20 = 1 second), so it can't be spammed. Whatever the last press still plays is cut off by the next.")
            .defineInRange("standSummonKeyCooldownTicks", 20, 0, 200);

    // Every Stand's melee reach
    public static final ModConfigSpec.DoubleValue STAND_EXTRA_REACH = BUILDER
            .comment("A Stand fights about a block in front of its user, so its basic attack reaches this many blocks",
                    "further than the user's own melee attacks (3 in survival: 1.0 makes it 4). Made in Heaven doesn't",
                    "get it (it fights right in front of its user; see madeInHeavenStrikeExtraReach).")
            .defineInRange("standExtraReach", 1.0, 0.0, 8.0);

    // King Crimson's chop (left click with an empty hand while it is out)
    public static final ModConfigSpec.DoubleValue KING_CRIMSON_CHOP_DAMAGE = BUILDER
            .comment("Damage of King Crimson's first two chops, in half-hearts (6 = 3 hearts).")
            .defineInRange("kingCrimsonChopDamage", 6.0, 0.0, 100.0);

    public static final ModConfigSpec.DoubleValue KING_CRIMSON_CHOP_FINISHER_DAMAGE = BUILDER
            .comment("Damage of the third chop, the X-slash that ends the combo, in half-hearts (8 = 4 hearts: the",
                    "whole combo deals 20, a full health bar).")
            .defineInRange("kingCrimsonChopFinisherDamage", 8.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue KING_CRIMSON_CHOP_COOLDOWN = BUILDER
            .comment("Ticks between King Crimson chops (20 ticks = 1 second; a sword is about 12).")
            .defineInRange("kingCrimsonChopCooldownTicks", 12, 1, 200);

    public static final ModConfigSpec.DoubleValue KING_CRIMSON_CHOP_EXTRA_REACH = BUILDER
            .comment("King Crimson's chop reaches as far as the user's own melee attacks (3 blocks in survival),",
                    "plus standExtraReach, plus this many blocks.")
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
            .comment("Ticks each stack of Bleeding from a Donut Punch lasts (every punch adds one).")
            .defineInRange("bleedDurationTicks", 140, 1, 72000);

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

    // Made in Heaven's second passive, Afterimages: a share of the hits go through its user
    public static final ModConfigSpec.DoubleValue AFTERIMAGES_CHANCE = BUILDER
            .comment("The share of hits (from an attacker) that go through Made in Heaven's user (0.25 = 25%).")
            .defineInRange("afterimagesChance", 0.25, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue AFTERIMAGES_WORLD_CHANCE = BUILDER
            .comment("The share of hits that go through them while Accelerated World (C) is on.")
            .defineInRange("afterimagesWorldChance", 0.75, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue AFTERIMAGES_RESET_CHANCE = BUILDER
            .comment("The share of hits that go through them while Universe Reset (V) is on.")
            .defineInRange("afterimagesResetChance", 1.0, 0.0, 1.0);

    // Made in Heaven's Rapid Strikes (left click with an empty hand while it is out): a 5-hit combo
    public static final ModConfigSpec.DoubleValue MADE_IN_HEAVEN_STRIKE_DAMAGE = BUILDER
            .comment("Damage of each of Made in Heaven's first four strikes, in half-hearts (3 = 1.5 hearts). Armor lowers it.")
            .defineInRange("madeInHeavenStrikeDamage", 3.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue MADE_IN_HEAVEN_STRIKE_COOLDOWN = BUILDER
            .comment("Ticks between Made in Heaven's strikes (4 = 0.2 s; King Crimson's chops: 12).")
            .defineInRange("madeInHeavenStrikeCooldownTicks", 4, 2, 200);

    public static final ModConfigSpec.DoubleValue MADE_IN_HEAVEN_FINISHER_DAMAGE = BUILDER
            .comment("Damage of the fifth strike, the big one that ends the combo, in half-hearts.")
            .defineInRange("madeInHeavenFinisherDamage", 6.0, 0.0, 100.0);

    public static final ModConfigSpec.DoubleValue MADE_IN_HEAVEN_FINISHER_KNOCKBACK = BUILDER
            .comment("How hard the fifth strike knocks its target back (a sword's knockback: 0.4; the four strikes before",
                    "it push nothing, so the target stays in reach).")
            .defineInRange("madeInHeavenFinisherKnockback", 1.2, 0.0, 5.0);

    public static final ModConfigSpec.IntValue MADE_IN_HEAVEN_STRIKE_REST = BUILDER
            .comment("Ticks after the fifth strike lands before the next combo can start (20 = 1 second).")
            .defineInRange("madeInHeavenStrikeRestTicks", 20, 0, 400);

    public static final ModConfigSpec.DoubleValue MADE_IN_HEAVEN_STRIKE_EXTRA_REACH = BUILDER
            .comment("Made in Heaven's strikes reach as far as the user's own melee attacks (3 blocks in survival), plus",
                    "this many blocks. It doesn't get standExtraReach: it fights right in front of its user.")
            .defineInRange("madeInHeavenStrikeExtraReach", 0.0, -2.0, 8.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_RUSH_DAMAGE = BUILDER
            .comment("Damage of each of Accelerated Rush's dashes (Made in Heaven's Z) to whatever it goes through. Armor lowers it.",
                    "Whatever stands in the middle takes every dash: 9 x 2 = 18 (9 hearts).")
            .defineInRange("acceleratedRushDamage", 2.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue ACCELERATED_RUSH_DASHES = BUILDER
            .comment("How many dashes Accelerated Rush makes (the points of a star through the middle of its area, ending",
                    "where the user set off). Odd: an even number is taken as the next odd one.")
            .defineInRange("acceleratedRushDashes", 9, 3, 15);

    public static final ModConfigSpec.IntValue ACCELERATED_RUSH_COOLDOWN = BUILDER
            .comment("Ticks before Accelerated Rush can be used again, counted from when it ends.")
            .defineInRange("acceleratedRushCooldownTicks", 200, 0, 72000);

    public static final ModConfigSpec.IntValue ACCELERATED_RUSH_DASH_TICKS = BUILDER
            .comment("Ticks from one of Accelerated Rush's dashes to the next (2 = 0.1 s: nine take 0.9 s).")
            .defineInRange("acceleratedRushDashTicks", 2, 1, 40);

    public static final ModConfigSpec.IntValue ACCELERATED_RUSH_TRAVEL_TICKS = BUILDER
            .comment("Ticks each Accelerated Rush dash (and its beam of light) takes to cross; the rest of its",
                    "acceleratedRushDashTicks is a pause before the next one. At most acceleratedRushDashTicks.")
            .defineInRange("acceleratedRushDashTravelTicks", 2, 1, 40);

    public static final ModConfigSpec.DoubleValue ACCELERATED_RUSH_LENGTH = BUILDER
            .comment("How far ahead of the user Accelerated Rush's area reaches, in blocks.")
            .defineInRange("acceleratedRushLength", 9.0, 2.0, 16.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_RUSH_HALF_WIDTH = BUILDER
            .comment("How far to each side of the user Accelerated Rush's area reaches, in blocks.")
            .defineInRange("acceleratedRushHalfWidth", 3.5, 0.5, 8.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_RUSH_HIT_RADIUS = BUILDER
            .comment("How close to a dash's line a hitbox must be to get hit, in blocks.")
            .defineInRange("acceleratedRushHitRadius", 0.8, 0.1, 3.0);

    public static final ModConfigSpec.IntValue ACCELERATED_RUSH_STUN_TICKS = BUILDER
            .comment("Ticks each Accelerated Rush hit stuns for (can't move or attack); each hit starts it again. 0 = none.")
            .defineInRange("acceleratedRushStunTicks", 8, 0, 200);

    public static final ModConfigSpec.DoubleValue KNIFE_THROW_DAMAGE = BUILDER
            .comment("Damage each knife of Made in Heaven's Knife Throw deals, in half-hearts. Block halves it like an arrow's.")
            .defineInRange("knifeThrowDamage", 2.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue KNIFE_THROW_KNIVES = BUILDER
            .comment("How many knives Knife Throw throws at once, in a fan.")
            .defineInRange("knifeThrowKnives", 3, 1, 9);

    public static final ModConfigSpec.DoubleValue KNIFE_THROW_SPREAD = BUILDER
            .comment("Degrees between neighbouring knives in Knife Throw's fan.")
            .defineInRange("knifeThrowSpreadDegrees", 5.0, 0.0, 45.0);

    public static final ModConfigSpec.DoubleValue KNIFE_THROW_SPEED = BUILDER
            .comment("How fast the knives fly, in blocks per tick (a fully drawn bow's arrow: 3).")
            .defineInRange("knifeThrowSpeed", 5.0, 1.0, 7.5);

    public static final ModConfigSpec.IntValue KNIFE_THROW_COOLDOWN = BUILDER
            .comment("Ticks before Knife Throw can be used again, from the press.")
            .defineInRange("knifeThrowCooldownTicks", 80, 0, 72000);

    public static final ModConfigSpec.IntValue KNIFE_BLEED_DURATION = BUILDER
            .comment("Ticks the stack of Bleeding each knife adds lasts (it bleeds like a Donut Punch's, for less long). 0 = none.")
            .defineInRange("knifeBleedDurationTicks", 40, 0, 72000);

    public static final ModConfigSpec.IntValue ACCELERATED_WORLD_DURATION = BUILDER
            .comment("Ticks Made in Heaven's Accelerated World lasts (C again ends it sooner).")
            .defineInRange("acceleratedWorldDurationTicks", 200, 20, 2400);

    public static final ModConfigSpec.IntValue ACCELERATED_WORLD_COOLDOWN = BUILDER
            .comment("Ticks before Accelerated World can be used again, counted from when it ends.")
            .defineInRange("acceleratedWorldCooldownTicks", 600, 0, 72000);

    public static final ModConfigSpec.DoubleValue ACCELERATED_WORLD_SPEED_BONUS = BUILDER
            .comment("How much faster the user moves during Accelerated World, in place of Accelerated Time's bonus (6.5 = 7.5x the speed).")
            .defineInRange("acceleratedWorldSpeedBonus", 6.5, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_WORLD_COOLDOWN_RATE = BUILDER
            .comment("How many times faster the user's other ability cooldowns run during Accelerated World (1 = normal).")
            .defineInRange("acceleratedWorldCooldownRate", 2.0, 1.0, 10.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_WORLD_RADIUS = BUILDER
            .comment("Blocks around the user in which Accelerated World races the sky, grows crops and speeds up furnaces.")
            .defineInRange("acceleratedWorldRadius", 32.0, 1.0, 128.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_WORLD_SKY_SPEED = BUILDER
            .comment("How fast the sky races for players near an Accelerated World, in day ticks per tick (600 = a day every 2 s; 0 = no racing sky). Their clouds drift with it (601x). Only what they see: the real time never changes.")
            .defineInRange("acceleratedWorldSkySpeed", 600.0, 0.0, 2400.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_WORLD_GROWTH_RATE = BUILDER
            .comment("How many times faster crops, saplings and other plants (tag craftingrequiem:accelerated_growth) grow near an Accelerated World (1 = normal).")
            .defineInRange("acceleratedWorldGrowthRate", 7.5, 1.0, 20.0);

    public static final ModConfigSpec.DoubleValue ACCELERATED_WORLD_FURNACE_RATE = BUILDER
            .comment("How many times faster furnaces, smokers and blast furnaces run near an Accelerated World (1 = normal).")
            .defineInRange("acceleratedWorldFurnaceRate", 7.5, 1.0, 20.0);

    public static final ModConfigSpec.IntValue UNIVERSE_RESET_DURATION = BUILDER
            .comment("How long Made in Heaven's Universe Reset (V) runs before the reset, in ticks (240 = 12 s).")
            .defineInRange("universeResetDurationTicks", 240, 20, 1200);

    public static final ModConfigSpec.IntValue UNIVERSE_RESET_COOLDOWN = BUILDER
            .comment("Universe Reset's cooldown in ticks (1200 = 60 s), from when it ends.")
            .defineInRange("universeResetCooldownTicks", 1200, 0, 12000);

    public static final ModConfigSpec.DoubleValue UNIVERSE_RESET_TIME_SPEED = BUILDER
            .comment("How fast the world's real time of day races by the end of a Universe Reset, in day ticks per tick. It speeds up from normal to this over the whole reset (2400 = a day every half second by the end; about 12 days in 12 s).")
            .defineInRange("universeResetTimeSpeed", 2400.0, 1.0, 12000.0);

    public static final ModConfigSpec.DoubleValue UNIVERSE_RESET_RADIUS = BUILDER
            .comment("Blocks around the Universe Reset's user in which everyone else nearly freezes (it goes with the user). The same radius picks the Stand users whose abilities all go on cooldown at the reset.")
            .defineInRange("universeResetRadius", 32.0, 1.0, 128.0);

    public static final ModConfigSpec.DoubleValue UNIVERSE_RESET_SLOW_RATE = BUILDER
            .comment("How fast time runs for everyone else within the radius during a Universe Reset (0.1 = a tenth: they walk at 10%, mobs think every 10th tick, projectiles crawl).")
            .defineInRange("universeResetSlowRate", 0.1, 0.01, 1.0);

    public static final ModConfigSpec.DoubleValue UNIVERSE_RESET_SPEED_BONUS = BUILDER
            .comment("The Universe Reset user's speed bonus while it runs, in place of Accelerated Time's (6.5 = 7.5x speed, the same as Accelerated World).")
            .defineInRange("universeResetSpeedBonus", 6.5, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue UNIVERSE_RESET_MAX_DAMAGE = BUILDER
            .comment("The most health the hits stored during a Universe Reset take from one player when they land at the reset (20 = 10 hearts), counted after their armor, Resistance and Protection, absorption hearts included. Never more, however much was stored. Mobs have no cap: they take all of it.")
            .defineInRange("universeResetMaxDamage", 20.0, 0.0, 1024.0);

    // Wonder of U's Cane Strikes (left click with an empty hand while it is out): a 3-blow combo with its cane
    public static final ModConfigSpec.DoubleValue WONDER_OF_U_CANE_DAMAGE = BUILDER
            .comment("Damage of Wonder of U's first two cane blows, in half-hearts (4 = 2 hearts). Armor lowers it.")
            .defineInRange("wonderOfUCaneDamage", 4.0, 0.0, 100.0);

    public static final ModConfigSpec.IntValue WONDER_OF_U_CANE_COOLDOWN = BUILDER
            .comment("Ticks between Wonder of U's cane blows (11 = 0.55 s; King Crimson's chops: 12).")
            .defineInRange("wonderOfUCaneCooldownTicks", 11, 2, 200);

    public static final ModConfigSpec.DoubleValue WONDER_OF_U_CANE_FINISHER_DAMAGE = BUILDER
            .comment("Damage of the third blow, the two-handed swing that ends the combo, in half-hearts.")
            .defineInRange("wonderOfUCaneFinisherDamage", 7.0, 0.0, 100.0);

    public static final ModConfigSpec.DoubleValue WONDER_OF_U_CANE_FINISHER_KNOCKBACK = BUILDER
            .comment("How hard the third blow knocks its target back, on top of a hit's own push (a sword's knockback: 0.4).")
            .defineInRange("wonderOfUCaneFinisherKnockback", 0.8, 0.0, 5.0);

    public static final ModConfigSpec.IntValue WONDER_OF_U_CANE_REST = BUILDER
            .comment("Ticks after the third blow lands before the next combo can start (10 = 0.5 s).")
            .defineInRange("wonderOfUCaneRestTicks", 10, 0, 400);

    public static final ModConfigSpec.DoubleValue WONDER_OF_U_CANE_EXTRA_REACH = BUILDER
            .comment("Wonder of U's cane reaches as far as any Stand (a block past its user's own reach), plus this many blocks (0.5: 4.5 in all, the cane's length).")
            .defineInRange("wonderOfUCaneExtraReach", 0.5, -2.0, 8.0);

    // Wonder of U's Calamity (its passive): bad luck strikes whoever chases its user
    public static final ModConfigSpec.DoubleValue CALAMITY_RANGE = BUILDER
            .comment("Calamity: how far from Wonder of U's user a chaser can be, in blocks.")
            .defineInRange("calamityRange", 32.0, 4.0, 128.0);
    public static final ModConfigSpec.IntValue CALAMITY_NEAR_TICKS = BUILDER
            .comment("Calamity: ticks a chaser right next to the user takes to fill its misfortune meter (80 = every 4 s).")
            .defineInRange("calamityNearTicks", 80, 10, 2400);
    public static final ModConfigSpec.IntValue CALAMITY_FAR_TICKS = BUILDER
            .comment("Calamity: ticks a chaser at the edge of calamityRange takes to fill it (200 = every 10 s).")
            .defineInRange("calamityFarTicks", 200, 10, 2400);
    public static final ModConfigSpec.IntValue CALAMITY_DRAIN_TICKS = BUILDER
            .comment("Calamity: ticks a full meter takes to drain once they stop chasing.")
            .defineInRange("calamityDrainTicks", 100, 1, 2400);
    public static final ModConfigSpec.DoubleValue CALAMITY_LOOK_DEGREES = BUILDER
            .comment("Calamity: a player whose crosshair is within this many degrees of the user is chasing them.")
            .defineInRange("calamityLookDegrees", 20.0, 1.0, 90.0);
    public static final ModConfigSpec.IntValue CALAMITY_LOOK_MEMORY_TICKS = BUILDER
            .comment("Calamity: ticks a look counts for after the player looks away.")
            .defineInRange("calamityLookMemoryTicks", 60, 0, 1200);
    public static final ModConfigSpec.IntValue CALAMITY_HIT_MEMORY_TICKS = BUILDER
            .comment("Calamity: ticks a mob or player that hit the user counts as chasing them.")
            .defineInRange("calamityHitMemoryTicks", 100, 0, 1200);
    public static final ModConfigSpec.DoubleValue CALAMITY_LIGHT_DAMAGE = BUILDER
            .comment("Calamity: the damage of the small bad luck (a trip, a slip, a door).")
            .defineInRange("calamityLightDamage", 2.0, 0.0, 100.0);
    public static final ModConfigSpec.DoubleValue CALAMITY_DAMAGE = BUILDER
            .comment("Calamity: the damage of ordinary bad luck (a flowerpot, a branch, a kick).")
            .defineInRange("calamityDamage", 4.0, 0.0, 100.0);
    public static final ModConfigSpec.DoubleValue CALAMITY_HEAVY_DAMAGE = BUILDER
            .comment("Calamity: the damage of the worst bad luck (an anvil, dripstone, a minecart, raindrops, lightning).")
            .defineInRange("calamityHeavyDamage", 6.0, 0.0, 100.0);
    public static final ModConfigSpec.IntValue CALAMITY_BLEED_TICKS = BUILDER
            .comment("Calamity: how long a cut's (or flying glass's) Bleeding stack lasts, in ticks.")
            .defineInRange("calamityBleedTicks", 100, 1, 2400);

    // Wonder of U's Akefu Step (Z): a step behind the chaser its user looks at, then hidden from everyone else for a while
    public static final ModConfigSpec.DoubleValue AKEFU_STEP_REACH = BUILDER
            .comment("Akefu Step: how far away (blocks) the chaser its user looks at can be.")
            .defineInRange("akefuStepReach", 16.0, 2.0, 64.0);
    public static final ModConfigSpec.DoubleValue AKEFU_STEP_AIM_DEGREES = BUILDER
            .comment("Akefu Step: with no chaser right under the crosshair, the chaser nearest it within this many degrees is taken.")
            .defineInRange("akefuStepAimDegrees", 10.0, 0.0, 45.0);
    public static final ModConfigSpec.DoubleValue AKEFU_STEP_BEHIND_GAP = BUILDER
            .comment("Akefu Step: blocks between the chaser's back and its user after the step.")
            .defineInRange("akefuStepBehindGap", 0.6, 0.0, 3.0);
    public static final ModConfigSpec.IntValue AKEFU_STEP_COOLDOWN = BUILDER
            .comment("Akefu Step's cooldown, in ticks (240 = 12 s), from the step.")
            .defineInRange("akefuStepCooldownTicks", 240, 0, 72000);
    public static final ModConfigSpec.IntValue AKEFU_STEP_HIDDEN_TICKS = BUILDER
            .comment("Akefu Step: ticks its user stays hidden from everyone who wasn't chasing them at the step (80 = 4 s). Whoever they hit sees them again.")
            .defineInRange("akefuStepHiddenTicks", 80, 0, 1200);

    // Wonder of U's Object Strike (X): a block torn out and flung at a chaser. Its damage, in half-hearts, is
    // base + perDoubling x log2(offset + the block's TNT resistance), the part after the base scaled by how much of a
    // block it fills (the user's equation: 2 + 0.8 x log2(4 + resistance) hearts; stone 4.7, obsidian 10.2)
    public static final ModConfigSpec.DoubleValue OBJECT_STRIKE_REACH = BUILDER
            .comment("Object Strike: how far away (blocks) the block its user looks at can be torn out. With none there, one right beside them is.")
            .defineInRange("objectStrikeReach", 8.0, 1.0, 32.0);
    public static final ModConfigSpec.DoubleValue OBJECT_STRIKE_RANGE = BUILDER
            .comment("Object Strike: how far away (blocks) the chaser it is flung at can be.")
            .defineInRange("objectStrikeRange", 24.0, 2.0, 64.0);
    public static final ModConfigSpec.DoubleValue OBJECT_STRIKE_BASE_DAMAGE = BUILDER
            .comment("Object Strike: the damage every block does at least, in half-hearts (4 = 2 hearts).")
            .defineInRange("objectStrikeBaseDamage", 4.0, 0.0, 100.0);
    public static final ModConfigSpec.DoubleValue OBJECT_STRIKE_RESISTANCE_DAMAGE = BUILDER
            .comment("Object Strike: half-hearts added each time (offset + the block's TNT resistance) doubles (1.6 = 0.8 hearts).")
            .defineInRange("objectStrikeResistanceDamage", 1.6, 0.0, 20.0);
    public static final ModConfigSpec.DoubleValue OBJECT_STRIKE_RESISTANCE_OFFSET = BUILDER
            .comment("Object Strike: the number added to a block's TNT resistance before its log is taken (4: a flower still hits for 3.6 hearts).")
            .defineInRange("objectStrikeResistanceOffset", 4.0, 1.0, 1000.0);
    public static final ModConfigSpec.DoubleValue OBJECT_STRIKE_SPEED = BUILDER
            .comment("Object Strike: how fast the flung block flies, in blocks a tick.")
            .defineInRange("objectStrikeSpeed", 1.5, 0.2, 3.5);
    public static final ModConfigSpec.DoubleValue OBJECT_STRIKE_KNOCKBACK = BUILDER
            .comment("Object Strike: how hard the block knocks back whatever it hits.")
            .defineInRange("objectStrikeKnockback", 0.5, 0.0, 5.0);
    public static final ModConfigSpec.IntValue OBJECT_STRIKE_HOLD_TICKS = BUILDER
            .comment("Object Strike: ticks the torn-out block floats beside its user before it drops if it isn't flung (100 = 5 s).")
            .defineInRange("objectStrikeHoldTicks", 100, 1, 1200);
    public static final ModConfigSpec.IntValue OBJECT_STRIKE_COOLDOWN = BUILDER
            .comment("Object Strike's cooldown, in ticks (120 = 6 s), from when the block is flung (or drops unflung).")
            .defineInRange("objectStrikeCooldownTicks", 120, 0, 72000);

    // Wonder of U's Rainfall (C): it rains round its user for a while, only for those near (the real weather never changes)
    public static final ModConfigSpec.IntValue RAINFALL_DURATION = BUILDER
            .comment("Rainfall: how long it rains, in ticks (300 = 15 s). C again ends it early.")
            .defineInRange("rainfallDurationTicks", 300, 20, 6000);
    public static final ModConfigSpec.IntValue RAINFALL_COOLDOWN = BUILDER
            .comment("Rainfall's cooldown, in ticks (600 = 30 s), from when the rain ends.")
            .defineInRange("rainfallCooldownTicks", 600, 0, 72000);
    public static final ModConfigSpec.DoubleValue RAINFALL_RADIUS = BUILDER
            .comment("Rainfall: how far round its user it rains (blocks). The rain moves with them.")
            .defineInRange("rainfallRadius", 32.0, 2.0, 128.0);
    public static final ModConfigSpec.DoubleValue RAINFALL_METER_RATE = BUILDER
            .comment("Rainfall: how many times as fast its user's chasers' misfortune meters fill while it rains.")
            .defineInRange("rainfallMeterRate", 2.0, 1.0, 10.0);

    // Wonder of U's Flow of Calamity (V): bad luck on everyone who chased its user, faster and faster, then a disaster each
    public static final ModConfigSpec.IntValue FLOW_OF_CALAMITY_DURATION = BUILDER
            .comment("Flow of Calamity: how long the bad luck keeps coming before the disasters, in ticks (240 = 12 s).")
            .defineInRange("flowOfCalamityDurationTicks", 240, 20, 2400);
    public static final ModConfigSpec.IntValue FLOW_OF_CALAMITY_COOLDOWN = BUILDER
            .comment("Flow of Calamity's cooldown, in ticks (1200 = 60 s), from when it ends.")
            .defineInRange("flowOfCalamityCooldownTicks", 1200, 0, 72000);
    public static final ModConfigSpec.DoubleValue FLOW_OF_CALAMITY_RADIUS = BUILDER
            .comment("Flow of Calamity: how far from its user (blocks) its victims can be. Those further off are spared meanwhile.")
            .defineInRange("flowOfCalamityRadius", 32.0, 2.0, 128.0);
    public static final ModConfigSpec.IntValue FLOW_OF_CALAMITY_START_TICKS = BUILDER
            .comment("Flow of Calamity: ticks between one victim's bad lucks as it starts (60 = every 3 s).")
            .defineInRange("flowOfCalamityStartTicks", 60, 1, 1200);
    public static final ModConfigSpec.IntValue FLOW_OF_CALAMITY_END_TICKS = BUILDER
            .comment("Flow of Calamity: ticks between one victim's bad lucks by its end (15 = every 0.75 s).")
            .defineInRange("flowOfCalamityEndTicks", 15, 1, 1200);
    public static final ModConfigSpec.DoubleValue FLOW_OF_CALAMITY_DISASTER_DAMAGE = BUILDER
            .comment("Flow of Calamity: the disaster that ends it for each victim, in half-hearts (10 = 5 hearts), before the share of their own max health on top (flowOfCalamityDisasterHealthShare).")
            .defineInRange("flowOfCalamityDisasterDamage", 10.0, 0.0, 200.0);
    public static final ModConfigSpec.DoubleValue FLOW_OF_CALAMITY_DISASTER_HEALTH_SHARE = BUILDER
            .comment("Flow of Calamity: the share of each victim's max health its disaster adds (0.25 = a quarter: a player or zombie takes 7.5 hearts, an iron golem 17.5, a warden 67.5).")
            .defineInRange("flowOfCalamityDisasterHealthShare", 0.25, 0.0, 2.0);

    // Stand Discs: every Wandering Trader sells one random Stand's disc and Empty Discs, for emerald blocks
    public static final ModConfigSpec.IntValue STAND_DISC_PRICE_F = discPrice("F", 1);
    public static final ModConfigSpec.IntValue STAND_DISC_PRICE_D = discPrice("D", 2);
    public static final ModConfigSpec.IntValue STAND_DISC_PRICE_C = discPrice("C", 4);
    public static final ModConfigSpec.IntValue STAND_DISC_PRICE_B = discPrice("B", 8);
    public static final ModConfigSpec.IntValue STAND_DISC_PRICE_A = discPrice("A", 16);
    public static final ModConfigSpec.IntValue STAND_DISC_PRICE_S = discPrice("S", 32);

    public static final ModConfigSpec.IntValue EMPTY_STAND_DISC_PRICE = BUILDER
            .comment("What a Wandering Trader asks for an Empty Disc (stores your Stand), in emerald blocks.")
            .defineInRange("emptyStandDiscPrice", 4, 1, 64);

    // Omamori: whoever its holder looks at is outlined green (protected) or red (not); right click switches it
    public static final ModConfigSpec.DoubleValue OMAMORI_REACH = BUILDER
            .comment("How far away (blocks) an Omamori picks out the mob or player its holder looks at, to protect them or not.")
            .defineInRange("omamoriReach", 16.0, 1.0, 64.0);

    // The Stand Compendium (a guide book to every Stand)
    public static final ModConfigSpec.BooleanValue GIVE_STAND_COMPENDIUM = BUILDER
            .comment("Give every player a Stand Compendium the first time they join a world (it can also be crafted from a book and an Empty Disc).")
            .define("giveStandCompendium", true);

    private static ModConfigSpec.IntValue discPrice(String tier, int blocks) {
        return BUILDER
                .comment("What a Wandering Trader asks for the disc of a " + tier + "-tier Stand, in emerald blocks.")
                .defineInRange("standDiscPrice" + tier, blocks, 1, 64);
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ModCommonConfig() {}
}
