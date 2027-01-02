package com.reg21meme.jojo.registry;

import com.reg21meme.jojo.CraftingRequiem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;

/**
 * The mod's damage types and damage type tags. Damage types are data, not code: each key here has a
 * file in data/craftingrequiem/damage_type/, and each tag a file in data/craftingrequiem/tags/damage_type/.
 */
public final class ModDamageTypes {
    /** King Crimson's chop (its basic attack). */
    public static final ResourceKey<DamageType> KING_CRIMSON_CHOP = key("king_crimson_chop");
    /** King Crimson's Donut Punch: true damage (no armor, Protection, Resistance or shield), and a block breaker. */
    public static final ResourceKey<DamageType> KING_CRIMSON_DONUT_PUNCH = key("king_crimson_donut_punch");
    /** Bleeding (from the Donut Punch): no armor or shield, no knockback, and it lands even right after another hit. */
    public static final ResourceKey<DamageType> BLEEDING = key("bleeding");
    /**
     * Made in Heaven's Accelerated Rush: each dash's hit. Armor lowers it; no knockback, it lands even right after
     * another hit, and Block doesn't touch it.
     */
    public static final ResourceKey<DamageType> MADE_IN_HEAVEN_ACCELERATED_RUSH = key("made_in_heaven_accelerated_rush");
    /** A knife from Made in Heaven's Knife Throw: a projectile, so Block halves it like an arrow. */
    public static final ResourceKey<DamageType> MADE_IN_HEAVEN_KNIFE = key("made_in_heaven_knife");
    /** Bleeding whose latest stack came from Knife Throw (the death message names the knives). */
    public static final ResourceKey<DamageType> KNIFE_BLEEDING = key("knife_bleeding");
    /**
     * Made in Heaven's Rapid Strikes (its basic attack): lands even right after another hit (they come 0.2 s apart) and
     * pushes nothing back (the target stays in reach); the fifth strike knocks back on its own. Block stops it.
     */
    public static final ResourceKey<DamageType> MADE_IN_HEAVEN_STRIKE = key("made_in_heaven_strike");
    /** Rapid Strikes' fifth strike: a block breaker. */
    public static final ResourceKey<DamageType> MADE_IN_HEAVEN_FINISHER = key("made_in_heaven_finisher");
    /**
     * Made in Heaven's Universe Reset: every hit its user stored during it, landing at once at the reset. Armor counts;
     * Block, Epitaph and a hurt cooldown do nothing against it.
     */
    public static final ResourceKey<DamageType> MADE_IN_HEAVEN_UNIVERSE_RESET = key("made_in_heaven_universe_reset");
    /** Wonder of U's Cane Strikes, all three blows (the finisher too): a Stand attack, which Block stops. */
    public static final ResourceKey<DamageType> WONDER_OF_U_CANE = key("wonder_of_u_cane");
    /**
     * A block flung by Wonder of U's Object Strike: a projectile (Block halves it like an arrow), with no hurt cooldown
     * (a blow just before doesn't eat it) and its own knockback along its flight.
     */
    public static final ResourceKey<DamageType> WONDER_OF_U_OBJECT_STRIKE = key("wonder_of_u_object_strike");

    /**
     * Wonder of U's Calamity: bad luck, one damage type each (the death message names it). No attacker and no position
     * (nobody did it): Block doesn't stop it, Epitaph and Afterimages can't dodge it; the kill still goes to the Wonder
     * of U user. No knockback (it pushes on its own), and it lands even right after another hit. A cut and flying glass
     * are Bleeding's causes, in every tag Bleeding is in.
     */
    public static final ResourceKey<DamageType> CALAMITY_RAINDROPS = key("calamity_raindrops");
    public static final ResourceKey<DamageType> CALAMITY_LIGHTNING = key("calamity_lightning");
    public static final ResourceKey<DamageType> CALAMITY_TRIP = key("calamity_trip");
    public static final ResourceKey<DamageType> CALAMITY_SNOW = key("calamity_snow");
    public static final ResourceKey<DamageType> CALAMITY_ANVIL = key("calamity_anvil");
    public static final ResourceKey<DamageType> CALAMITY_FLOWERPOT = key("calamity_flowerpot");
    public static final ResourceKey<DamageType> CALAMITY_DRIPSTONE = key("calamity_dripstone");
    public static final ResourceKey<DamageType> CALAMITY_CAVE_IN = key("calamity_cave_in");
    public static final ResourceKey<DamageType> CALAMITY_BRANCH = key("calamity_branch");
    public static final ResourceKey<DamageType> CALAMITY_FALLING_ROCK = key("calamity_falling_rock");
    public static final ResourceKey<DamageType> CALAMITY_TUMBLE = key("calamity_tumble");
    public static final ResourceKey<DamageType> CALAMITY_PRICKLES = key("calamity_prickles");
    public static final ResourceKey<DamageType> CALAMITY_CUT = key("calamity_cut");
    public static final ResourceKey<DamageType> CALAMITY_GLASS = key("calamity_glass");
    public static final ResourceKey<DamageType> CALAMITY_MINECART = key("calamity_minecart");
    public static final ResourceKey<DamageType> CALAMITY_DOOR = key("calamity_door");
    public static final ResourceKey<DamageType> CALAMITY_KICK = key("calamity_kick");
    public static final ResourceKey<DamageType> CALAMITY_BACKFIRE = key("calamity_backfire");
    public static final ResourceKey<DamageType> CALAMITY_GUST = key("calamity_gust");
    public static final ResourceKey<DamageType> CALAMITY_WATER = key("calamity_water");
    /** Flow of Calamity's disaster: the ground gives way under them. */
    public static final ResourceKey<DamageType> CALAMITY_GROUND = key("calamity_ground");

    /** Attacks made by a Stand: Block stops them completely (from the front). */
    public static final TagKey<DamageType> STAND_ATTACK = tag("stand_attack");
    /** Attacks that go straight through Block and slow the blocker (guard break), e.g. Donut Punch. */
    public static final TagKey<DamageType> BLOCK_BREAKER = tag("block_breaker");
    /** Attacks Block does nothing against: they go through without breaking the guard, e.g. Accelerated Rush. */
    public static final TagKey<DamageType> IGNORES_BLOCK = tag("ignores_block");

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, CraftingRequiem.id(name));
    }

    private static TagKey<DamageType> tag(String name) {
        return TagKey.create(Registries.DAMAGE_TYPE, CraftingRequiem.id(name));
    }

    private ModDamageTypes() {}
}
